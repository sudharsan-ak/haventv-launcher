package com.aktvhome.launcher.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aktvhome.launcher.data.InstallPermissionsSession
import com.aktvhome.launcher.data.InstallSourceState
import com.aktvhome.launcher.ui.GlassDialog
import com.aktvhome.launcher.ui.Pill
import com.aktvhome.launcher.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun InstallPermissionsPage(
    colors: ThemeColors,
    first: Modifier,
    onlyPackage: String? = null,
) {
    val context = LocalContext.current
    val session = remember(context) { InstallPermissionsSession(context) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<InstallSourceState>?>(null) }
    var pending by remember { mutableStateOf<InstallSourceState?>(null) }
    var message by remember { mutableStateOf("Enable network debugging in TV developer options, then connect.") }
    DisposableEffect(session) { onDispose { session.close() } }

    fun prompt() {
        scope.launch { message = "Accept the TV's Allow debugging prompt using your remote." }
    }

    fun failed(e: Exception) {
        entries = null
        message = when {
            e.message?.contains("turned the connection down") == true ->
                "Debugging authorization was refused or closed. Try connecting again."
            e.message?.contains("didn't answer in time") == true ->
                "Debugging authorization or the command timed out. Try again."
            else -> e.message?.take(180) ?: "Could not connect to this TV's debugging service."
        }
    }

    fun refresh() {
        if (!busy) {
            busy = true
            message = "Connecting to this TV's debugging service..."
            scope.launch {
                try {
                    entries = session.inspect(onlyPackage, ::prompt)
                    message = if (entries.isNullOrEmpty()) "No apps declare the install permission."
                    else "Permissions checked. Select Allow or Deny to make a change."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { failed(e) }
                finally { busy = false }
            }
        }
    }

    LaunchedEffect(session, onlyPackage) { refresh() }

    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().background(colors.glass, shape).border(1.dp, colors.edge, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Install permissions", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            val list = entries
            Text(if (list == null) "Manage APK install access" else "${list.size} apps · ${list.count { it.allowed }} allowed",
                color = colors.inkSoft, fontSize = 11.sp)
        }
        Pill(if (busy) "Working..." else if (entries == null) "Retry" else "Refresh", colors, modifier = first) {
            refresh()
        }
    }
    Text(message, color = colors.ink, fontSize = 11.sp)
    entries.orEmpty().forEach { entry ->
        key(entry.source.pkg) {
            val icon = remember(entry.source.pkg) {
                runCatching { context.packageManager.getApplicationIcon(entry.source.pkg)
                    .toBitmap(64, 64).asImageBitmap() }.getOrNull()
            }
            Row(
                Modifier.fillMaxWidth().background(colors.glass, shape).border(1.dp, colors.edge, shape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    if (icon != null) Image(icon, null, modifier = Modifier.size(30.dp))
                    else Text(entry.source.label.take(1), color = colors.ink)
                }
                Column(Modifier.weight(1f)) {
                    Text(entry.source.label, color = colors.ink, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.source.pkg, color = colors.inkSoft, fontSize = 10.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (entry.allowed) "Allowed" else "Not allowed",
                    color = if (entry.allowed) Color(0xFF86E3AE) else Color(0xFFFF9999), fontSize = 11.sp)
                if (entry.source.sharedUid) {
                    Text("Read only", color = colors.inkSoft, fontSize = 10.sp)
                } else {
                    Pill(if (entry.allowed) "Deny" else "Allow", colors, destructive = entry.allowed) {
                        if (!busy) pending = entry
                    }
                }
            }
        }
    }
    Text(
        "Turn network debugging off when finished. Only allow apps you trust. Android still confirms each APK installation.",
        color = colors.inkSoft, fontSize = 12.sp,
    )

    pending?.let { entry ->
        val allow = !entry.allowed
        val cancel = remember { FocusRequester() }
        GlassDialog(colors, if (allow) "Allow APK installs?" else "Deny APK installs?", onDismiss = { pending = null }) {
            Text(
                if (allow) "Allow " + entry.source.label + " to request APK installations from unknown sources?"
                else "Stop " + entry.source.label + " from requesting APK installations from unknown sources?",
                color = colors.ink, fontSize = 13.sp,
            )
            Pill("Cancel", colors, modifier = Modifier.fillMaxWidth(), focusRequester = cancel) { pending = null }
            Pill(if (allow) "Allow" else "Deny", colors, modifier = Modifier.fillMaxWidth(), destructive = !allow) {
                pending = null
                busy = true
                message = "Changing permission and reading it back..."
                scope.launch {
                    try {
                        val result = session.change(entry, allow, ::prompt)
                        entries = entries.orEmpty().map { if (it.source.pkg == result.source.pkg) result else it }
                        val verified = if (allow) result.allowed else result.mode in setOf("deny", "errored")
                        message = if (verified) result.source.label + ": " +
                            (if (result.allowed) "Allowed." else "Denied.")
                        else "Android returned " + result.mode + ". The requested change was not verified."
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { failed(e) }
                    finally { busy = false }
                }
            }
        }
        LaunchedEffect(entry.source.pkg) { runCatching { cancel.requestFocus() } }
    }
}

/** Reuses the same explicit, read-first flow without discarding the downloaded update. */
@Composable
internal fun UpdateInstallPermissionsDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    GlassDialog(colors, "Install permissions", onDismiss) {
        Column(
            Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InstallPermissionsPage(colors, Modifier.focusRequester(first), onlyPackage = context.packageName)
        }
        Pill("Android install settings", colors, modifier = Modifier.fillMaxWidth()) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        Pill("Done", colors, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
