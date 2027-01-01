package com.aktvhome.launcher.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.aktvhome.launcher.ui.theme.ThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

private data class StableUpdate(val version: String, val url: String, val size: Long, val build: Long?)

private fun versionParts(value: String): List<Long>? {
    val clean = value.trim().removePrefix("v").removePrefix("V")
    if (!clean.matches(Regex("[0-9]+(\\.[0-9]+)*"))) return null
    return clean.split(".").map { it.toLongOrNull() ?: return null }
}

private fun newer(candidate: String, installed: String): Boolean {
    val a = versionParts(candidate) ?: error("Unsupported release version")
    val b = versionParts(installed) ?: error("Unsupported installed version")
    for (i in 0 until maxOf(a.size, b.size)) {
        val comparison = a.getOrElse(i) { 0L }.compareTo(b.getOrElse(i) { 0L })
        if (comparison != 0) return comparison > 0
    }
    return false
}

private fun connection(url: String): HttpsURLConnection =
    (URL(url).openConnection() as HttpsURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", "Haven-TV-Launcher")
    }

private suspend fun checkStable(installed: String, installedBuild: Long): StableUpdate? = withContext(Dispatchers.IO) {
    val conn = connection("https://api.github.com/repos/sudharsan-ak/haventv-launcher/releases/latest")
    try {
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        check(conn.responseCode == 200) { "GitHub returned HTTP ${conn.responseCode}" }
        val release = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        check(!release.optBoolean("draft") && !release.optBoolean("prerelease")) { "No stable release" }
        val tag = release.getString("tag_name")
        if (newer(installed, tag)) return@withContext null
        val assets = release.getJSONArray("assets")
        val apks = (0 until assets.length()).map { assets.getJSONObject(it) }.filter {
            it.optString("name").endsWith(".apk", ignoreCase = true)
        }
        val asset = apks.singleOrNull() ?: error("Stable release must contain one APK")
        val url = asset.getString("browser_download_url")
        check(url.startsWith("https://github.com/sudharsan-ak/haventv-launcher/releases/download/")) { "Unexpected download URL" }
        val metadata = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.optString("name") == "update.json" }
        check(metadata.size <= 1) { "Duplicate update metadata" }
        val build = metadata.singleOrNull()?.let { info ->
            val metadataUrl = info.getString("browser_download_url")
            check(metadataUrl.startsWith("https://github.com/sudharsan-ak/haventv-launcher/releases/download/")) { "Unexpected metadata URL" }
            check(info.getLong("size") in 1..16384) { "Unexpected metadata size" }
            val request = connection(metadataUrl)
            try {
                check(request.responseCode == 200) { "Update metadata HTTP ${request.responseCode}" }
                val bytes = request.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(output.size() + count <= 16384) { "Update metadata too large" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                val version = json.getString("versionName")
                check(!newer(tag, version) && !newer(version, tag)) { "Metadata version does not match release" }
                check(json.getString("apk") == asset.getString("name")) { "Metadata APK does not match release" }
                json.getLong("versionCode").also { check(it > 0) { "Invalid build number" } }
            } finally { request.disconnect() }
        }
        if (build != null && build <= installedBuild) return@withContext null
        StableUpdate(tag, url, asset.getLong("size"), build)
    } finally { conn.disconnect() }
}

@Suppress("DEPRECATION")
private fun verifyApk(context: Context, file: File, release: StableUpdate): Boolean {
    val pm = context.packageManager
    val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val archive = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        ?: error("Invalid APK")
    check(archive.packageName == context.packageName) { "Wrong APK package" }
    check(!newer(installed.versionName.orEmpty(), archive.versionName.orEmpty())) { "APK version is older" }
    check(versionParts(archive.versionName.orEmpty())?.let { !newer(release.version, archive.versionName.orEmpty()) && !newer(archive.versionName.orEmpty(), release.version) } == true) { "APK version does not match release" }
    check(release.build == null || archive.longVersionCode == release.build) { "APK build does not match release metadata" }
    val old = installed.signingInfo?.apkContentsSigners?.toSet()
    val next = archive.signingInfo?.apkContentsSigners?.toSet()
    check(!old.isNullOrEmpty() && old == next) { "APK signature does not match installed Haven" }
    return archive.longVersionCode > installed.longVersionCode
}

private suspend fun downloadUpdate(context: Context, release: StableUpdate, progress: suspend (Int) -> Unit): File? =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val partial = File(dir, "haven.part")
        val target = File(dir, "haven.apk")
        target.delete()
        val conn = connection(release.url)
        try {
            check(conn.responseCode == 200) { "Download failed (HTTP ${conn.responseCode})" }
            check(release.size in 1..(250L * 1024 * 1024)) { "Unexpected APK size" }
            var total = 0L
            var last = -1
            conn.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= release.size) { "Unexpected download size" }
                        output.write(buffer, 0, count)
                        val percent = (total * 100 / release.size).toInt()
                        if (percent != last) { last = percent; progress(percent) }
                    }
                }
            }
            check(total == release.size) { "Incomplete download" }
            if (!verifyApk(context, partial, release)) return@withContext null
            check(partial.renameTo(target)) { "Could not save APK" }
            target
        } finally {
            conn.disconnect()
            partial.delete()
        }
    }

@Composable
internal fun SoftwareUpdateRow(colors: ThemeColors, installed: String, installedBuild: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<StableUpdate?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showInstallPermissions by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Check GitHub for a newer stable release.") }
    val action = when {
        busy -> "Working..."
        apk != null -> "Install update"
        release != null -> "Download update"
        else -> "Check for updates"
    }
    SettingsActionRow("Software update", message, action, colors) {
        if (!busy) scope.launch {
            busy = true
            try {
                val ready = apk
                val available = release
                if (ready != null) {
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        message = "Allow installs from Haven, then select Install update again."
                        showInstallPermissions = true
                    } else {
                        withContext(Dispatchers.IO) { check(verifyApk(context, ready, requireNotNull(available))) { "APK build is not newer" } }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", ready)
                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                        message = "Follow Android's update confirmation."
                    }
                } else if (available != null) {
                    message = "Downloading ${available.version}..."
                    apk = downloadUpdate(context, available) { percent ->
                        withContext(Dispatchers.Main) { message = "Downloading ${available.version}: $percent%" }
                    }
                    message = if (apk != null) "${available.version} downloaded and verified. Ready to install."
                    else { release = null; "You're up to date ($installed, Build $installedBuild)." }
                } else {
                    message = "Checking for updates..."
                    release = checkStable(installed, installedBuild)
                    val candidate = release
                    if (candidate != null && candidate.build == null && !newer(candidate.version, installed)) {
                        message = "Checking APK build..."
                        apk = downloadUpdate(context, candidate) { percent ->
                            withContext(Dispatchers.Main) { message = "Checking APK build: $percent%" }
                        }
                        message = if (apk != null) "New build downloaded and verified. Ready to install."
                        else { release = null; "You're up to date ($installed, Build $installedBuild)." }
                    } else {
                        message = candidate?.let { "Stable ${it.version}${it.build?.let { b -> " (Build $b)" }.orEmpty()} available (installed $installed, Build $installedBuild)." }
                            ?: "You're up to date ($installed, Build $installedBuild)."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (apk != null && apk?.exists() != true) apk = null
                message = e.message?.take(160) ?: "Update failed. Try again."
            } finally { busy = false }
        }
    }
    if (apk != null) {
        SettingsActionRow("Install permissions", "If Android blocks the update, check Haven's actual install permission.", "Manage", colors) {
            if (!busy) showInstallPermissions = true
        }
    }
    if (showInstallPermissions) {
        UpdateInstallPermissionsDialog(colors, onDismiss = { showInstallPermissions = false })
    }
}
