package dev.local.tvlauncher

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Accent = Color(0xFFFFC21A)
private val TextPrimary = Color(0xFFF4F6FB)
private val TextDim = Color(0xFFA9B3CC)
private val PanelFill = Color(0x331B2744)
private val PanelBorder = Color(0x26FFFFFF)

private val PreferredApps = listOf(
    "com.google.android.youtube.tv", "com.netflix.ninja", "com.spotify.tv.android",
    "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus", "com.google.android.youtube",
)

@OptIn(ExperimentalFoundationApi::class) // LocalBringIntoViewSpec for the start-aligned carousel
@Composable
fun LauncherScreen(prefs: Prefs, appsTick: Int, homeTick: Int) {
    val ctx = LocalContext.current
    // Reloads only when packages change (appsTick) or a launch failed (localReload) - not on every resume.
    var localReload by remember { mutableIntStateOf(0) }
    val apps by produceState(emptyList<AppEntry>(), appsTick, localReload) {
        value = withContext(Dispatchers.Default) { AppRepository.load(ctx) }
    }

    var pinned by remember { mutableStateOf(prefs.pinned()) }
    var recents by remember { mutableStateOf(prefs.recents()) }
    var focused by remember { mutableStateOf<AppEntry?>(null) }
    var focusedSource by remember { mutableStateOf<InputSource?>(null) }
    var systemHero by remember { mutableStateOf<Pair<String, String>?>(null) } // title to hint, for dock buttons
    var showAll by remember { mutableStateOf(false) }
    val sourcesAvailable = remember { InputSources.isAvailable(ctx) }

    fun focusApp(app: AppEntry?) { focused = app; focusedSource = null; systemHero = null }
    fun focusSource(source: InputSource) { focused = null; focusedSource = source; systemHero = null }
    fun focusSystem(title: String, hint: String) { focused = null; focusedSource = null; systemHero = title to hint }

    // First run: seed favorites with well-known apps that are installed, then fill with the first few apps.
    LaunchedEffect(apps) {
        if (apps.isNotEmpty() && !prefs.hasPinned) {
            val byPkg = apps.associateBy { it.packageName }
            val seed = (PreferredApps.mapNotNull { byPkg[it]?.packageName } + apps.map { it.packageName })
                .distinct().take(8)
            prefs.setPinned(seed)
            pinned = seed
        }
        // Drop favorites/recents whose app was uninstalled, so they don't come back on reinstall.
        if (apps.isNotEmpty()) {
            val (keepPinned, keepRecents) = withContext(Dispatchers.IO) {
                prefs.pinned().filter { AppRepository.isInstalled(ctx, it) } to
                    prefs.recents().filter { AppRepository.isInstalled(ctx, it) }
            }
            if (keepPinned.size != prefs.pinned().size) { prefs.setPinned(keepPinned); pinned = keepPinned }
            if (keepRecents.size != prefs.recents().size) { prefs.setRecents(keepRecents); recents = keepRecents }
        }
    }

    val byPkg = remember(apps) { apps.associateBy { it.packageName } }
    val favorites = pinned.mapNotNull { byPkg[it] }
    // Dock: DockSlots tiles before the divider - most recent apps first, then input sources at the end.
    // Excluded apps are filtered out *before* counting, so using one never pushes a real app out.
    val dockEntries: List<Any> = run {
        val sources = if (sourcesAvailable) InputSources.dock else emptyList()
        val excluded = if (sourcesAvailable) DockExcludedPackages + InputSources.REPLACED_DOCK_PACKAGE else DockExcludedPackages
        val dockApps = (recents.mapNotNull { byPkg[it] } + apps)
            .distinctBy { it.packageName }
            .filterNot { it.packageName in excluded }
            .take((DockSlots - sources.size).coerceAtLeast(0))
        dockApps + sources
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun open(app: AppEntry) {
        if (AppRepository.launch(ctx, app)) {
            prefs.addRecent(app.packageName)
            recents = prefs.recents()
        } else {
            toast("Couldn't open ${app.label}")
            localReload++ // the app may have been removed or disabled: refresh the list
        }
    }

    fun togglePin(app: AppEntry) {
        val next = if (app.packageName in pinned) pinned - app.packageName else pinned + app.packageName
        prefs.setPinned(next)
        pinned = next
    }

    // A launcher must never finish on Back: close All apps if open, otherwise do nothing.
    BackHandler(enabled = true) { if (showAll) showAll = false }

    val first = remember { FocusRequester() }
    val rowState = rememberLazyListState()
    // Home pressed while already home: close All apps and go back to the first favorite.
    LaunchedEffect(homeTick) {
        if (homeTick == 0) return@LaunchedEffect
        showAll = false
        runCatching { rowState.scrollToItem(0) }
        runCatching { first.requestFocus() }
    }
    val now = rememberMinuteClock()

    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                listOf(Color(0xFF050A1B), Color(0xFF0A1838), Color(0xFF0D2B52)),
                start = Offset(0f, 0f), end = Offset(2400f, 1400f),
            )
        )
    ) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 26.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Accent)) {
                Box(Modifier.align(Alignment.Center).size(10.dp).clip(CircleShape).background(Color(0xFF0A1838)))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Clock(now)
                WifiIndicator(color = TextPrimary, dimColor = Color(0x40FFFFFF), offlineColor = Color(0xFFFF8A80))
            }
        }

        // Hero (updates with focus)
        Column(Modifier.align(Alignment.CenterStart).padding(start = 48.dp, bottom = 40.dp).width(250.dp)) {
            val source = focusedSource
            BasicText(
                when {
                    systemHero != null -> "SYSTEM"
                    source != null -> "INPUT"
                    focused == null -> "WELCOME"
                    focused!!.packageName in pinned -> "FAVORITE"
                    else -> "APP"
                },
                style = TextStyle(color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
            )
            Spacer(Modifier.height(8.dp))
            BasicText(
                systemHero?.first ?: source?.label ?: focused?.label ?: greeting(now),
                style = TextStyle(color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 38.sp),
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            BasicText(
                systemHero?.second ?: if (source != null) "Press OK to switch to this input"
                else focused?.let { "Press OK to open · Menu or hold OK to ${if (it.packageName in pinned) "unpin" else "pin"}" }
                    ?: "Pick something to watch",
                style = TextStyle(color = TextDim, fontSize = 12.sp),
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.width(60.dp).height(3.dp).clip(CircleShape).background(Accent))
        }

        // Favorites row
        Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.62f).padding(bottom = 40.dp)) {
            BasicText(
                "Favorites",
                style = TextStyle(color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                modifier = Modifier.padding(start = RowStartPadding, bottom = 2.dp),
            )
            LaunchedEffect(favorites.isNotEmpty()) {
                if (favorites.isNotEmpty() && !showAll) runCatching { first.requestFocus() }
            }
            // Scroll so the focused card always sits at the row's start: the previous card then slides
            // fully out of view instead of being cut in half by the row's edge.
            val density = LocalDensity.current
            val startAligned = remember(density) {
                val startPx = with(density) { RowStartPadding.toPx() }
                object : BringIntoViewSpec {
                    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                        offset - startPx
                }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides startAligned) {
                LazyRow(
                    state = rowState,
                    modifier = Modifier.fillMaxWidth().height(CardFocusedHeight + 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(RowSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = RowStartPadding, end = 48.dp),
                ) {
                    items(favorites, key = { it.packageName }) { app ->
                        val mod = if (app == favorites.first()) Modifier.focusRequester(first) else Modifier
                        FavoriteCard(
                            app = app, modifier = mod,
                            onFocus = { focusApp(app) }, onClick = { open(app) }, onMenu = { togglePin(app) },
                        )
                    }
                }
            }
        }

        // Dock
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp)
                .clip(RoundedCornerShape(24.dp)).background(PanelFill)
                .border(1.dp, PanelBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dockEntries.forEach { entry ->
                when (entry) {
                    is AppEntry -> FocusItem(
                        modifier = Modifier.size(DockButton), shape = CircleShape, scaleTo = 1.12f,
                        onFocus = { focusApp(entry) }, onClick = { open(entry) }, onMenu = { togglePin(entry) },
                    ) { _ ->
                        DockCircle {
                            val custom = CustomDockGlyphs[entry.packageName]
                            when {
                                custom != null -> custom()
                                entry.packageName in ColorDockPackages ->
                                    Image(entry.icon, entry.label, Modifier.size(DockIcon), contentScale = ContentScale.Fit)
                                else -> Image(entry.glyph, entry.label, Modifier.size(DockIcon), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                    is InputSource -> FocusItem(
                        modifier = Modifier.size(DockButton), shape = CircleShape, scaleTo = 1.12f,
                        onFocus = { focusSource(entry) },
                        onClick = { if (!InputSources.switchTo(ctx, entry)) toast("Couldn't switch to ${entry.label}") },
                        onMenu = {},
                    ) { _ -> SourceTile() }
                }
            }
            Box(Modifier.width(1.dp).height(30.dp).background(PanelBorder))
            FocusItem(
                modifier = Modifier.size(DockButton), shape = CircleShape, scaleTo = 1.12f,
                onFocus = { focusSystem("Settings", "Press OK to open TV settings") },
                onClick = {
                    val ok = runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                    if (!ok) toast("Couldn't open Settings")
                },
                onMenu = {},
            ) { _ -> GearGlyph() }
            FocusItem(
                modifier = Modifier.size(DockButton), shape = CircleShape, scaleTo = 1.12f,
                onFocus = { focusSystem("All apps", "Press OK to see every installed app") }, onClick = { showAll = true }, onMenu = {},
            ) { _ -> GridGlyph() }
        }

        if (showAll) AllApps(apps, pinned, onOpen = { open(it) }, onTogglePin = { togglePin(it) }, onClose = { showAll = false })
    }
}

// Dock buttons: every item uses the Settings button's look - a round, translucent tile with the icon centred.
private val DockButton = 46.dp
private val DockIcon = 26.dp
private val DockFill = Color(0x22FFFFFF)

/** Tiles before the dock divider (apps + input sources). */
private const val DockSlots = 3

/** Apps never shown in the dock. */
private val DockExcludedPackages = setOf(
    "com.android.tv.settings", // already the dock's own Settings button
    "com.ecloud.eshare.server", // EShare
)

/** Apps whose dock icon stays in full colour instead of the white glyph. Empty now that the store has a custom glyph. */
private val ColorDockPackages = emptySet<String>()

/** Hand-drawn white dock icons for apps whose own icon doesn't convert cleanly to a white glyph. */
private val CustomDockGlyphs: Map<String, @Composable () -> Unit> = mapOf(
    "cn.zeasn.toptech.msd368.vstoresubclient" to { StoreGlyph() }, // Device Store
    "com.android.chrome" to { BrowserGlyph() }, // Chrome
)

/** Shopping bag: solid body with a handle, matching the solid white gear. */
@Composable
private fun StoreGlyph() {
    Canvas(Modifier.size(DockIcon)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        // Handle
        drawArc(
            TextPrimary, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.32f, h * 0.08f), size = Size(w * 0.36f, h * 0.36f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
        // Bag body, slightly wider at the bottom
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.2f, h * 0.3f)
            lineTo(w * 0.8f, h * 0.3f)
            lineTo(w * 0.86f, h * 0.9f)
            lineTo(w * 0.14f, h * 0.9f)
            close()
        }
        drawPath(body, TextPrimary)
        // Two small punch holes where the handle meets the bag
        drawCircle(DockHole, radius = w * 0.045f, center = Offset(w * 0.36f, h * 0.42f))
        drawCircle(DockHole, radius = w * 0.045f, center = Offset(w * 0.64f, h * 0.42f))
    }
}

/** Web browser: a globe outline with a meridian and two latitude lines. */
@Composable
private fun BrowserGlyph() {
    Canvas(Modifier.size(DockIcon)) {
        val w = size.width
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.08f)
        val r = w * 0.42f
        val c = center
        drawCircle(TextPrimary, radius = r, center = c, style = stroke)
        // Meridian (an ellipse) and the vertical axis
        drawOval(TextPrimary, topLeft = Offset(c.x - r * 0.45f, c.y - r), size = Size(r * 0.9f, r * 2f), style = stroke)
        // Equator and two latitude lines
        drawLine(TextPrimary, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = w * 0.07f)
        drawLine(TextPrimary, Offset(c.x - r * 0.85f, c.y - r * 0.5f), Offset(c.x + r * 0.85f, c.y - r * 0.5f), strokeWidth = w * 0.06f)
        drawLine(TextPrimary, Offset(c.x - r * 0.85f, c.y + r * 0.5f), Offset(c.x + r * 0.85f, c.y + r * 0.5f), strokeWidth = w * 0.06f)
    }
}

// Colour of the dock behind a glyph, for "cut-out" details (the panel is translucent over the dark background).
private val DockHole = Color(0xFF1C2742)

@Composable
private fun DockCircle(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(DockFill), contentAlignment = Alignment.Center, content = content)
}

// Favorites carousel sizing. Start padding equals the card spacing, so a card scrolled past the start
// ends exactly at the row's edge (no half-visible sliver).
private val RowSpacing = 14.dp
private val RowStartPadding = 14.dp
private val CardWidth = 112.dp
private val CardHeight = 160.dp
private val CardFocusedWidth = 140.dp
private val CardFocusedHeight = 190.dp
private val CardIconPlate = 76.dp
private val CardIcon = 52.dp

/** How long OK must be held to pin/unpin. This TV's remote reports an ordinary OK tap as ~1 s, so 2 s is deliberate. */
private const val PinHoldMillis = 2_000L

/** Tracks whether this item saw the key's DOWN, so an OK released after focus moved here (e.g. the press that
 *  opened All apps) doesn't trigger it. */
private class KeyPress { var okDown = false; var menuDown = false }

/**
 * D-pad handling for launcher tiles: OK opens ([onClick]); Menu, or holding OK for [PinHoldMillis], runs [onMenu]
 * (pin/unpin). Menu alone isn't enough: many remotes have no Menu key, and some TVs capture it.
 */
private fun tvKey(event: KeyEvent, press: KeyPress, onClick: () -> Unit, onMenu: () -> Unit): Boolean {
    val native = event.nativeKeyEvent
    return when (event.key) {
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            if (event.type == KeyEventType.KeyDown) {
                if (native.repeatCount == 0) press.okDown = true
            } else if (event.type == KeyEventType.KeyUp && press.okDown) {
                press.okDown = false
                if (native.eventTime - native.downTime >= PinHoldMillis) onMenu() else onClick()
            }
            true
        }
        Key.Menu -> {
            if (event.type == KeyEventType.KeyDown) press.menuDown = true
            else if (event.type == KeyEventType.KeyUp && press.menuDown) { press.menuDown = false; onMenu() }
            true
        }
        else -> false
    }
}

/** Favorites card that grows with a spring when focused, with a soft lift shadow and the accent ring. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteCard(
    app: AppEntry,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val press = remember { KeyPress() }
    val grow = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(if (isFocused) CardFocusedWidth else CardWidth, grow, label = "cardWidth")
    val height by animateDpAsState(if (isFocused) CardFocusedHeight else CardHeight, grow, label = "cardHeight")
    val lift by animateFloatAsState(if (isFocused) 1f else 0f, tween(220), label = "cardLift")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .width(width).height(height)
            .graphicsLayer {
                shadowElevation = 16.dp.toPx() * lift
                this.shape = shape
                clip = false
                alpha = 0.82f + 0.18f * lift // unfocused cards sit slightly back
            }
            .clip(shape)
            .then(if (isFocused) Modifier.border(3.dp, Accent, shape) else Modifier)
            .onFocusChanged { isFocused = it.isFocused; if (!it.isFocused) press.okDown = false; if (it.isFocused) onFocus() }
            .onKeyEvent { tvKey(it, press, onClick, onMenu) }
            .semantics { role = Role.Button; onClick { onClick(); true } }
            .focusable()
    ) { AppCard(app) }
}

@Composable
private fun AppCard(app: AppEntry) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1B2C52), Color(0xFF0E1A36)))
        )
    ) {
        // Icon only: same size on a uniform rounded plate, centred. The app's name shows in the hero text
        // when the card is focused.
        Box(
            Modifier.align(Alignment.Center)
                .size(CardIconPlate).clip(RoundedCornerShape(20.dp)).background(DockFill),
            contentAlignment = Alignment.Center,
        ) {
            Image(app.icon, app.label, Modifier.size(CardIcon), contentScale = ContentScale.Fit)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusItem(
    modifier: Modifier,
    shape: Shape,
    scaleTo: Float,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    content: @Composable BoxScope.(Boolean) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val press = remember { KeyPress() }
    val scale by animateFloatAsState(if (isFocused) scaleTo else 1f, tween(120), label = "focusScale")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .then(if (isFocused) Modifier.border(2.5.dp, Accent, shape) else Modifier)
            .onFocusChanged { isFocused = it.isFocused; if (!it.isFocused) press.okDown = false; if (it.isFocused) onFocus() }
            .onKeyEvent { tvKey(it, press, onClick, onMenu) }
            .semantics { role = Role.Button; onClick { onClick(); true } }
            .focusable()
    ) { content(isFocused) }
}

@Composable
private fun AllApps(
    apps: List<AppEntry>, pinned: List<String>,
    onOpen: (AppEntry) -> Unit, onTogglePin: (AppEntry) -> Unit, onClose: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color(0xFF060C20))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp)) {
            BasicText("All apps", style = TextStyle(color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold))
            BasicText(
                "Press OK to open · Menu or hold OK to pin/unpin · Back to close",
                style = TextStyle(color = TextDim, fontSize = 12.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                modifier = Modifier.fillMaxHeight(),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    val mod = if (app == apps.first()) Modifier.focusRequester(first) else Modifier
                    FocusItem(
                        modifier = mod.height(96.dp), shape = RoundedCornerShape(14.dp), scaleTo = 1.06f,
                        onFocus = {}, onClick = { onOpen(app) }, onMenu = { onTogglePin(app) },
                    ) { _ ->
                        Box(Modifier.fillMaxSize().background(PanelFill)) {
                            Image(app.icon, app.label, Modifier.align(Alignment.Center).size(44.dp).padding(bottom = 12.dp))
                            BasicText(
                                (if (app.packageName in pinned) "★ " else "") + app.label,
                                style = TextStyle(color = TextPrimary, fontSize = 10.sp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Current time, updated on each minute boundary - only while the launcher is visible (STARTED). */
@Composable
private fun rememberMinuteClock(): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val t = System.currentTimeMillis()
                value = t
                delay(60_000 - t % 60_000)
            }
        }
    }
    return time
}

@Composable
private fun Clock(now: Long) {
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    BasicText(fmt.format(Date(now)), style = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium))
}

private fun greeting(now: Long): String {
    val h = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Good night"
        h < 12 -> "Good morning"
        h < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
private fun GridGlyph() {
    Box(Modifier.fillMaxSize().background(DockFill), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(TextPrimary)) }
                }
            }
        }
    }
}

/** Dock tile for an input source: a white HDMI-port icon (the hero text names the source when focused). */
@Composable
private fun SourceTile() {
    Box(Modifier.fillMaxSize().background(DockFill), contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(24.dp).height(12.dp)) {
            val w = size.width
            val h = size.height
            val port = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.55f)
                lineTo(w * 0.85f, h)
                lineTo(w * 0.15f, h)
                lineTo(0f, h * 0.55f)
                close()
            }
            drawPath(port, TextPrimary, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            drawRect(TextPrimary, topLeft = Offset(w * 0.22f, h * 0.3f), size = Size(w * 0.56f, h * 0.22f))
        }
    }
}

@Composable
private fun GearGlyph() {
    Box(Modifier.fillMaxSize().background(DockFill), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val c = center
            val r = size.minDimension / 2f
            repeat(8) { i ->
                rotate(i * 45f, pivot = c) {
                    drawRoundRect(
                        TextPrimary,
                        topLeft = Offset(c.x - r * 0.14f, c.y - r),
                        size = Size(r * 0.28f, r * 0.42f),
                        cornerRadius = CornerRadius(r * 0.06f),
                    )
                }
            }
            drawCircle(TextPrimary, radius = r * 0.72f)
            drawCircle(Color(0xFF16213F), radius = r * 0.3f)
        }
    }
}
