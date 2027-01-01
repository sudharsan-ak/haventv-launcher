package com.aktvhome.launcher.ui

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aktvhome.launcher.data.AppEntry
import com.aktvhome.launcher.ui.theme.ThemeColors
import com.aktvhome.launcher.ui.settings.STACKED_GLASS
import com.aktvhome.launcher.ui.settings.glassPanel
import java.time.LocalTime
import java.time.format.DateTimeFormatter

fun clockText(now: LocalTime, h24: Boolean): String =
    now.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a"))

/**
 * Handles left/right/OK/back while [pkg] is in move mode. Returns true when the key was used.
 * Placed before [tvClickable] so it wins while moving.
 */
fun Modifier.moveKeys(state: HavenState, pkg: String, visible: List<String>): Modifier =
    onPreviewKeyEvent { e ->
        if (state.moving != pkg) return@onPreviewKeyEvent false
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent e.nativeKeyEvent.keyCode in MOVE_KEYS
        when (e.nativeKeyEvent.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { state.layoutStore.shiftApp(pkg, -1, visible); true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { state.layoutStore.shiftApp(pkg, +1, visible); true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK -> { state.moving = null; true }
            // Up/down are swallowed so focus can't wander off mid-move.
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> true
            else -> false
        }
    }

private val MOVE_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
)

/** 16:9 app card: the app's own TV banner, or its icon on a tinted glass tile. */
@Composable
fun AppCard(
    app: AppEntry,
    colors: ThemeColors,
    width: Dp,
    moving: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "cardScale")
    val shape = RoundedCornerShape(14.dp)
    val ring = when {
        moving -> colors.accent
        focused -> Color.White
        else -> colors.edge
    }
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
        Modifier
            .width(width)
            .height(width * 9f / 16f)
            .scale(scale)
            .shadow(if (focused) 18.dp else 0.dp, shape, ambientColor = app.color, spotColor = app.color)
            .clip(shape)
            .background(app.color.copy(alpha = 0.35f))
            .border(if (focused || moving) 3.dp else 1.dp, ring, shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .tvClickable(onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (app.banner != null) {
            Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(app.icon, app.label, Modifier.size(width * 0.26f))
                Spacer(Modifier.height(4.dp))
                Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (moving) {
            Text(
                "◀  move  ▶", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = 0.55f))
                    .fillMaxWidth().padding(vertical = 2.dp),
            )
        }
    }
    FocusedAppLabel(app.label, focused, colors, width)
    }
}

/** Fixed label slot: no reflow as focus moves between app tiles. */
@Composable
fun FocusedAppLabel(label: String, focused: Boolean, colors: ThemeColors, width: Dp) {
    Box(Modifier.width(width).height(24.dp).padding(top = 5.dp),
        contentAlignment = Alignment.Center) {
        if (focused) Text(label, color = colors.ink, fontSize = 12.sp,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Round glass gear at the top right that opens quick settings. */
@Composable
fun GearButton(colors: ThemeColors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TopActionButton(Icons.Rounded.Settings, "Settings", colors, modifier, onClick)
}

/** Opens the existing Watch Now drawer when the large Home cards are hidden. */
@Composable
fun WatchNowButton(colors: ThemeColors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TopActionButton(Icons.Rounded.LiveTv, "Open Watch Now", colors, modifier, onClick)
}

/** Round glass search button beside the gear on both themes. */
@Composable
fun SearchButton(colors: ThemeColors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TopActionButton(Icons.Rounded.Search, "Search Haven", colors, modifier, onClick)
}

@Composable
fun AppsLayoutButton(state: HavenState, colors: ThemeColors, modifier: Modifier = Modifier) {
    val settings = state.settingsStore.settings
    val trigger = remember { FocusRequester() }
    var expanded by remember { mutableStateOf(false) }
    Box {
        TopActionButton(CollectionIcons.of("dots"), "Apps layout", colors,
            modifier.focusRequester(trigger)) { expanded = true }
        if (expanded) {
            HomeChoicePopup(
                colors, com.aktvhome.launcher.data.AppsLayout.entries.map { it.label },
                settings.appsLayout.label,
                onDismiss = { expanded = false; runCatching { trigger.requestFocus() } },
                onSelect = { label ->
                    state.settingsStore.update { old ->
                        old.copy(appsLayout = com.aktvhome.launcher.data.AppsLayout.entries.first { it.label == label })
                    }
                },
            )
        }
    }
}

/** Anchored, focusable menu using the same glass and pill primitives as Settings. */
@Composable
fun HomeChoicePopup(
    colors: ThemeColors, options: List<String>, selected: String,
    onDismiss: () -> Unit, onSelect: (String) -> Unit,
) {
    val selectedFocus = remember { FocusRequester() }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = remember {
            object : androidx.compose.ui.window.PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: androidx.compose.ui.unit.IntRect,
                    windowSize: androidx.compose.ui.unit.IntSize,
                    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                    popupContentSize: androidx.compose.ui.unit.IntSize,
                ): androidx.compose.ui.unit.IntOffset {
                    val x = (anchorBounds.right - popupContentSize.width)
                        .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                    val below = anchorBounds.bottom
                    val y = if (below + popupContentSize.height <= windowSize.height) below
                        else (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
                    return androidx.compose.ui.unit.IntOffset(x, y)
                }
            }
        },
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(210.dp)
                .glassPanel(colors, RoundedCornerShape(18.dp), alpha = STACKED_GLASS)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            options.forEach { option ->
                Pill(option + if (option == selected) "  ✓" else "", colors,
                    selected = option == selected,
                    modifier = Modifier.fillMaxWidth(),
                    focusRequester = if (option == selected) selectedFocus else null,
                    onClick = { onSelect(option); onDismiss() })
            }
        }
        LaunchedEffect(Unit) { runCatching { selectedFocus.requestFocus() } }
    }
}

@Composable
private fun TopActionButton(icon: ImageVector, label: String, colors: ThemeColors, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (focused) colors.pill else colors.glass)
            .border(1.dp, if (focused) colors.accent else colors.edge, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (focused) colors.pillInk else colors.ink, modifier = Modifier.size(22.dp))
    }
}

/** A collection's icon on a small glass square. */
@Composable
fun IconBadge(icon: String, colors: ThemeColors, size: Dp = 30.dp, tint: Color = colors.ink) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(colors.glass)
            .border(1.dp, colors.edge, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(CollectionIcons.of(icon), null, tint = tint, modifier = Modifier.size(size * 0.62f))
    }
}

/** 16:9 glass card for one HDMI input, sized like an app card. */
@Composable
fun InputCard(
    label: String,
    colors: ThemeColors,
    width: Dp,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "inputScale")
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .width(width)
            .height(width * 9f / 16f)
            .scale(scale)
            .clip(shape)
            .background(if (focused) colors.pill else colors.glass)
            .border(if (focused) 3.dp else 1.dp, if (focused) colors.accent else colors.edge, shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .tvClickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val ink = if (focused) colors.pillInk else colors.ink
        Icon(CollectionIcons.of("hdmi"), null, tint = ink, modifier = Modifier.size(30.dp))
        Text(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A focusable text pill used for nav, chips and dialog buttons. */
@Composable
fun Pill(
    text: String,
    colors: ThemeColors,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    icon: ImageVector? = null,
    onFocused: () -> Unit = {},
    /** For screens that manage D-pad focus themselves instead of Compose focus traversal. */
    forceFocused: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val visuallyFocused = focused || forceFocused
    val bg = when {
        visuallyFocused -> colors.pill
        selected -> colors.pill.copy(alpha = 0.22f)
        else -> colors.glass
    }
    val ink = if (destructive) {
        if (visuallyFocused) Color(0xFF9B2525) else Color(0xFFFF9999)
    } else if (visuallyFocused) colors.pillInk else colors.ink
    Row(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, if (selected) colors.accent else colors.edge, RoundedCornerShape(50))
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
        Text(text, color = ink, fontSize = 14.sp, fontWeight = if (selected || visuallyFocused) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

/**
 * A small titled dialog (date menu, team picker, app menu…) in the same frosted glass as the
 * panels, at the opacity of anything stacked over another panel.
 */
@Composable
fun GlassDialog(colors: ThemeColors, title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(360.dp)
                .glassPanel(colors, RoundedCornerShape(22.dp), alpha = STACKED_GLASS)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = colors.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** Menu shown when OK is held on an app. */
@Composable
fun AppMenuDialog(
    app: AppEntry,
    colors: ThemeColors,
    onMove: (() -> Unit)?,
    onMoveTo: () -> Unit,
    onHide: () -> Unit,
    onAppSettings: () -> Unit,
    onUninstall: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    GlassDialog(colors, app.label, onDismiss) {
        if (onMove != null) Pill("Move", colors, modifier = Modifier.fillMaxWidth(), focusRequester = first, onClick = onMove)
        Pill("Move to collection…", colors, modifier = Modifier.fillMaxWidth(), focusRequester = if (onMove == null) first else null, onClick = onMoveTo)
        Pill("Hide", colors, modifier = Modifier.fillMaxWidth(), onClick = onHide)
        Pill("App settings", colors, modifier = Modifier.fillMaxWidth(), onClick = onAppSettings)
        if (onUninstall != null) Pill("Uninstall", colors, modifier = Modifier.fillMaxWidth(), destructive = true, onClick = onUninstall)
        Pill("Cancel", colors, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
fun CollectionPickerDialog(
    colors: ThemeColors,
    names: List<Pair<String, String>>,
    currentId: String?,
    onPick: (String) -> Unit,
    onNew: (() -> Unit)?,
    onDismiss: () -> Unit,
    title: String = "Move to",
) {
    val first = remember { FocusRequester() }
    GlassDialog(colors, title, onDismiss) {
        Column(Modifier.height(280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, (id, name) ->
                Pill(
                    name, colors, selected = id == currentId, modifier = Modifier.fillMaxWidth(),
                    focusRequester = if (i == 0) first else null, onClick = { onPick(id) },
                )
            }
            if (onNew != null) Pill("+ New collection", colors, modifier = Modifier.fillMaxWidth(), onClick = onNew)
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
fun TextInputDialog(
    colors: ThemeColors,
    title: String,
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    maxLength: Int = 40,
) {
    var value by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    GlassDialog(colors, title, onDismiss) {
        BasicTextField(
            value = value,
            onValueChange = { value = it.take(maxLength) },
            singleLine = true,
            textStyle = TextStyle(color = colors.ink, fontSize = 18.sp),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(field)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.glass)
                .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Save", colors, onClick = { if (value.isNotBlank()) onSave(value) })
            Pill("Cancel", colors, onClick = onDismiss)
        }
    }
    LaunchedEffect(Unit) {
        runCatching { field.requestFocus() }
        keyboard?.show()
    }
}
