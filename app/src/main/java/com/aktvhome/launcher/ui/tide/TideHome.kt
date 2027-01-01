package com.aktvhome.launcher.ui.tide

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aktvhome.launcher.data.AppEntry
import com.aktvhome.launcher.data.AppsLayout
import com.aktvhome.launcher.ui.UnifiedAppsSection
import com.aktvhome.launcher.data.Background
import com.aktvhome.launcher.data.Motion
import com.aktvhome.launcher.ui.PhotoBackdrop
import com.aktvhome.launcher.ui.homeShown
import com.aktvhome.launcher.ui.AppMenuOverlays
import com.aktvhome.launcher.ui.CollectionIcons
import com.aktvhome.launcher.ui.AppsLayoutButton
import com.aktvhome.launcher.ui.FocusedAppLabel
import com.aktvhome.launcher.ui.GearButton
import com.aktvhome.launcher.ui.WatchNowButton
import com.aktvhome.launcher.ui.CollapsedAppsHandle
import com.aktvhome.launcher.ui.SlidingApps
import com.aktvhome.launcher.ui.collapseOnLastDown
import com.aktvhome.launcher.ui.SearchButton
import androidx.compose.ui.platform.LocalContext
import com.aktvhome.launcher.ui.HavenState
import com.aktvhome.launcher.ui.Overlay
import com.aktvhome.launcher.ui.Pill
import com.aktvhome.launcher.ui.clockText
import com.aktvhome.launcher.ui.rememberHeadline
import com.aktvhome.launcher.ui.moveKeys
import com.aktvhome.launcher.ui.rememberAmbientSeconds
import com.aktvhome.launcher.ui.onKeyDown
import com.aktvhome.launcher.ui.watch.SmartStrip
import com.aktvhome.launcher.ui.watch.stripVisible
import com.aktvhome.launcher.ui.rememberWrapRow
import android.view.KeyEvent
import com.aktvhome.launcher.ui.theme.ThemeColors
import com.aktvhome.launcher.ui.tvClickable
import androidx.compose.ui.focus.focusProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun TideHome(state: HavenState, colors: ThemeColors, preview: Boolean = false) {
    val settings = state.settingsStore.settings
    val unified = settings.appsLayout != AppsLayout.CATEGORIES
    val libraryFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val motion = if (preview) Motion.OFF else settings.motion
    val shown = state.shownCollections()
    val current = state.currentCollection(shown)
    // Chips: every shown collection, Inputs included. Settings is the gear at the top right, as on every theme.
    val chips = rememberWrapRow(shown.size)
    val currentIndex = shown.indexOfFirst { it.collection.id == current?.collection?.id }.coerceAtLeast(0)
    val showStrip = settings.showWatchNowCards && state.stripVisible()
    val stripFirst = remember { FocusRequester() }
    val headerWatchFocus = remember { FocusRequester() }
    val headerSearchFocus = remember { FocusRequester() }
    val collapsedHandleFocus = remember { FocusRequester() }
    var appsCollapsed by remember { mutableStateOf(false) }
    var restoreDockFocus by remember { mutableStateOf(false) }
    var lastDockIndex by remember { mutableStateOf(0) }
    // The dock (apps, or HDMI inputs). One instance so the chips can move focus into it.
    val dockRow = rememberWrapRow(if (current?.isInputs == true) state.inputs.size else current?.apps?.size ?: 0)
    // Keep the existing dock's measured height even after its children leave the
    // composition. Otherwise Tide's weighted spacer would pull the Watch Now row down.
    var appsSlotHeightPx by remember(settings.cardSize, current?.isInputs) { mutableStateOf(0) }
    val density = LocalDensity.current
    var libraryFocused by remember(settings.appsLayout) { mutableStateOf(false) }
    val compact = unified && libraryFocused && !appsCollapsed
    val progress by animateFloatAsState(if (compact) 1f else 0f,
        animationSpec = if (motion == Motion.OFF) snap() else tween(220), label = "libraryClock")
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val normalHeight = if (appsSlotHeightPx > 0) with(density) { appsSlotHeightPx.toDp() }
        else (110 + 76 * settings.cardSize.scale).dp
    val expandedHeight = (screenHeight - 220).coerceAtLeast(140).dp
    val libraryHeight by animateDpAsState(
        if (compact) maxOf(normalHeight, expandedHeight) else normalHeight,
        animationSpec = if (motion == Motion.OFF) snap() else tween(220), label = "libraryHeight")
    // FocusRequester.requestFocus() returns Unit in Haven's Compose 1.7.x.
    // Request focus on the upper control while the collapsing app is still mounted.
    // A missing first card falls back to the header action, without focusing the handle.
    val focusUpper: () -> Unit = {
        val preferred = when {
            showStrip -> stripFirst
            !settings.showWatchNowCards -> headerWatchFocus
            else -> headerSearchFocus
        }
        runCatching { preferred.requestFocus() }
            .onFailure { runCatching { headerSearchFocus.requestFocus() } }
    }
    val collapseApps: () -> Unit = {
        if (!appsCollapsed && state.moving == null && state.overlay == Overlay.NONE) {
            // Transfer focus before the dock leaves the focus tree.
            focusUpper()
            restoreDockFocus = true
            appsCollapsed = true
        }
    }
    val expandApps: () -> Unit = { appsCollapsed = false }

    LaunchedEffect(appsCollapsed, showStrip, settings.showWatchNowCards) {
        if (appsCollapsed) {
            delay(80)
            focusUpper()
        } else if (restoreDockFocus) {
            delay(75)
            if (unified) {
                runCatching { libraryFocus.requestFocus() }
            } else {
            if ((current?.isInputs == true && state.inputs.isNotEmpty()) ||
                (current?.isInputs != true && current?.apps?.isNotEmpty() == true)
            ) dockRow.focus(lastDockIndex) else if (unified) runCatching { libraryFocus.requestFocus() } else chips.focus(currentIndex)
            }
            restoreDockFocus = false
        }
    }

    // The greeting fades in each time home comes back into view; with Motion off it just appears.
    val greetAlpha = remember { Animatable(1f) }
    LaunchedEffect(state.arrivals, motion) {
        if (motion == Motion.OFF) {
            greetAlpha.snapTo(1f)
        } else {
            greetAlpha.snapTo(0f)
            withContext(RealSpeed) { greetAlpha.animateTo(1f, tween(1_200)) }
        }
    }

    // Wallpaper view (Back on Home) fades the layout out, leaving just the background.
    val homeAlpha = if (preview) 1f else homeShown(state)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.bgTop, colors.bgMid, colors.bgBottom))),
    ) {
        val photo = state.wallpapers.current
        if (settings.bgTide == Background.PHOTO && photo != null) {
            PhotoBackdrop(photo, state.dayness(), state.wallpapers.credit.takeIf { settings.wallCredit }, tint = homeAlpha,
                fit = settings.wallpaperMode == com.aktvhome.launcher.data.WallpaperMode.MY_PHOTO &&
                    settings.wallpaperFit == com.aktvhome.launcher.data.WallpaperFit.FIT)
        } else {
            TideBackdrop(colors, motion)
        }

        // Keep Tide's centered clock and headline. The Watch Now shortcut joins the
        // two top-right actions only when the large Watch Now strip is hidden.
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 44.dp, end = 48.dp).graphicsLayer { alpha = homeAlpha },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val downTarget = if (showStrip) stripFirst else
                if (appsCollapsed) collapsedHandleFocus else if (unified) libraryFocus else chips.requester(currentIndex)
            if (!settings.showWatchNowCards) {
                WatchNowButton(colors, Modifier.focusRequester(headerWatchFocus).focusProperties { down = downTarget }) {
                    state.overlay = Overlay.WATCH
                }
            }
            SearchButton(colors, Modifier.focusRequester(headerSearchFocus).focusProperties { down = downTarget }) { state.overlay = Overlay.SEARCH }
            AppsLayoutButton(state, colors, Modifier.focusProperties { down = downTarget })
            GearButton(colors, Modifier.focusProperties { down = downTarget }) { state.overlay = Overlay.QUICK }
        }

        Column(Modifier.fillMaxSize().graphicsLayer { alpha = homeAlpha }, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(36.dp))
            Text(
                state.greetingLine().orEmpty(),
                color = colors.inkSoft, fontSize = (20f - 4f * progress).sp, fontWeight = FontWeight.Light,
                modifier = Modifier.height((28f - 4f * progress).dp).graphicsLayer { alpha = greetAlpha.value },
            )
            val clock = clockText(state.now, settings.clock24).removeSuffix(" AM").removeSuffix(" PM")
            Text(clock, color = colors.ink, fontSize = (120f - 76f * progress).sp, fontWeight = FontWeight.Thin, letterSpacing = (-4).sp)
            Text(
                java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE · MMMM d")).uppercase(),
                color = colors.inkSoft, fontSize = (15f - 4f * progress).sp, fontWeight = FontWeight.Light, letterSpacing = (4f - 2f * progress).sp,
            )
            // Shared Home headline: understated, like the greeting above the clock.
            // Reserve room for two lines so the rest of Tide never jumps on a text update.
            Box(Modifier.fillMaxWidth().height((60f - 30f * progress).dp).padding(start = 72.dp, end = 72.dp, top = (12f - 6f * progress).dp),
                contentAlignment = Alignment.TopCenter) {
                Crossfade(targetState = rememberHeadline(state, preview), animationSpec = tween(600), label = "tideHeadline") { line ->
                    Text(line, color = colors.inkSoft, fontSize = (20f - 6f * progress).sp, fontWeight = FontWeight.Light,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.weight(1f))

            // Reserve the same 68 dp strip slot even when cards are hidden. The
            // collection chips and dock keep their original screen positions.
            if (showStrip) {
                SmartStrip(
                    state, colors, stripFirst,
                    Modifier.fillMaxWidth().padding(horizontal = 96.dp)
                        .onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN) {
                            if (appsCollapsed) runCatching { collapsedHandleFocus.requestFocus() }
                            else if (unified) runCatching { libraryFocus.requestFocus() } else chips.focus(currentIndex)
                        },
                )
            } else {
                Spacer(Modifier.height(68.dp))
            }
            Spacer(Modifier.height(18.dp))

            // Tide's Watch Now strip and centered clock stay fixed. The empty dock slot
            // is retained when its content animates below the screen.
            Box(
                Modifier.fillMaxWidth().then(
                    if (unified) Modifier.height(libraryHeight)
                    else if (appsSlotHeightPx > 0) Modifier.height(with(density) { appsSlotHeightPx.toDp() })
                    else Modifier
                ),
            ) {
                SlidingApps(visible = !appsCollapsed, motion = motion) {
                    if (unified) {
                        UnifiedAppsSection(state, colors, libraryFocus, focusUpper,
                            Modifier.fillMaxWidth().padding(horizontal = 48.dp),
                            height = libraryHeight, showScrollIndicator = true,
                            onLibraryFocus = { libraryFocused = it })
                    } else Column(
                        Modifier.fillMaxWidth().onSizeChanged { size ->
                            if (!appsCollapsed && size.height > 0 && appsSlotHeightPx != size.height)
                                appsSlotHeightPx = size.height
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LazyRow(
                            state = chips.state,
                            modifier = chips.keys,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 6.dp),
                        ) {
                            itemsIndexed(shown, key = { _, sc -> sc.collection.id }) { i, sc ->
                                Pill(
                                    sc.collection.name, colors,
                                    selected = sc.collection.id == current?.collection?.id,
                                    // Down enters this collection at the app last opened from it (or the first).
                                    modifier = chips.item(i)
                                        .collapseOnLastDown({
                                            if (sc.isInputs) state.inputs.isEmpty() else sc.apps.isEmpty()
                                        }, collapseApps)
                                        .onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, {
                                            if (sc.isInputs) state.inputs.isNotEmpty() else sc.apps.isNotEmpty()
                                        }) {
                                            dockRow.focus(if (sc.isInputs) 0 else state.entryIndex(sc))
                                        },
                                    icon = CollectionIcons.of(sc.collection.icon),
                                    // Leaving the dock drops the app name so the label shows the collection again.
                                    onFocused = { chips.onItemFocused(i); state.selectedCollection = sc.collection.id; state.focusedApp = null },
                                ) { state.selectedCollection = sc.collection.id }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            state.focusedApp?.label ?: current?.collection?.name.orEmpty(),
                            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(8.dp))

                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.glass)
                                .border(1.dp, colors.edge, RoundedCornerShape(50))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                current?.isInputs == true -> {
                                    val dock = dockRow
                                    LazyRow(
                                        state = dock.state,
                                        modifier = dock.keys
                                            .collapseOnLastDown({ dock.count > 0 && state.moving == null }, collapseApps)
                                            .onKeyDown(KeyEvent.KEYCODE_DPAD_UP) { chips.focus(currentIndex) },
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        itemsIndexed(state.inputs, key = { _, input -> input.id }) { i, input ->
                                            Pill(
                                                input.label, colors, modifier = dock.item(i), icon = CollectionIcons.of("hdmi"),
                                                onFocused = { dock.onItemFocused(i); lastDockIndex = i },
                                            ) { state.switchTo(input) }
                                        }
                                    }
                                }
                                current == null || current.apps.isEmpty() ->
                                    Text("Empty. Hold OK on any app to move it here.", color = colors.ink, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                                else -> {
                                    val visible = current.apps.map { it.pkg }
                                    val dock = dockRow.also { it.paused = state.moving != null }
                                    LazyRow(
                                        state = dock.state,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                        modifier = Modifier.height((76 * settings.cardSize.scale + 24).dp).then(dock.keys)
                                            .collapseOnLastDown({ dock.count > 0 && state.moving == null }, collapseApps)
                                            .onKeyDown(KeyEvent.KEYCODE_DPAD_UP, { state.moving == null }) { chips.focus(currentIndex) },
                                    ) {
                                        itemsIndexed(current.apps, key = { _, app -> app.pkg }) { i, app ->
                                            DockIcon(state, app, colors, visible, settings.cardSize.scale, dock.item(i)) {
                                                dock.onItemFocused(i)
                                                lastDockIndex = i
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(if (current?.isInputs == false && current.apps.isNotEmpty()) 6.dp else 30.dp))
                    }
                }
            }
        }
        if (appsCollapsed) {
            CollapsedAppsHandle(
                colors = colors,
                focusRequester = collapsedHandleFocus,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .graphicsLayer { alpha = homeAlpha },
                expand = expandApps,
                leaveToUpperControls = focusUpper,
            )
        }
    }

    AppMenuOverlays(state, colors)

    LaunchedEffect(state.uninstallFocusPending) {
        if (state.uninstallFocusPending && !unified) {
            delay(100)
            val index = current?.apps?.indexOfFirst { it.pkg == state.uninstallFocusPkg } ?: -1
            if (index >= 0) dockRow.focus(index)
            else if (shown.isNotEmpty()) chips.focus(currentIndex) else focusUpper()
            state.consumeUninstallFocus()
        }
    }

    // Closing settings returns focus to the collection you were on before opening them.
    // Not while the Last night recap holds focus; closing it brings focus to the first row.
    LaunchedEffect(state.overlay) {
        if (state.overlay == Overlay.NONE && (unified || shown.isNotEmpty()) && !state.popupShowing) {
            delay(80) // let the closing window hand focus back first
            if (appsCollapsed) {
                focusUpper()
            } else {
                if (unified) runCatching { libraryFocus.requestFocus() } else {
                    chips.state.scrollToItem(currentIndex)
                    runCatching { chips.requester(currentIndex).requestFocus() }
                }
            }
        }
    }

    LaunchedEffect(shown.isNotEmpty(), state.homePresses, unified) {
        if ((unified || shown.isNotEmpty()) && !state.popupShowing) {
            if (appsCollapsed) {
                focusUpper()
            } else {
                if (unified) runCatching { libraryFocus.requestFocus() } else {
                    chips.state.scrollToItem(0)
                    runCatching { chips.requester(0).requestFocus() }
                }
            }
        }
    }
}

/** Lets the greeting fade run even with the TV's system animations switched off. */
private object RealSpeed : MotionDurationScale {
    override val scaleFactor = 1f
}

@Composable
private fun DockIcon(
    state: HavenState,
    app: AppEntry,
    colors: ThemeColors,
    visible: List<String>,
    scale: Float,
    modifier: Modifier,
    onFocused: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val moving = state.moving == app.pkg
    val size by animateFloatAsState((if (focused) 60f else 48f) * scale, label = "dockSize")
    Column(modifier.width((88 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.height((60 * scale).dp), contentAlignment = Alignment.Center) {
    Box(
        Modifier
            .size(size.dp)
            .shadow(if (focused) 16.dp else 0.dp, CircleShape, ambientColor = app.color, spotColor = app.color)
            .clip(CircleShape)
            .background(app.color.copy(alpha = 0.55f))
            .border(if (focused || moving) 3.dp else 1.dp, if (moving) colors.accent else if (focused) Color.White else colors.edge, CircleShape)
            .moveKeys(state, app.pkg, visible)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) { state.focusedApp = app; onFocused() } }
            .tvClickable(onLongClick = { state.menuFor = app }) { state.launch(app) },
        contentAlignment = Alignment.Center,
    ) {
        Image(app.icon, app.label, Modifier.size((size * 0.62f).dp))
    }
    }
    FocusedAppLabel(app.label, focused, colors, (88 * scale).dp)
    }
}

/** Sun or moon, its shimmer on the water, and three rolling waves. */
@Composable
fun TideBackdrop(colors: ThemeColors, motion: Motion, modifier: Modifier = Modifier.fillMaxSize()) {
    val seconds = rememberAmbientSeconds(motion)
    val still = motion == Motion.OFF

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val t = seconds.value
        // Each wave layer rolls at its own pace; the shimmer breathes every 3.5 s.
        val p1 = (t / 18f) % 1f
        val p2 = (t / 26f) % 1f
        val p3 = (t / 36f) % 1f
        val shimmer = 0.575f + 0.225f * sin(t * 2 * PI.toFloat() / 3.5f)
        val orb = Offset(w * 0.73f, h * 0.2f)
        drawCircle(Brush.radialGradient(listOf(colors.glow, Color.Transparent), orb, w * 0.12f), w * 0.12f, orb)
        drawCircle(colors.accent, w * 0.04f, orb)

        drawWave(colors.wave3, h * 0.55f, h * 0.025f, if (still) 0f else p3)
        drawWave(colors.wave2, h * 0.64f, h * 0.03f, if (still) 0f else p2)
        // Shimmer stays in the band between the horizon and the collection chips.
        for (i in 0 until 4) {
            val sw = w * (0.05f + i * 0.016f)
            drawRoundRect(
                colors.accent.copy(alpha = if (still) 0.5f else shimmer),
                topLeft = Offset(orb.x - sw / 2 - i * 4f, h * (0.565f + i * 0.014f)),
                size = androidx.compose.ui.geometry.Size(sw, 5f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f),
            )
        }
        drawWave(colors.wave1, h * 0.76f, h * 0.022f, if (still) 0f else p1)
    }
}

private fun DrawScope.drawWave(color: Color, baseY: Float, amp: Float, phase: Float) {
    val w = size.width
    val path = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, baseY)
        var x = 0f
        while (x <= w) {
            val y = baseY + amp * sin((x / w * 2 * PI + phase * 2 * PI).toFloat())
            lineTo(x, y)
            x += 12f
        }
        lineTo(w, size.height)
        close()
    }
    drawPath(path, color)
}
