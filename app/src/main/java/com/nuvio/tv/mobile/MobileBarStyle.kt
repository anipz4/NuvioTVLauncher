package com.nuvio.tv.mobile

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.AutoResizeText
import com.nuvio.tv.ui.components.SkinPanelKind
import com.nuvio.tv.ui.components.skinPanel
import com.nuvio.tv.ui.screens.settings.SettingsRowContentInset
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlin.math.roundToInt

/**
 * Settings › Themes & Look › Menu Bar › "Navigation Bar": how the phone's bar looks. [STANDARD] is ours; the other four are the
 * official Nuvio phone app's (NuvioMobile's NavBarStyle), and look and behave as there.
 */
internal enum class BarStyle(val key: String, @StringRes val label: Int, @StringRes val about: Int) {
    /** Across the whole width, each button with its name. */
    STANDARD("standard", R.string.layout_preset_standard, R.string.phone_bar_standard_about),
    /** Floats over the page; shrinks to its icons while you scroll down. */
    ADAPTIVE("adaptive", R.string.phone_bar_adaptive, R.string.phone_bar_adaptive_about),
    EXPANDED("expanded", R.string.phone_bar_expanded, R.string.phone_bar_expanded_about),
    COMPACT("compact", R.string.phone_bar_compact, R.string.phone_bar_compact_about),
    /** Across the whole width, icons only. */
    CLASSIC("classic", R.string.phone_bar_classic, R.string.phone_bar_classic_about);

    /** The bar is a pill the page runs on under. */
    val floats get() = this != STANDARD && this != CLASSIC

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/** The bar as it looks now: its [style], and what scrolling the page did to it. */
internal class BarLook(val style: BarStyle) {
    /** Only the icons. */
    var small by mutableStateOf(style == BarStyle.COMPACT)
        private set

    /** The open page was moved up to clear its last rows from under the bar ([liftsOverBar]). */
    var lifted by mutableStateOf(false)

    fun grow() { small = style == BarStyle.COMPACT }

    /** As if the page was scrolled down. */
    fun shrink() { small = true }

    /** Adaptive: down the page the bar shrinks, up the page its names are back. */
    val follows = object : NestedScrollConnection {
        private var moved = 0f
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y == 0f) return Offset.Zero
            moved = if (moved * available.y < 0f) available.y else moved + available.y
            if (moved < -SCROLLED_PX) small = true else if (moved > SCROLLED_PX) small = false
            return Offset.Zero
        }
    }

    private companion object {
        const val SCROLLED_PX = 60f
    }
}

private val standardLook = BarLook(BarStyle.STANDARD)
internal val LocalBarLook = compositionLocalOf { standardLook }

/** The height of the bar's buttons. */
internal val BAR_HEIGHT = 56.dp
private val CLASSIC_HEIGHT = 48.dp
private val PILL_HEIGHT = 60.dp
private val PILL_SMALL = 48.dp

/** What holds the bar's buttons at the bottom of a phone: a panel across it, or a pill that floats ([BarStyle.floats]); [panel] is for just that. */
@Composable
internal fun MobileBarRow(modifier: Modifier = Modifier, panel: Modifier = Modifier, buttons: @Composable RowScope.() -> Unit) {
    val look = LocalBarLook.current
    if (!look.style.floats) {
        Row(
            modifier.fillMaxWidth().then(panel).skinPanel(RectangleShape, border = null, kind = SkinPanelKind.IN_PAGE).navigationBarsPadding(),
            content = buttons,
        )
        return
    }
    val names by animateFloatAsState(if (look.small) 0f else 1f, NuvioMotion.mediumTween(), label = "barNames") // theme-check: ok: an animation's debug name, never shown
    // The room the bar takes stays that of its full size, or the pages would change size as it shrinks.
    val tallest = remember(look, LocalDensity.current) { intArrayOf(0) }
    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = NuvioTheme.spacing.sm).layout { pill, space ->
            val shown = pill.measure(space.copy(minHeight = 0))
            tallest[0] = maxOf(tallest[0], shown.height)
            layout(shown.width, tallest[0]) { shown.place(0, tallest[0] - shown.height) }
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .padding(horizontal = lerp(NuvioTheme.spacing.xxxl, NuvioTheme.spacing.lg, names))
                .widthIn(max = PILL_WIDTH)
                .fillMaxWidth()
                .then(panel)
                .skinPanel(RoundedCornerShape(NuvioTheme.radii.full), kind = SkinPanelKind.RESTING)
                .pointerInput(Unit) { detectTapGestures { } } // Between its buttons a tap isn't for the page under it
                .padding(NuvioTheme.spacing.xs),
            content = buttons,
        )
    }
}

private val PILL_WIDTH = 460.dp

/** One of the bar's buttons: its icon with its name under it, in the theme's accent for the page that is open. An app's [mark] goes under the icon, in [markColor] while open. */
@Composable
internal fun RowScope.MobileBarButton(icon: Painter?, label: String, selected: Boolean, press: Modifier, mark: Painter? = null, markColor: Color = Color.Unspecified) {
    val look = LocalBarLook.current
    val tint = if (selected) NuvioTheme.colors.Secondary else NuvioTheme.colors.TextSecondary
    val style = MaterialTheme.typography.labelSmall.copy(letterSpacing = TextUnit.Unspecified)
    if (look.style.floats) {
        val names by animateFloatAsState(if (look.small) 0f else 1f, NuvioMotion.mediumTween(), label = "barName") // theme-check: ok: an animation's debug name, never shown
        val behind by animateColorAsState(NuvioTheme.colors.Secondary.copy(alpha = if (selected) 0.16f else 0f), label = "barButton") // theme-check: ok: an animation's debug name, never shown
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(NuvioTheme.radii.full)).background(behind).then(press)
                .heightIn(min = lerp(PILL_SMALL, PILL_HEIGHT, names) - NuvioTheme.spacing.sm)
                .padding(horizontal = NuvioTheme.spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Without its name shown, a button still says it.
            if (icon != null) Box(Modifier.size(NuvioTheme.spacing.xl)) {
                if (mark != null) Icon(mark, contentDescription = null, tint = if (selected) markColor else tint, modifier = Modifier.matchParentSize())
                Icon(icon, contentDescription = label.takeIf { look.small }, tint = tint, modifier = Modifier.matchParentSize())
            }
            if (names > 0f) Box(
                Modifier.graphicsLayer { alpha = names }.layout { name, space ->
                    val shown = name.measure(space)
                    layout(shown.width, (shown.height * names).roundToInt()) { shown.place(0, 0) }
                }
            ) {
                // nuTube has its own lettering, which needs no shrinking.
                if (com.nuvio.tv.NUTUBE_LABEL in label) Text(com.nuvio.tv.sidebarLabelText(label), inlineContent = com.nuvio.tv.sidebarLabelInline(tint), color = tint, style = style, maxLines = 1)
                else AutoResizeText(label, tint, style = style.copy(textAlign = TextAlign.Center), minFontSize = SMALLEST_NAME)
            }
        }
        return
    }
    val named = look.style != BarStyle.CLASSIC
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = if (named) BAR_HEIGHT else CLASSIC_HEIGHT)
            .then(press)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        if (icon != null) Box(Modifier.size(if (named) NuvioTheme.spacing.xl else 28.dp)) {
            if (mark != null) Icon(mark, contentDescription = null, tint = if (selected) markColor else tint, modifier = Modifier.matchParentSize())
            Icon(icon, contentDescription = label.takeIf { !named }, tint = tint, modifier = Modifier.matchParentSize())
        }
        if (named) Text(com.nuvio.tv.sidebarLabelText(label), inlineContent = com.nuvio.tv.sidebarLabelInline(tint), color = tint, style = style, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis) // Live TV is three words in Russian
    }
}

private val SMALLEST_NAME = 8.sp // theme-check: ok: the least a long name shrinks to, under the smallest text style

/** Settings › Themes & Look › Menu Bar: the styles to pick from, each with what it does. */
@Composable
internal fun BarStyleRows() {
    val context = LocalContext.current
    val style = MobileAppBar.style(context)
    BarStyle.entries.forEach { each ->
        val chosen = each == style
        Row(
            Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton) { MobileAppBar.setStyle(context, each) }.heightIn(min = 56.dp)
                .padding(horizontal = SettingsRowContentInset, vertical = NuvioTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(each.label), style = MaterialTheme.typography.bodyLarge, color = if (chosen) NuvioTheme.colors.Secondary else NuvioTheme.colors.TextPrimary)
                Text(stringResource(each.about), style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)
            }
            if (chosen) Icon(Icons.Default.Check, contentDescription = null, tint = NuvioTheme.colors.Secondary)
        }
    }
}
