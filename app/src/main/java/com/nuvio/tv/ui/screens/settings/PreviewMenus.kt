package com.nuvio.tv.ui.screens.settings

import kotlinx.coroutines.delay
import com.nuvio.tv.mobile.MobileBarRow
import com.nuvio.tv.mobile.MobileBarButton
import com.nuvio.tv.mobile.LocalBarLook
import com.nuvio.tv.mobile.BarStyle
import com.nuvio.tv.mobile.BarLook
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.apps.AppNameMode
import com.nuvio.tv.core.apps.AppTileShape
import com.nuvio.tv.core.apps.AppsBackdropMode
import com.nuvio.tv.core.apps.AppsRowBackdropStore
import com.nuvio.tv.core.apps.AppsRowOrientation
import com.nuvio.tv.core.apps.rememberAppNameMode
import com.nuvio.tv.core.apps.rememberAppTileShape
import com.nuvio.tv.core.apps.rememberAppsRowSize
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.launcher.rememberMenuLogoShown
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.mobile.MobileAppBar
import com.nuvio.tv.mobile.rememberIsPhoneDevice
import com.nuvio.tv.mobile.rememberMenuBlurs
import com.nuvio.tv.ui.components.SkinPanelKind
import com.nuvio.tv.ui.components.nuvioRowLook
import com.nuvio.tv.ui.components.nuvioTileLook
import com.nuvio.tv.ui.components.skinPanel
import com.nuvio.tv.ui.screens.home.HomeQuickTile
import com.nuvio.tv.ui.screens.home.HomeTopBarItem
import com.nuvio.tv.ui.screens.home.HomeWeather
import com.nuvio.tv.ui.screens.home.LauncherClockFormat
import com.nuvio.tv.ui.screens.home.LauncherClockVisibility
import com.nuvio.tv.ui.screens.home.rememberHiddenClockSpots
import com.nuvio.tv.ui.screens.home.rememberHomeQuickTiles
import com.nuvio.tv.ui.screens.home.rememberHomeTopBarOrder
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors

/** Themes & Look > Sidebar: the sidebar over Home, as its settings make it. */
@Composable
internal fun SidebarPreview(name: String, layout: LayoutSettingsUiState, theme: ThemeSettingsUiState, live: LiveTvSettings, modifier: Modifier) {
    val touch = rememberIsPhoneDevice()
    val modern = layout.modernSidebarEnabled || touch
    val logo by rememberMenuLogoShown()
    val glass = layout.shownSidebarGlass
    val change = rememberLastChange(
        "style" to modern, "theme" to (theme.ownSkins[SkinPiece.SIDEBAR] to glass), "hide" to layout.sidebarCollapsedByDefault, "logo" to logo, "lines" to live.sideMenuLine
    )
    val look = HomeLook(
        modernMenu = modern, menuShown = touch || !layout.sidebarCollapsedByDefault, menuLines = live.sideMenuLine, menuLogo = logo && !touch,
        menuGlass = glass.takeIf { modern && rememberMenuBlurs() } ?: SidebarGlass.NONE, ownSkins = theme.ownSkins
    )
    ThemeHome(name, modifier, look, change)
}

/** Themes & Look > Menu Bar: the phone's own bar over a page. Adaptive acts out what it does: the page scrolls, the names fade and the bar shrinks, and back. */
@Composable
internal fun MenuBarPreview(theme: ThemeSettingsUiState, modifier: Modifier) {
    val context = LocalContext.current
    val style = MobileAppBar.style(context)
    val own = MobileAppBar.on(context)
    val change = rememberLastChange("style" to style, "theme" to theme.ownSkins[SkinPiece.MENU_BAR], "pages" to own)
    val nuTube = change.key == "pages"
    val look = remember(style) { BarLook(style) }
    val page = rememberScrollState()
    LaunchedEffect(style) {
        page.scrollTo(0)
        while (style == BarStyle.ADAPTIVE) {
            delay(BAR_REST_MS)
            look.shrink()
            page.animateScrollTo(page.maxValue, tween(BAR_SCROLL_MS))
            delay(BAR_REST_MS)
            look.grow()
            page.animateScrollTo(0, tween(BAR_SCROLL_MS))
        }
    }
    PreviewWindow(modifier, phone = true) {
        Column(Modifier.fillMaxSize().verticalScroll(page, enabled = false).padding(start = NuvioTheme.spacing.lg, top = NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
            PreviewText(stringResource(if (nuTube) R.string.button_mapper_page_nutube else R.string.continue_watching), MaterialTheme.typography.titleMedium)
            repeat(4) { line -> PreviewRow { repeat(4) { FilmCard(it + line, if (nuTube) 200.dp else 150.dp, if (nuTube) 112.dp else 86.dp) } } }
        }
        InOwnTheme(theme.ownSkins, SkinPiece.MENU_BAR) {
            val pages = (if (nuTube && own) listOf(0, 1, 3) else listOf(0, 1, 2, 3)).map { MENU_ICONS[it] to MENU_NAMES[it] } +
                (Icons.Filled.Menu to if (nuTube && own) R.string.phone_app_menu else R.string.mobile_more)
            val shape = if (style.floats) CircleShape else RectangleShape
            CompositionLocalProvider(LocalBarLook provides look) {
                MobileBarRow(Modifier.align(Alignment.BottomCenter).consumeWindowInsets(WindowInsets.navigationBars), Modifier.pointsTo(change, "style", "theme", "pages", shape = shape)) {
                    pages.forEachIndexed { i, (icon, name) -> MobileBarButton(rememberVectorPainter(icon), stringResource(name), i == 0, Modifier) }
                }
            }
        }
    }
}

/** Themes & Look > Quick Settings: the open panel, Home's info bar or the screensaver, whichever the last change is about. */
@Composable
internal fun QuickSettingsPreview(theme: ThemeSettingsUiState, modifier: Modifier) {
    val context = LocalContext.current
    val clock by LauncherClockFormat.mode.collectAsState()
    val tiles = rememberHomeQuickTiles()
    val order = rememberHomeTopBarOrder()
    val spots = rememberHiddenClockSpots()
    val ambient = setOf(LauncherClockVisibility.Spot.AMBIENT_CLOCK, LauncherClockVisibility.Spot.AMBIENT_WEATHER)
    val change = rememberLastChange(
        "theme" to theme.ownSkins[SkinPiece.QUICK_SETTINGS], "bar" to (order to spots - ambient), "tiles" to tiles, "ambient" to spots.intersect(ambient),
        "clock" to (clock ?: LauncherClockFormat.get(context)), "units" to HomeWeather.units(context), "city" to HomeWeather.city(context)
    )
    val type = MaterialTheme.typography
    PreviewWindow(modifier, phone = false, closer = QUICK_CLOSER) {
        Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize().then(if (change.key == "ambient") Modifier else Modifier.fadeDown()), sunAt = 0.3f)
        when (change.key) {
            "ambient" -> Row(Modifier.align(Alignment.BottomEnd).padding(NuvioTheme.spacing.xl).pointsTo(change, "ambient"), Arrangement.spacedBy(NuvioTheme.spacing.lg), Alignment.CenterVertically) {
                if (LauncherClockVisibility.Spot.AMBIENT_WEATHER !in spots) Weather()
                if (LauncherClockVisibility.Spot.AMBIENT_CLOCK !in spots) PreviewText(previewTime(), type.displaySmall)
            }
            "bar" -> Row(Modifier.align(Alignment.TopEnd).padding(NuvioTheme.spacing.lg).pointsTo(change, "bar"), Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.CenterVertically) {
                order.filter { (it.hiddenBy == null || it.hiddenBy !in spots) && it != HomeTopBarItem.VPN && it != HomeTopBarItem.NOW_PLAYING }.forEach { item ->
                    when (item) {
                        HomeTopBarItem.CLOCK -> PreviewText(previewTime(), type.titleLarge)
                        HomeTopBarItem.WEATHER -> Weather()
                        else -> Box(Modifier.size(40.dp).nuvioRowLook(false, CircleShape, NuvioTheme.colors.BackgroundCard), Alignment.Center) { Icon(item.picture, null, Modifier.size(20.dp), tint = NuvioTheme.colors.TextPrimary) }
                    }
                }
            }
            else -> InOwnTheme(theme.ownSkins, SkinPiece.QUICK_SETTINGS) {
                val shape = RoundedCornerShape(NuvioTheme.skin.parts.dialogCorner)
                Column(
                    Modifier.align(Alignment.TopEnd).padding(NuvioTheme.spacing.lg).pointsTo(change, "theme", shape = shape).width(340.dp).skinPanel(shape, kind = SkinPanelKind.OVER_VIDEO).padding(NuvioTheme.spacing.lg),
                    Arrangement.spacedBy(NuvioTheme.spacing.md)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        PreviewText(previewTime(), type.headlineMedium, Modifier.pointsTo(change, "clock"))
                        Box(Modifier.pointsTo(change, "units", "city")) { Weather() }
                        HomeWeather.city(context)?.let { PreviewText(it, type.bodyMedium, Modifier.weight(1f), NuvioTheme.colors.TextSecondary) }
                    }
                    Column(Modifier.pointsTo(change, "tiles"), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
                        tiles.order.filter { it !in tiles.hidden && it != HomeQuickTile.WATCH_PARTY && it != HomeQuickTile.TV_INPUTS }.take(6).chunked(2).forEachIndexed { line, pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
                                pair.forEachIndexed { i, tile ->
                                    Text(
                                        stringResource(tile.labelRes), Modifier.weight(1f).nuvioRowLook(line == 0 && i == 0, rest = NuvioTheme.colors.BackgroundCard).padding(NuvioTheme.spacing.md),
                                        style = type.titleSmall, color = NuvioTheme.colors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val HomeTopBarItem.picture
    get() = when (this) {
        HomeTopBarItem.SETTINGS -> Icons.Filled.Settings
        HomeTopBarItem.PROFILE -> Icons.Filled.Person
        HomeTopBarItem.NOTIFICATIONS -> Icons.Filled.Notifications
        else -> Icons.Filled.Input
    }

/** The temperature, in the unit picked. */
@Composable
private fun Weather() = Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Filled.WbSunny, null, Modifier.size(NuvioTheme.spacing.xl), tint = NuvioTheme.colors.Rating)
    PreviewText(if (HomeWeather.inFahrenheit(LocalContext.current)) "70°F" else "21°C", MaterialTheme.typography.titleLarge)
}

/** Themes & Look > Settings: a settings page, in its theme and style. */
@Composable
internal fun SettingsPreview(theme: ThemeSettingsUiState, phone: Boolean, modifier: Modifier) {
    val style = theme.settingsUiStyle
    val change = rememberLastChange("theme" to theme.ownSkins[SkinPiece.SETTINGS], "style" to style)
    val pages = listOf(R.string.appearance_title, R.string.layout_section_content, R.string.settings_playback, R.string.settings_advanced)
    val rows = listOf(R.string.look_black_background, R.string.appearance_font, R.string.look_posters, R.string.look_title_pages)
    PreviewWindow(modifier, phone) {
        Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "theme", "style"))
        val page = @Composable { mod: Modifier ->
            Column(mod, Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
                PreviewText(stringResource(pages[0]), MaterialTheme.typography.headlineSmall)
                rows.forEachIndexed { i, title -> MiniRow(stringResource(title), i == 1, card = phone || style != SettingsUiStyle.ZEN, switch = i % 2 == 0) }
            }
        }
        val list = @Composable { i: Int, title: Int -> MiniRow(stringResource(title), i == 0) }
        when {
            phone -> page(Modifier.padding(NuvioTheme.spacing.lg))
            style == SettingsUiStyle.HORIZON -> Column(Modifier.padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.lg)) {
                PreviewRow { pages.forEachIndexed { i, title -> Text(stringResource(title), Modifier.nuvioRowLook(i == 0, CircleShape).padding(NuvioTheme.spacing.md), style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary) } }
                page(Modifier.fillMaxWidth())
            }
            else -> Row(Modifier.fillMaxSize().padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.lg)) {
                Column(Modifier.width(190.dp), Arrangement.spacedBy(NuvioTheme.spacing.sm)) { pages.forEachIndexed { i, title -> list(i, title) } }
                page(
                    Modifier.weight(1f).then(
                        if (style == SettingsUiStyle.CLASSIC) Modifier.skinPanel(RoundedCornerShape(NuvioTheme.radii.xl), kind = SkinPanelKind.RESTING).padding(NuvioTheme.spacing.lg) else Modifier
                    )
                )
            }
        }
    }
}

/** A settings row. */
@Composable
internal fun MiniRow(title: String, lit: Boolean, card: Boolean = false, switch: Boolean? = null) = Row(
    Modifier.fillMaxWidth().nuvioRowLook(lit, rest = if (card) NuvioTheme.colors.BackgroundCard else Color.Transparent).padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md),
    verticalAlignment = Alignment.CenterVertically
) {
    PreviewText(title, MaterialTheme.typography.titleMedium, Modifier.weight(1f))
    if (switch != null) com.nuvio.tv.ui.components.NuvioSwitch(switch)
}

/** Themes & Look > Apps: Home's row of apps, or the Apps page when its own tile style was picked last. */
@Composable
internal fun AppsPreview(modifier: Modifier) {
    val context = LocalContext.current
    val home = rememberAppTileShape()
    val menu = rememberAppTileShape(menu = true)
    val names = rememberAppNameMode()
    val size = rememberAppsRowSize()
    remember(context) { AppsRowOrientation.ensureLoaded(context); AppsRowBackdropStore.ensureLoaded(context) }
    val orientation by AppsRowOrientation.value.collectAsState()
    val background by AppsRowBackdropStore.mode.collectAsState()
    val change = rememberLastChange("home" to home, "menu" to menu, "names" to names, "size" to size, "orientation" to orientation, "background" to background)
    val page = change.key == "menu"
    PreviewWindow(modifier, phone = false) {
        if (!page) when (background) {
            AppsBackdropMode.GLOW -> Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(APP_COLORS[0].secondary.copy(alpha = 0.5f), Color.Transparent))))
            AppsBackdropMode.ARTWORK -> Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize().fadeDown())
            AppsBackdropMode.CUSTOM -> Scenery(ThemeColors.Ocean, ThemeColors.Emerald, ThemeColors.Ocean, Modifier.fillMaxSize())
            AppsBackdropMode.NONE -> Unit
        }
        Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "background"))
        Column(Modifier.align(if (page) Alignment.TopStart else Alignment.CenterStart).padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.lg)) {
            PreviewText(stringResource(R.string.apps_title), MaterialTheme.typography.titleLarge)
            repeat(if (page) 2 else 1) { line ->
                PreviewRow(Modifier.pointsTo(change, "home", "menu", "names", "size", "orientation"), gap = NuvioTheme.spacing.lg) {
                    repeat(8) { i ->
                        AppTile(
                            i + line * 3, if (page) menu else home, if (page) AppNameMode.ALWAYS else names, lit = i == 0 && line == 0,
                            width = if (page) 104 else size.widthDp, upright = !page && !orientation.landscape
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(i: Int, shape: AppTileShape, names: AppNameMode, lit: Boolean, width: Int, upright: Boolean) {
    val name = stringResource(APP_NAMES[i % APP_NAMES.size])
    val outline = when (shape) {
        AppTileShape.CIRCLE, AppTileShape.PILL -> CircleShape
        AppTileShape.SQUARE -> RectangleShape
        else -> RoundedCornerShape(NuvioTheme.radii.lg)
    }
    val (wide, tall) = when (shape) {
        AppTileShape.BANNER -> if (upright) width.dp to (width * 1.5f).dp else (width * 1.6f).dp to (width * 0.9f).dp
        AppTileShape.PILL -> 150.dp to 52.dp
        else -> (width * 0.8f).dp to (width * 0.8f).dp
    }
    val inside = shape == AppTileShape.BANNER || shape == AppTileShape.PILL
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
        Box(Modifier.size(wide, tall).nuvioTileLook(lit, outline, APP_COLORS[i % APP_COLORS.size].focusBackground), Alignment.Center) { // theme-check: ok: a drawing
            if (inside) PreviewText(name, MaterialTheme.typography.titleSmall, Modifier.padding(horizontal = NuvioTheme.spacing.sm))
            else Icon(Icons.Filled.PlayArrow, null, Modifier.size(tall * 0.5f), tint = NuvioTheme.colors.TextPrimary)
        }
        if (!inside) PreviewText(name, MaterialTheme.typography.labelLarge, Modifier.alpha(if (names == AppNameMode.ALWAYS || names == AppNameMode.FOCUSED && lit) 1f else 0f))
    }
}

private val APP_NAMES = listOf(R.string.home_rows_type_live, R.string.music_nav_label, R.string.button_mapper_page_nutube, R.string.nav_library, R.string.genre_news)
private val APP_COLORS = listOf(ThemeColors.Ocean, ThemeColors.Rose, ThemeColors.Crimson, ThemeColors.Emerald, ThemeColors.Amber)
private const val QUICK_CLOSER = 1.7f
private const val BAR_REST_MS = 1_200L
private const val BAR_SCROLL_MS = 900
