package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.ui.components.NuvioButtonLook
import com.nuvio.tv.ui.components.NuvioSwitch
import com.nuvio.tv.ui.components.SkinPanelKind
import com.nuvio.tv.ui.components.nuvioRowLook
import com.nuvio.tv.ui.components.nuvioTileLook
import com.nuvio.tv.ui.components.skinNavContent
import com.nuvio.tv.ui.components.skinNavFill
import com.nuvio.tv.ui.components.skinPanel
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors

/** The parts a theme changes, close up: the menu, its buttons, rows and switches, and a highlighted card. */
@Composable
internal fun ThemeCloseUp(modifier: Modifier = Modifier, look: HomeLook = HomeLook()) = MiniScreen(modifier, look.phone, closer = if (look.phone) PHONE_CLOSER else TV_CLOSER) {
    val phone = look.phone
    Scenery(
        ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber,
        (if (phone) Modifier.fillMaxWidth().height(PHONE_FILM) else Modifier.fillMaxSize()).fadeDown(), sunAt = SUN_AT
    )
    if (phone) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = NuvioTheme.spacing.lg).padding(top = PHONE_MENU_TOP), verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xl)
        ) {
            Choices(Modifier.fillMaxWidth(), DpOffset(NuvioTheme.spacing.lg, PHONE_MENU_TOP), DpSize(PHONE_WIDTH.dp / PHONE_CLOSER, PHONE_FILM))
            Strip(2)
        }
        InOwnTheme(look.ownSkins, SkinPiece.MENU_BAR) { BottomBar(look.bar, Modifier.align(Alignment.BottomCenter)) }
        return@MiniScreen
    }
    Row(Modifier.fillMaxSize().padding(NuvioTheme.spacing.lg), horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)) {
        val film = DpSize(TV_WIDTH.dp / TV_CLOSER, TV_HEIGHT.dp / TV_CLOSER)
        OpenSidebar(Modifier.width(SIDEBAR_WIDTH).fillMaxHeight(), DpOffset(NuvioTheme.spacing.lg, NuvioTheme.spacing.lg), film)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xl)) {
            Choices(Modifier.fillMaxWidth(), DpOffset(SIDEBAR_WIDTH + NuvioTheme.spacing.lg * 2, NuvioTheme.spacing.lg), film)
            Strip(3)
        }
    }
}

/** The theme picked, on a phone: a wide window that is read at its own size. */
@Composable
internal fun ThemeWindow(modifier: Modifier) = MiniScreen(modifier, phone = true, tall = WINDOW_TALL) {
    val film = DpSize(PHONE_WIDTH.dp, WINDOW_TALL.dp)
    Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize(), sunAt = SUN_AT)
    Choices(Modifier.padding(NuvioTheme.spacing.lg).fillMaxWidth(), DpOffset(NuvioTheme.spacing.lg, NuvioTheme.spacing.lg), film)
}

/** A theme small enough to stand beside the others: one panel over a picture, with a highlighted row and one at rest. */
@Composable
internal fun ThemeThumb(modifier: Modifier) = MiniScreen(modifier, phone = true, closer = THUMB_CLOSER, tall = THUMB_TALL) {
    Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize(), sunAt = SUN_AT)
    Column(
        Modifier.padding(NuvioTheme.spacing.md).fillMaxWidth()
            .overFilm(RoundedCornerShape(NuvioTheme.skin.parts.dialogCorner), DpOffset(NuvioTheme.spacing.md, NuvioTheme.spacing.md), DpSize(PHONE_WIDTH.dp / THUMB_CLOSER, THUMB_TALL.dp)).padding(NuvioTheme.spacing.md),
        Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        repeat(2) { i ->
            Row(Modifier.fillMaxWidth().nuvioRowLook(i == 0, rest = NuvioTheme.colors.BackgroundCard).padding(NuvioTheme.spacing.sm), Arrangement.End) { NuvioSwitch(i == 0) }
        }
    }
}

@Composable
private fun OpenSidebar(modifier: Modifier, at: DpOffset, film: DpSize) = Column(
    modifier.overFilm(RoundedCornerShape(NuvioTheme.radii.xl), at, film).padding(NuvioTheme.spacing.sm),
    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs, Alignment.CenterVertically)
) {
    MENU_ICONS.forEachIndexed { i, icon ->
        val here = i == 0
        val shape = RoundedCornerShape(NuvioTheme.radii.full)
        val tint = if (here) skinNavContent(true, NuvioTheme.colors.TextPrimary) else NuvioTheme.skin.navIcon ?: NuvioTheme.colors.TextSecondary
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(if (here) skinNavFill(true, NuvioTheme.colors.FocusBackground) else Color.Transparent, shape).padding(horizontal = NuvioTheme.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md), verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, Modifier.size(NuvioTheme.spacing.xl), tint = tint)
            Text(
                stringResource(MENU_NAMES[i]), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (here) skinNavContent(true, NuvioTheme.colors.TextPrimary) else NuvioTheme.colors.TextSecondary
            )
        }
    }
}

/** An open menu: a pressed and a resting button, and a highlighted row above one at rest. */
@Composable
private fun Choices(modifier: Modifier, at: DpOffset, film: DpSize) = Column(
    modifier.overFilm(RoundedCornerShape(NuvioTheme.skin.parts.dialogCorner), at, film).padding(NuvioTheme.spacing.lg),
    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
) {
    Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        NuvioButtonLook(stringResource(R.string.hero_play), true, icon = Icons.Filled.PlayArrow, primary = true)
        NuvioButtonLook(stringResource(R.string.nav_library), false)
    }
    listOf(R.string.playback_section_subtitles, R.string.playback_section_up_next).forEachIndexed { i, title ->
        Row(
            Modifier.fillMaxWidth().nuvioRowLook(i == 0, rest = NuvioTheme.colors.BackgroundCard).padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            NuvioSwitch(i == 0)
        }
    }
}

/** A few cards, the first highlighted. */
@Composable
private fun Strip(count: Int) = Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
    repeat(count) { i ->
        val colors = SHOWS[i].second
        Box(Modifier.weight(1f).height(96.dp).nuvioTileLook(i == 0, RoundedCornerShape(NuvioTheme.radii.lg), NuvioTheme.colors.BackgroundCard)) { // theme-check: ok: a drawing
            Scenery(colors[0], colors[1], colors[2], Modifier.fillMaxSize(), flipped = i % 2 == 1)
        }
    }
}

/** A panel that lies [at] a place over the drawn [film]: a theme that blurs what is behind its panels shows the film's colours, run together. */
@Composable
private fun Modifier.overFilm(shape: Shape, at: DpOffset, film: DpSize): Modifier {
    val panel = NuvioTheme.skin.panel
    if (panel?.frost != true) return skinPanel(shape, kind = SkinPanelKind.RESTING)
    val night = NuvioTheme.colors.BackgroundElevated
    return clip(shape).drawWithCache {
        val left = if (layoutDirection == LayoutDirection.Ltr) at.x.toPx() else film.width.toPx() - at.x.toPx() - size.width
        val area = Size(film.width.toPx(), film.height.toPx())
        val sky = Brush.verticalGradient(
            0f to ThemeColors.Violet.secondaryVariant, 0.3f to ThemeColors.Rose.secondary, 0.6f to lerp(ThemeColors.Amber.focusRing, ThemeColors.Rose.secondary, 0.5f), 1f to night,
            endY = area.height
        )
        val sun = Brush.radialGradient(listOf(ThemeColors.Amber.focusRing, Color.Transparent), Offset(area.width * SUN_AT, area.height * 0.5f), area.height * 0.45f)
        onDrawBehind {
            translate(-left, -at.y.toPx()) {
                drawRect(sky, size = area)
                drawRect(sun, size = area)
            }
            drawRect(panel.fillOverFrost)
        }
    }.border(NuvioTheme.spacing.hairline, panel.rim, shape)
}

private const val TV_CLOSER = 1.5f
private const val PHONE_CLOSER = 1.1f
private const val WINDOW_TALL = 240f
private const val THUMB_CLOSER = 2.1f
private const val THUMB_TALL = 132f
private const val SUN_AT = 0.32f
private val SIDEBAR_WIDTH = 148.dp
private val PHONE_FILM = 420.dp
private val PHONE_MENU_TOP = 150.dp
