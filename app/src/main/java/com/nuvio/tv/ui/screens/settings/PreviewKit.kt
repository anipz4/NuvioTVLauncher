package com.nuvio.tv.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.components.nuvioTileLook
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay

/** The setting that was changed last on a page of Themes & Look, and how strongly the line round it shows. */
internal class LastChange {
    var key by mutableStateOf<String?>(null)
    val line = Animatable(0f)
    internal var seen: Map<String, Any?>? = null
    internal var armed = false
}

/** Watches a page's [settings] by name: the preview shows the part the last change is about and draws a line round it ([pointsTo]). */
@Composable
internal fun rememberLastChange(vararg settings: Pair<String, Any?>): LastChange {
    val change = remember { LastChange() }
    val now = settings.toMap()
    LaunchedEffect(Unit) { // The saved settings arrive just after the page opens: nobody changed those
        delay(SETTLE_MS)
        change.armed = true
    }
    LaunchedEffect(now) {
        val before = change.seen
        change.seen = now
        val moved = now.keys.filter { before != null && now[it] != before[it] }
        if (!change.armed || moved.size != 1) return@LaunchedEffect // Several at once: a reset
        change.key = moved.first()
        change.line.snapTo(1f)
        delay(HOLD_MS)
        change.line.animateTo(0f, tween(FADE_MS))
    }
    return change
}

/** A line round this part of a preview for a moment after one of the settings [keys] changed. */
@Composable
internal fun Modifier.pointsTo(change: LastChange?, vararg keys: String, shape: Shape = RoundedCornerShape(NuvioTheme.radii.md)): Modifier {
    if (change == null) return this
    val brush = NuvioTheme.focusRing.brush() // theme-check: ok: points at a part of a drawing, not a highlight
    val room = NuvioTheme.spacing.xs
    return drawWithContent {
        drawContent()
        if (change.line.value <= 0f || change.key !in keys) return@drawWithContent
        val out = room.toPx()
        val around = shape.createOutline(Size(size.width + out * 2, size.height + out * 2), layoutDirection, this)
        translate(-out, -out) { drawOutline(around, brush, alpha = change.line.value, style = Stroke(out * 0.7f)) }
    }
}

/** Something the setting [key] shows or hides: it is there while [on], and switched off it stays as a fading ghost for a moment, so you see what went. */
@Composable
internal fun Part(change: LastChange, key: String, on: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val going by remember(change, key) { derivedStateOf { change.key == key && change.line.value > 0f } }
    if (on || going) Box(modifier.pointsTo(change, key).graphicsLayer { alpha = if (on) 1f else GHOST * change.line.value }, Alignment.CenterStart) { content() }
}

/** A [MiniScreen] close up: on a phone as wide as the page and low, so its texts are as big as the phone's own. */
@Composable
internal fun PreviewWindow(modifier: Modifier, phone: Boolean, tall: Float = PHONE_WINDOW, closer: Float = TV_CLOSE, content: @Composable BoxScope.() -> Unit) =
    MiniScreen(modifier, phone, if (phone) 1f else closer, tall.takeIf { phone }, content)

/** One line of a preview. */
@Composable
internal fun PreviewText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = NuvioTheme.colors.TextPrimary) =
    Text(text, modifier, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A star and a made-up score. */
@Composable
internal fun PreviewScore(score: String, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(NuvioTheme.spacing.xs), Alignment.CenterVertically) {
    Icon(Icons.Filled.Star, null, Modifier.size(NuvioTheme.spacing.lg), tint = NuvioTheme.colors.Rating)
    PreviewText(score, MaterialTheme.typography.labelLarge)
}

/** Cards side by side that run off the edge of the preview instead of shrinking. */
@Composable
internal fun PreviewRow(modifier: Modifier = Modifier, gap: Dp = NuvioTheme.spacing.md, content: @Composable RowScope.() -> Unit) =
    Row(modifier.wrapContentSize(Alignment.TopStart, unbounded = true), Arrangement.spacedBy(gap), Alignment.CenterVertically, content)

/** The [i]th made-up film's picture, as a card. */
@Composable
internal fun FilmCard(
    i: Int, width: Dp, height: Dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(NuvioTheme.radii.lg), lit: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {}
) = Box(modifier.size(width, height).nuvioTileLook(lit, shape, NuvioTheme.colors.BackgroundCard)) { // theme-check: ok: a drawing
    val colors = SHOWS[i % SHOWS.size].second
    Scenery(colors[0], colors[1], colors[2], Modifier.fillMaxSize(), flipped = i % 2 == 1)
    over()
}

private const val GHOST = 0.4f
private const val SETTLE_MS = 700L
private const val HOLD_MS = 2_200L
private const val FADE_MS = 600
private const val PHONE_WINDOW = 232f
private const val TV_CLOSE = 1.4f
internal val PREVIEW_ROOM = 20.dp
