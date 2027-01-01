package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.mobile.touchSizeAt
import com.nuvio.tv.ui.components.NuvioButtonLook
import com.nuvio.tv.ui.components.SkinPanelKind
import com.nuvio.tv.ui.components.skinNavContent
import com.nuvio.tv.ui.components.skinNavFill
import com.nuvio.tv.ui.components.skinPanel
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.sidebarGlassColor
import com.nuvio.tv.ui.theme.DarkGlass
import com.nuvio.tv.ui.theme.SkinPreview
import com.nuvio.tv.mobile.BarStyle
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.tv.ui.theme.ThemeColorPalette
import com.nuvio.tv.ui.theme.ThemeColors

/** What [ThemeHome] and [ThemeCloseUp] show apart from their theme. */
internal data class HomeLook(
    /** A phone held upright, with the bar at the bottom. */
    val phone: Boolean = false,
    /** The floating menu, or the one down the side. */
    val modernMenu: Boolean = true,
    val menuShown: Boolean = true,
    val menuLines: Boolean = false,
    val menuLogo: Boolean = false,
    /** The glass Classic's floating menu is drawn as. */
    val menuGlass: SidebarGlass = SidebarGlass.NONE,
    /** The pieces drawn in a theme of their own. */
    val ownSkins: Map<SkinPiece, ThemeChoice> = emptyMap(),
    /** The bar at the bottom of a phone. */
    val bar: BarStyle = BarStyle.STANDARD
)

/** A small screen, drawn at a TV's own sizes ([phone]: a phone's) and made smaller together, less so with [closer]. [tall]: how high a window on a phone is. */
@Composable
internal fun MiniScreen(modifier: Modifier = Modifier, phone: Boolean = false, closer: Float = 1f, tall: Float? = null, content: @Composable BoxScope.() -> Unit) {
    val frame = RoundedCornerShape(NuvioTheme.radii.xl)
    val width = (if (phone) PHONE_WIDTH else TV_WIDTH) / closer
    val height = tall ?: ((if (phone) PHONE_HEIGHT else TV_HEIGHT) / closer)
    BoxWithConstraints(modifier.clearAndSetSemantics { }.aspectRatio(width / height).clip(frame).background(NuvioTheme.colors.Page).border(NuvioTheme.spacing.hairline, NuvioTheme.colors.Border, frame)) {
        val small = Density(LocalDensity.current.density * (maxWidth.value / width), fontScale = 1f)
        CompositionLocalProvider(LocalDensity provides small, touchSizeAt(small)) { Box(Modifier.fillMaxSize(), content = content) }
    }
}

/** The sidebar in the theme around it, over a small Home called [name]: drawn only, with the shared parts. */
@Composable
internal fun ThemeHome(name: String, modifier: Modifier, look: HomeLook, change: LastChange = rememberLastChange()) = MiniScreen(modifier, closer = SIDEBAR_CLOSER) {
    Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize().fadeDown(), sunAt = 0.4f)
    Part(change, "hide", look.menuShown, Modifier.fillMaxHeight()) { InOwnTheme(look.ownSkins, SkinPiece.SIDEBAR) { SideMenu(look, Modifier, change) } }
    Column(Modifier.align(Alignment.CenterStart).padding(start = if (look.menuShown) CONTENT_START else NuvioTheme.spacing.xxl), Arrangement.spacedBy(NuvioTheme.spacing.xl)) {
        Hero(name, Modifier.width(400.dp))
        PreviewRow { repeat(5) { FilmCard(it, 160.dp, 90.dp, lit = it == 0) } }
    }
}

@Composable
internal fun InOwnTheme(ownSkins: Map<SkinPiece, ThemeChoice>, piece: SkinPiece, content: @Composable () -> Unit) {
    val own = ownSkins[piece]
    if (own == null) content() else SkinPreview(own, content)
}

/** The bar at the bottom of a phone, in its style. */
@Composable
internal fun BottomBar(bar: BarStyle, modifier: Modifier) {
    val floats = bar.floats
    val named = bar != BarStyle.CLASSIC && bar != BarStyle.COMPACT
    val shape = if (floats) CircleShape else RectangleShape
    Row(
        modifier.then(if (floats) Modifier.padding(NuvioTheme.spacing.md) else Modifier)
            .then(if (bar == BarStyle.COMPACT) Modifier else Modifier.fillMaxWidth())
            .skinPanel(shape, kind = SkinPanelKind.RESTING).padding(horizontal = NuvioTheme.spacing.sm, vertical = NuvioTheme.spacing.xs)
            .padding(bottom = if (floats) 0.dp else NuvioTheme.spacing.md), // The names stay clear of the screen's round corners
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        MENU_ICONS.zip(MENU_NAMES).forEachIndexed { i, (icon, name) ->
            Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MenuIcon(icon, here = i == 0)
                if (named) Text(stringResource(name), style = MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MenuIcon(icon: ImageVector, here: Boolean) = Box(
    Modifier.size(44.dp).background(if (here) skinNavFill(false, NuvioTheme.colors.FocusBackground, selected = true) else Color.Transparent, CircleShape),
    contentAlignment = Alignment.Center
) {
    Icon(
        icon, null, Modifier.size(NuvioTheme.spacing.xl),
        tint = if (here) skinNavContent(false, NuvioTheme.colors.TextPrimary, selected = true) else NuvioTheme.skin.navIcon ?: NuvioTheme.colors.TextSecondary
    )
}

@Composable
private fun SideMenu(look: HomeLook, modifier: Modifier, change: LastChange) {
    val floats = look.modernMenu
    val shape = if (floats) CircleShape else RectangleShape
    val body = when {
        !floats -> Modifier.fillMaxHeight().background(NuvioTheme.colors.BackgroundElevated)
        NuvioTheme.skin.panel == null && look.menuGlass != SidebarGlass.NONE ->
            Modifier.clip(CircleShape).background(sidebarGlassColor(look.menuGlass == SidebarGlass.LIGHT, DarkGlass.Tint.copy(alpha = DarkGlass.OVER_BLUR)))
        else -> Modifier.skinPanel(CircleShape, kind = SkinPanelKind.RESTING)
    }
    Column(
        modifier.padding(start = if (floats) NuvioTheme.spacing.lg else 0.dp).pointsTo(change, "style", "theme", shape = shape).then(body).padding(NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Part(change, "logo", look.menuLogo) { com.nuvio.tv.ui.components.LauncherLogo(Modifier.width(44.dp)) }
        MENU_ICONS.forEachIndexed { i, icon ->
            if (i == 2) Part(change, "lines", look.menuLines) { Box(Modifier.width(NuvioTheme.spacing.xxl).height(NuvioTheme.spacing.xxs).background(NuvioTheme.colors.TextTertiary)) }
            MenuIcon(icon, here = i == 0)
        }
    }
}

@Composable
internal fun Hero(name: String, modifier: Modifier, details: Boolean = true, buttons: Boolean = true) = Column(modifier, verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)) {
    Text(name, style = MaterialTheme.typography.displaySmall, color = NuvioTheme.colors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(
        listOf(R.string.genre_adventure, R.string.genre_fantasy, R.string.genre_family).map { stringResource(it) }.joinToString("  ·  "),
        style = MaterialTheme.typography.bodyLarge, color = NuvioTheme.colors.TextSecondary
    )
    if (buttons) Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        NuvioButtonLook(stringResource(R.string.hero_play), false, icon = Icons.Filled.PlayArrow, primary = true)
        if (details) NuvioButtonLook(stringResource(R.string.tmdb_details_title), false)
    }
}

/** A made-up film's picture: hills under a low sun, from [sky] down through [glow] to [sun]. [blurred]: too soft to make out. */
@Composable
internal fun Scenery(sky: ThemeColorPalette, glow: ThemeColorPalette, sun: ThemeColorPalette, modifier: Modifier, flipped: Boolean = false, sunAt: Float = 0.62f, blurred: Boolean = false) {
    val night = NuvioTheme.colors.BackgroundElevated
    Box(modifier.drawWithCache {
        val (w, h) = size
        val dusk = Brush.verticalGradient(0f to lerp(sky.secondaryVariant, night, 0.35f), 0.45f to glow.secondary, 0.8f to sun.focusRing)
        val halo = Brush.radialGradient(listOf(sun.focusRing.copy(alpha = 0.9f), Color.Transparent), Offset(w * sunAt, h * 0.5f), h * 0.45f)
        val hills = HILLS.map { (from, curve, to) ->
            Path().apply {
                moveTo(0f, h * from)
                cubicTo(w * 0.25f, h * (from - curve), w * 0.4f, h * (from + curve), w * 0.6f, h * (from + to) / 2f)
                cubicTo(w * 0.75f, h * (to - curve), w * 0.9f, h * (to - curve / 2f), w, h * to)
                lineTo(w, h); lineTo(0f, h); close()
            }
        }
        onDrawBehind {
            scale(if (flipped) -1f else 1f, 1f) {
                drawRect(dusk)
                drawRect(halo)
                if (blurred) return@scale
                drawCircle(lerp(sun.focusRing, Color.White, 0.6f), h * 0.12f, Offset(w * sunAt, h * 0.5f)) // theme-check: ok: the sun in a drawn picture
                hills.forEachIndexed { i, hill -> drawPath(hill, lerp(glow.secondaryVariant, lerp(sky.secondaryVariant, Color.Black, 0.75f), (i + 1f) / hills.size)) } // theme-check: ok: a drawn picture's shade
            }
        }
    })
}

/** The picture runs out into the page, whatever the page is painted with. */
internal fun Modifier.fadeIntoPage() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
    val fromStart = if (layoutDirection == LayoutDirection.Ltr) 0f to size.width * 0.7f else size.width to size.width * 0.3f
    val side = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), fromStart.first, fromStart.second) // theme-check: ok: a mask, never seen
    val down = Brush.verticalGradient(0.35f to Color.Black, 1f to Color.Transparent) // theme-check: ok: a mask, never seen
    onDrawWithContent {
        drawContent()
        drawRect(side, blendMode = BlendMode.DstIn)
        drawRect(down, size = Size(size.width, size.height), blendMode = BlendMode.DstIn)
    }
}

/** The picture runs out into the page at its foot only. */
internal fun Modifier.fadeDown() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
    val down = Brush.verticalGradient(0.35f to Color.Black, 1f to Color.Transparent) // theme-check: ok: a mask, never seen
    onDrawWithContent {
        drawContent()
        drawRect(down, blendMode = BlendMode.DstIn)
    }
}

internal const val TV_WIDTH = 960f
internal const val TV_HEIGHT = 540f
internal const val PHONE_WIDTH = 360f
private const val PHONE_HEIGHT = 640f
private const val SIDEBAR_CLOSER = 1.5f
private val CONTENT_START = 104.dp

/** Each hill's height at the start, its swell, and its height at the end, down the picture. */
private val HILLS = listOf(Triple(0.62f, 0.16f, 0.58f), Triple(0.76f, 0.12f, 0.70f), Triple(0.84f, 0.08f, 0.90f))

internal val MENU_ICONS = listOf(com.nuvio.tv.ui.components.MenuHomeIcon, Icons.Filled.Search, Icons.Filled.LiveTv, Icons.Filled.VideoLibrary, Icons.Filled.Settings)
internal val MENU_NAMES = listOf(R.string.nav_home, R.string.nav_search, R.string.home_rows_type_live, R.string.nav_library, R.string.nav_settings)

internal val SHOWS = listOf(
    R.string.genre_adventure to listOf(ThemeColors.Ocean, ThemeColors.Rose, ThemeColors.Amber),
    R.string.genre_mystery to listOf(ThemeColors.Ocean, ThemeColors.Emerald, ThemeColors.Ocean),
    R.string.genre_drama to listOf(ThemeColors.Crimson, ThemeColors.Crimson, ThemeColors.Amber),
    R.string.genre_fantasy to listOf(ThemeColors.Violet, ThemeColors.Violet, ThemeColors.Rose)
)
