package com.aktvhome.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.aktvhome.launcher.data.AppEntry
import com.aktvhome.launcher.data.AppsLayout
import com.aktvhome.launcher.data.AppsSort
import com.aktvhome.launcher.ui.theme.ThemeColors

/** Only replaces the collections/dock slot. The upper Home content stays owned by each theme. */
@Composable
fun UnifiedAppsSection(
    state: HavenState, colors: ThemeColors, entry: FocusRequester,
    focusUpper: () -> Unit, modifier: Modifier = Modifier, height: Dp,
    showScrollIndicator: Boolean = false, onLibraryFocus: ((Boolean) -> Unit)? = null,
) {
    val settings = state.settingsStore.settings
    val sidebar = settings.appsLayout == AppsLayout.SIDEBAR
    val smart = settings.appsLayout == AppsLayout.SMART_LIBRARY
    val apps = remember(state.apps, state.layoutStore.layout, settings.appsSort, state.arrivals) {
        state.libraryApps()
    }
    val recent = remember(state.apps, state.layoutStore.layout, state.arrivals) { state.recentlyUsedApps(5) }
    val scroll = rememberScrollState()
    val firstApp = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    LaunchedEffect(state.uninstallFocusPending) {
        if (state.uninstallFocusPending) {
            kotlinx.coroutines.delay(100)
            if (state.uninstallFocusPkg != null && apps.any { it.pkg == state.uninstallFocusPkg }) {
                runCatching { restoreFocus.requestFocus() }.onFailure { runCatching { entry.requestFocus() } }
            } else runCatching { entry.requestFocus() }
            state.consumeUninstallFocus()
        }
    }
    var sortExpanded by remember { mutableStateOf(false) }
    val selectSort: (AppsSort) -> Unit = { sort ->
        state.settingsStore.update { it.copy(appsSort = sort) }
        sortExpanded = false
    }
    Column(modifier.height(height).then(if (onLibraryFocus != null)
        Modifier.onFocusChanged { onLibraryFocus(it.hasFocus) }.focusGroup() else Modifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("All Apps", color = colors.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (!sidebar) {
                Box {
                    Pill(settings.appsSort.label + "  ▾", colors,
                        modifier = Modifier.focusRequester(entry)
                            .onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_UP) { focusUpper() },
                        onClick = { sortExpanded = true })
                    if (sortExpanded) {
                        HomeChoicePopup(colors, AppsSort.entries.map { it.label }, settings.appsSort.label,
                            onDismiss = { sortExpanded = false; runCatching { entry.requestFocus() } },
                            onSelect = { label -> selectSort(AppsSort.entries.first { it.label == label }) })
                    }
                }
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (sidebar) {
                val shape = RoundedCornerShape(14.dp)
                Column(Modifier.width(156.dp).fillMaxHeight().background(colors.glass, shape)
                    .border(1.dp, colors.edge, shape).verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AppsSort.entries.forEachIndexed { index, sort ->
                        Pill(sort.label, colors, selected = sort == settings.appsSort,
                            modifier = Modifier.fillMaxWidth()
                                .then(if (index == 0) Modifier.focusRequester(entry) else Modifier)
                                .focusProperties { right = firstApp }
                                .onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_UP, { index == 0 }) { focusUpper() },
                            onClick = { selectSort(sort) })
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (smart && recent.isNotEmpty()) {
                    Text("Recently used", color = colors.inkSoft, fontSize = 13.sp)
                    LibraryGrid(recent, 5, state, colors, firstApp)
                    Text("All apps", color = colors.inkSoft, fontSize = 13.sp)
                }
                if (apps.isEmpty()) Text("No visible apps", color = colors.inkSoft, fontSize = 13.sp)
                LibraryGrid(apps, if (sidebar) 4 else if (smart) 6 else settings.cardSize.columns,
                    state, colors, if (smart && recent.isNotEmpty()) null else firstApp,
                    if (sidebar) entry else null, restoreFocus)
                if (state.inputs.isNotEmpty() && state.layoutStore.layout.collections.any { it.isInputs && !it.hidden }) {
                    Text("Inputs", color = colors.inkSoft, fontSize = 13.sp)
                    state.inputs.chunked(4).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            line.forEach { input -> Pill(input.label, colors, onClick = { state.switchTo(input) }) }
                        }
                    }
                }
            }
        }
        if (showScrollIndicator) {
            Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.Center) {
                if (scroll.canScrollForward) Text("⌄", color = colors.inkSoft, fontSize = 14.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryGrid(
    apps: List<AppEntry>, columns: Int, state: HavenState, colors: ThemeColors,
    first: FocusRequester?, sidebar: FocusRequester? = null, restoreFocus: FocusRequester? = null,
) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 12.dp
        val width = (maxWidth - gap * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            apps.chunked(columns).forEachIndexed { row, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEachIndexed { col, app ->
                        key(app.pkg) {
                            val bring = remember { BringIntoViewRequester() }
                            AppCard(app, colors, width, moving = false,
                                modifier = Modifier.bringIntoViewRequester(bring)
                                    .then(if (restoreFocus != null && state.uninstallFocusPending && app.pkg == state.uninstallFocusPkg) Modifier.focusRequester(restoreFocus) else Modifier)
                                    .then(if (row == 0 && col == 0 && first != null) Modifier.focusRequester(first) else Modifier)
                                    .then(if (col == 0 && sidebar != null) Modifier.focusProperties { left = sidebar } else Modifier),
                                onFocused = { state.focusedApp = app; scope.launch { bring.bringIntoView() } },
                                onClick = { state.launch(app) },
                                onLongClick = { state.menuFor = app })
                        }
                    }
                }
            }
        }
    }
}
