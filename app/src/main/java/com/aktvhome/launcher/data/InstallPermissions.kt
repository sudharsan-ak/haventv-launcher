package com.aktvhome.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.Socket
import kotlin.coroutines.coroutineContext

internal data class InstallSource(
    val pkg: String,
    val label: String,
    val uid: Int,
    val sharedUid: Boolean,
)

internal data class InstallSourceState(val source: InstallSource, val mode: String) {
    val allowed: Boolean get() = mode == "allow"
}

internal fun parseInstallMode(output: String): String {
    val mode = Regex("""^(Uid mode:\s*)?REQUEST_INSTALL_PACKAGES:\s*([a-z_]+)(?:[;\s].*)?$""")
    val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val matches = lines.mapNotNull { mode.matchEntire(it) }
    val uidMode = matches.filter { it.groupValues[1].isNotEmpty() }
    val modes = (if (uidMode.isNotEmpty()) uidMode else matches)
        .map { it.groupValues[2] }.distinct()
    if (modes.size == 1 && modes.first() in setOf("allow", "deny", "ignore", "default", "foreground", "errored")) {
        return modes.first()
    }
    if (matches.isEmpty() && lines.any { it == "No operations." }) return "default"
    error("Could not read the actual install permission.")
}

/**
 * Screen-scoped local ADB access. No root, arbitrary commands, remote hosts or exported entry point.
 * Every operation closes its socket, and closing the screen also interrupts authorization/read I/O.
 */
internal class InstallPermissionsSession(context: Context) : AutoCloseable {
    private val context = context.applicationContext
    private val lock = Any()
    private var closed = false
    private var active: Socket? = null
    private val validPackage = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+""")

    @Suppress("DEPRECATION")
    private fun sources(): List<InstallSource> {
        val pm = context.packageManager
        return pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).mapNotNull { info ->
            if (info.requestedPermissions?.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES) != true ||
                !validPackage.matches(info.packageName)) return@mapNotNull null
            val app = info.applicationInfo ?: return@mapNotNull null
            InstallSource(
                info.packageName,
                app.loadLabel(pm).toString().ifBlank { info.packageName },
                app.uid,
                (pm.getPackagesForUid(app.uid)?.size ?: 0) != 1,
            )
        }.sortedWith(compareBy<InstallSource> { it.pkg != context.packageName }.thenBy { it.label.lowercase() })
    }

    private suspend fun <T> local(onPrompt: () -> Unit, block: suspend (AdbConnection) -> T): T =
        withContext(Dispatchers.IO) {
            val socket = Socket()
            synchronized(lock) {
                check(!closed && active == null) { "Install permissions is not available." }
                active = socket
            }
            try {
                val keys = AdbKey.loadOrCreate(File(context.filesDir, "adb"))
                coroutineContext.ensureActive()
                val name = "haven@" + Build.MODEL.replace(Regex("[^A-Za-z0-9_-]"), "")
                val adb = try {
                    AdbConnection.connectLocal(socket, keys, name, onPrompt)
                } catch (e: ConnectException) {
                    error("Network debugging is off or port 5555 is unavailable. Enable it in TV developer options.")
                } catch (e: AdbTlsRequired) {
                    error("This TV requires Wireless debugging pairing. This screen only supports network debugging on port 5555.")
                }
                coroutineContext.ensureActive()
                block(adb)
            } finally {
                runCatching { socket.close() }
                synchronized(lock) { if (active === socket) active = null }
            }
        }

    // Package names are exclusively from PackageManager and validated before interpolation.
    private fun read(adb: AdbConnection, source: InstallSource): String =
        parseInstallMode(checked(adb, "appops get --uid " + source.pkg + " REQUEST_INSTALL_PACKAGES"))

    private fun checked(adb: AdbConnection, command: String): String {
        val output = adb.shell(command + "; echo haven_exit=\$?").trim()
        val last = output.lineSequence().lastOrNull()
        check(last == "haven_exit=0") { "Android did not complete the permission command." }
        return output.substringBeforeLast("haven_exit=").trim()
    }

    private fun prove(adb: AdbConnection, installed: List<InstallSource>): String {
        val haven = installed.firstOrNull { it.pkg == context.packageName }
            ?: error("Haven does not declare the install permission.")
        return read(adb, haven)
    }

    suspend fun inspect(onlyPackage: String?, onPrompt: () -> Unit): List<InstallSourceState> =
        local(onPrompt) { adb ->
            val installed = sources()
            // Prove a harmless read succeeds before the UI exposes any write controls.
            val havenMode = prove(adb, installed)
            installed.filter { onlyPackage == null || it.pkg == onlyPackage }.map { source ->
                coroutineContext.ensureActive()
                InstallSourceState(source, if (source.pkg == context.packageName) havenMode else read(adb, source))
            }
        }

    suspend fun change(previous: InstallSourceState, allow: Boolean, onPrompt: () -> Unit): InstallSourceState =
        local(onPrompt) { adb ->
            val installed = sources()
            prove(adb, installed)
            val source = installed.firstOrNull { it.pkg == previous.source.pkg && it.uid == previous.source.uid }
                ?: error("The app changed or was removed. Refresh the list.")
            check(!source.sharedUid) { "This app shares its UID with another package. No change was made." }
            check(read(adb, source) == previous.mode) { "The permission changed. Refresh before trying again." }
            coroutineContext.ensureActive()
            val mode = if (allow) "allow" else "deny"
            checked(adb, "appops set --uid " + source.pkg + " REQUEST_INSTALL_PACKAGES " + mode)
            InstallSourceState(source, read(adb, source))
        }

    override fun close() {
        synchronized(lock) {
            closed = true
            runCatching { active?.close() }
        }
    }
}
