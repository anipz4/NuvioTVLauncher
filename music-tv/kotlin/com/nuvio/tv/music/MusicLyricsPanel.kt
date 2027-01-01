package com.nuvio.tv.music

import kotlinx.coroutines.launch
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.focusable
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.music.bitchord.data.lyrics.LyricLine
import com.nuvio.tv.R
import com.nuvio.tv.core.performance.PerformanceMode
import com.nuvio.tv.ui.components.LocalGlassButtons
import com.nuvio.tv.ui.components.listEdgeFade
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** How large lyrics are: under the player on a phone, beside it, or over the whole screen (and beside it on a tablet). */
internal enum class LyricsSize(val sung: TextUnit, val untimed: TextUnit, val gap: Dp) {
    SMALL(MusicType.Headline, MusicType.Title, 12.dp),
    SIDE(MusicType.Display, MusicType.Large, 16.dp),
    FULL(MusicType.Hero, MusicType.Headline, 28.dp)
}

/** How many lines show on each side of the one being sung. */
private const val LINES_AROUND = 2
private const val LINES = 2 * LINES_AROUND + 1

/** How long the lines take to move up by one. */
private const val LINE_CHANGE_MS = 350

/** A song's lines to read, in order; instrumental stretches (empty lines) aren't any. */
internal fun readLines(lines: List<LyricLine>): List<LyricLine> = lines.filterNot { it.isGap }

/**
 * The place among the [readLines] of the line in focus: the one being sung, or the one coming up before the singing
 * starts and during an instrumental stretch.
 */
internal fun lyricInFocus(lines: List<LyricLine>, positionMs: Long): Int {
    val current = lines.indexOfLast { it.timeMs <= positionMs }
    val before = if (current <= 0) 0 else lines.subList(0, current).count { !it.isGap }
    return before.coerceAtMost((lines.count { !it.isGap } - 1).coerceAtLeast(0))
}

/**
 * How much smaller lyrics are drawn (1 = not at all) so that any five lines, long ones on two rows, fit in the height:
 * around the line in the middle of it or, [onBottom], with the last of them on its bottom edge.
 */
internal fun lyricFit(heights: (scale: Float) -> List<Float>, gap: Float, room: Float, onBottom: Boolean = false): Float = FITS.firstOrNull { scale ->
    val tall = heights(scale)
    if (onBottom) return@firstOrNull tall.windowed(2 * LINES_AROUND + 1, partialWindows = true).all { it.sum() + gap * scale * (it.size - 1) <= room }
    tall.indices.all { at ->
        fun side(step: Int) = tall[at] / 2 + (1..LINES_AROUND).sumOf { tall.getOrNull(at + it * step)?.plus(gap * scale)?.toDouble() ?: 0.0 }
        maxOf(side(-1), side(1)) <= room / 2
    }
} ?: FITS.last()

private val FITS = listOf(1f, 0.9f, 0.8f, 0.75f, 0.7f, 0.65f, 0.6f, 0.55f, 0.5f)

/** The song's lyrics: following the song where they are timed, otherwise the whole text to scroll through. */
@Composable
internal fun LyricsPanel(
    state: MusicLyricsViewModel.State,
    positionMs: Long,
    size: LyricsSize,
    modifier: Modifier = Modifier,
    /** Shows where the lyrics come from under them, with Try Another Source while there is one. */
    onTryAnother: (() -> Unit)? = null,
    /** A caption right under the last line, which then keeps to one place over it; and the room under the lyrics, for it at least. */
    caption: (@Composable (MusicLyricsViewModel.State.Ready) -> Unit)? = null,
    captionRoom: Dp = 0.dp,
    /** The five lines fill the height exactly: the first starts at its top and the last ends at its bottom, as the cover beside them does. */
    fill: Boolean = false,
    /** How the remote scrolls lyrics that aren't timed. */
    remote: LyricsRemote? = null
) {
    val ready = state as? MusicLyricsViewModel.State.Ready
    Column(modifier.fillMaxHeight()) { BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val kept = if (caption == null) 0.dp else captionRoom
        // The next song's lyrics, or the same from another source: the old ones fade out, then the new ones in.
        AnimatedContent(
            state, Modifier.fillMaxSize().padding(bottom = kept),
            transitionSpec = { (fadeIn(tween(350, delayMillis = 200)) togetherWith fadeOut(tween(200))).using(null) },
            contentKey = { (it as? MusicLyricsViewModel.State.Ready)?.lyrics ?: it }, label = "lyrics" // theme-check: ok: an animation name, not shown
        ) { shown -> Column(Modifier.fillMaxSize()) { when (shown) {
            MusicLyricsViewModel.State.Idle -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopStart
            ) {
                Text(
                    text = stringResource(R.string.music_p2_play_a_track_to_see),
                    color = MusicPalette.textMuted,
                    fontSize = MusicType.Body
                )
            }
            MusicLyricsViewModel.State.Loading -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MusicPalette.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp)
                )
            }
            MusicLyricsViewModel.State.Unavailable -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopStart
            ) {
                Text(
                    text = stringResource(R.string.music_lyrics_none),
                    color = MusicPalette.textMuted,
                    fontSize = MusicType.Body
                )
            }
            is MusicLyricsViewModel.State.Ready -> {
                if (shown.lyrics.hasTiming) SungLyrics(shown.lyrics.lines, positionMs, size, onBottom = caption != null, fill = fill)
                else UntimedLyrics(shown.lyrics.lines, size, remote.takeIf { shown == state })
            }
        } } }
        if (caption != null && ready != null) Box(Modifier.offset(y = maxHeight - kept + 6.dp)) { caption(ready) }
        }
        if (onTryAnother != null && state is MusicLyricsViewModel.State.Ready) LyricsSourceLine(state, onTryAnother)
    }
}

/** Under the lyrics: their source, and the way to the next one when these don't match the song. */
@Composable
private fun LyricsSourceLine(state: MusicLyricsViewModel.State.Ready, onTryAnother: () -> Unit) = Row(
    // As tall with the button as without, so the lyrics don't move when it comes.
    Modifier.fillMaxWidth().heightIn(min = NuvioTheme.spacing.xxxl),
    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        lyricsSource(state), color = MusicLook.OnImage.copy(alpha = 0.6f), fontSize = MusicType.Small,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
    )
    if (state.others) CompositionLocalProvider(LocalGlassButtons provides true) {
        MusicButton(
            stringResource(R.string.music_lyrics_try_another), onTryAnother,
            lift = false, compact = true
        )
    }
}

/** Where the lyrics come from, in words. */
@Composable
internal fun lyricsSource(state: MusicLyricsViewModel.State.Ready): String =
    stringResource(R.string.music_lyrics_source, state.lyrics.source.let { if (it == MusicLyricsRepository.CAPTIONS) stringResource(R.string.music_lyrics_captions) else it })

/** The remote on lyrics that aren't timed: [focus] highlights them, and Up at their top and Down at their end leave them. */
internal class LyricsRemote(val focus: FocusRequester, val up: () -> Unit, val down: () -> Unit, val onFocus: (Boolean) -> Unit = {})

/** How much of what shows, one press of the remote scrolls. */
private const val SCROLL_SHARE = 0.4f

/** Lyrics without times: all of them, to scroll through. With the remote on them they are brighter, and a line beside them shows how far they are. */
@Composable
private fun ColumnScope.UntimedLyrics(lines: List<LyricLine>, size: LyricsSize, remote: LyricsRemote?) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    val scrolls by remember { derivedStateOf { listState.canScrollForward || listState.canScrollBackward } }
    val keys = if (remote == null) Modifier else Modifier
        .focusRequester(remote.focus)
        .onFocusChanged { focused = it.isFocused; remote.onFocus(it.isFocused) }
        .onPreviewKeyEvent { event ->
            val down = event.key == Key.DirectionDown
            if (event.type != KeyEventType.KeyDown || !down && event.key != Key.DirectionUp) return@onPreviewKeyEvent false
            val more = if (down) listState.canScrollForward else listState.canScrollBackward
            when {
                more -> scope.launch { listState.animateScrollBy(listState.layoutInfo.viewportSize.height * if (down) SCROLL_SHARE else -SCROLL_SHARE) }
                event.nativeKeyEvent.repeatCount > 0 -> Unit // A held button stops at the end.
                down -> remote.down()
                else -> remote.up()
            }
            true
        }
        .focusable(scrolls) // theme-check: ok: text to scroll, which a finger drags
        .drawWithContent {
            drawContent()
            val shown = listState.layoutInfo.visibleItemsInfo
            val all = listState.layoutInfo.totalItemsCount
            if (!focused || shown.isEmpty() || all == 0) return@drawWithContent
            val x = this.size.width - 2.dp.toPx()
            fun line(from: Float, to: Float, alpha: Float) = drawLine(
                MusicLook.OnImage.copy(alpha = alpha), Offset(x, this.size.height * from), Offset(x, this.size.height * to), 4.dp.toPx(), StrokeCap.Round
            )
            line(0f, 1f, 0.16f)
            line(shown.first().index / all.toFloat(), (shown.last().index + 1) / all.toFloat(), 0.92f)
        }
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().then(keys).listEdgeFade(listState).padding(end = if (remote == null) 0.dp else 16.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "lyrics-untimed") {
            Text(
                text = stringResource(R.string.music_p2_lyrics_aren_t_time_synced),
                color = MusicLook.OnImage.copy(alpha = 0.6f),
                fontSize = MusicType.Small
            )
        }
        itemsIndexed(lines, key = { index, _ -> index }) { _, line ->
            if (line.isGap) Spacer(Modifier.height(12.dp))
            else Text(
                text = line.text,
                color = MusicLook.OnImage.copy(alpha = if (focused) 0.95f else 0.62f),
                fontSize = size.untimed,
                lineHeight = MusicType.HeadingLine
            )
        }
    }
}

/**
 * Lyrics that follow the song: the line being sung in the middle, large and sharp, with two before and two after it, each
 * more out of focus. [onBottom]: the last of them stands on the bottom edge instead, and at the end of the song the lines
 * stay and the light goes on to the last one. Everything is drawn from one number, where the song is among the lines, so no line can lag or flash.
 * [fill]: five lines from the top edge to the bottom one, also at the song's start and end, where the light moves instead.
 */
@Composable
private fun ColumnScope.SungLyrics(lines: List<LyricLine>, positionMs: Long, size: LyricsSize, onBottom: Boolean, fill: Boolean) {
    val read = remember(lines) { readLines(lines) }
    if (read.isEmpty()) return
    val focus = lyricInFocus(lines, positionMs)
    // Performance Mode moves the lines at once and only fades them.
    val light by PerformanceMode.active.collectAsState()
    val at = remember(read) { Animatable(focus.toFloat()) }
    LaunchedEffect(at, focus) {
        if (light || abs(focus - at.value) > LINES_AROUND) at.snapTo(focus.toFloat()) else at.animateTo(focus.toFloat(), tween(LINE_CHANGE_MS))
    }
    val share = read[focus].sungShare(positionMs)
    // The player reports its position a few times a second; in between, the light travels instead of stepping.
    val sweep = key(read, focus) { animateFloatAsState(share, tween(durationMillis = 200, easing = LinearEasing), label = "lyric-sweep") }
    // The first of the five lines, with the song at [line].
    fun first(line: Int) = if (fill) (line - LINES_AROUND).coerceAtMost(read.size - LINES).coerceAtLeast(0) else line - LINES_AROUND
    val shown by remember(at) { derivedStateOf { first(floor(at.value).toInt())..first(ceil(at.value).toInt()) + LINES - 1 } }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val style = LocalTextStyle.current.copy(fontSize = size.sung, fontWeight = FontWeight.Bold, lineHeight = MusicType.HeadingLine)
        val fit = remember(read, width, height, size, density, style.fontFamily) {
            val onOneRow = read.map { measurer.measure(it.text, style, softWrap = false, maxLines = 1).size }
            lyricFit(
                heights = { scale ->
                    onOneRow.mapIndexed { at, row ->
                        if (row.width * scale <= width) row.height * scale
                        else measurer.measure(read[at].text, style.copy(fontSize = size.sung * scale), constraints = Constraints(maxWidth = width)).size.height.toFloat()
                    }
                },
                gap = with(density) { size.gap.toPx() }, room = height.toFloat(), onBottom = onBottom || fill
            )
        }
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                for (index in shown.first.coerceAtLeast(0)..shown.last.coerceAtMost(read.lastIndex)) key(index) {
                    SungLine(
                        text = read[index].text,
                        style = style.copy(fontSize = size.sung * fit),
                        light = light,
                        away = { (index - at.value).let { if (fill) it.coerceIn(-LINES_AROUND.toFloat(), LINES_AROUND.toFloat()) else it } },
                        sung = { if (index < focus) 1f else if (index == focus) sweep.value else 0f },
                        modifier = Modifier.layoutId(index)
                    )
                }
            }
        ) { measurables, room ->
            val placed = measurables.associate { (it.layoutId as Int) to it.measure(Constraints(maxWidth = room.maxWidth)) }
            layout(room.maxWidth, room.maxHeight) {
                val gap = size.gap.toPx() * fit
                val from = floor(at.value).toInt()
                fun Placeable.put(top: Float) {
                    val tall = this.height // Not the panel's
                    val outside = maxOf(-top, top + tall - room.maxHeight, 0f)
                    // A line without room for all of it isn't shown cut off.
                    placeWithLayer(0, top.roundToInt()) { alpha = (1f - outside * 4 / tall.coerceAtLeast(1)).coerceIn(0f, 1f) }
                }
                if (fill) {
                    val row = placed.values.minOfOrNull { it.height } ?: 0
                    // Each line's top with the song at [line]: the room left over is shared between them.
                    fun tops(line: Int): Map<Int, Float> {
                        val five = first(line).let { it..it + LINES - 1 }
                        val space = ((room.maxHeight - five.sumOf { placed[it]?.height ?: row }) / (LINES - 1f)).coerceAtLeast(0f)
                        val tops = HashMap<Int, Float>()
                        tops[five.first - 1] = -space - (placed[five.first - 1]?.height ?: row)
                        var top = 0f
                        for (index in five.first..five.last + 1) { tops[index] = top; top += (placed[index]?.height ?: row) + space }
                        return tops
                    }
                    val now = tops(from)
                    val next = tops(ceil(at.value).toInt())
                    placed.forEach { (index, line) -> line.put(lerp(now[index] ?: next.getValue(index), next[index] ?: now.getValue(index), at.value - from)) }
                    return@layout
                }
                fun step(index: Int) = (placed[index]?.height ?: 0) / 2f + gap + (placed[index + 1]?.height ?: 0) / 2f
                // The middle of each line, counted from the middle of the line the song is at.
                val middles = HashMap<Int, Float>()
                middles[from] = 0f
                for (index in from + 1..(placed.keys.maxOrNull() ?: from)) middles[index] = middles.getValue(index - 1) + step(index - 1)
                for (index in from - 1 downTo (placed.keys.minOrNull() ?: from)) middles[index] = middles.getValue(index + 1) - step(index)
                // Where the line the song is at belongs, on its way to where the next one does.
                fun lastEnds(line: Int) = (line + LINES_AROUND).coerceAtMost(read.lastIndex).let { (middles[it] ?: 0f) + (placed[it]?.height ?: 0) / 2f }
                val way = at.value - from
                val middle = if (onBottom) room.maxHeight - lerp(lastEnds(from), if (way > 0f) lastEnds(from + 1) else 0f, way) else room.maxHeight / 2f - step(from) * way
                placed.forEach { (index, line) -> line.put(middle + middles.getValue(index) - line.height / 2f) }
            }
        }
    }
}

/** How much of this line has been sung: by its words where they are timed, otherwise evenly until its end. */
internal fun LyricLine.sungShare(positionMs: Long): Float {
    if (isWordSynced) return (revealedChars(positionMs) / text.length.coerceAtLeast(1)).coerceIn(0f, 1f)
    val end = sungUntilMs ?: (timeMs + 4_000L)
    return ((positionMs - timeMs).toFloat() / (end - timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
}

/** How strong, and how blurred, a line is by its distance from the one in focus: that line, the next, the one after, gone. */
private val LIT = floatArrayOf(1f, 0.4f, 0.26f, 0f)
private val UNLIT = floatArrayOf(0.5f, 0.4f, 0.26f, 0f)
private val BLUR_DP = floatArrayOf(0f, 2f, 4.5f, 6f)

/** The value between two steps of a list like [LIT], [away] lines from its start. */
private fun FloatArray.at(away: Float): Float {
    val from = away.toInt().coerceIn(0, lastIndex)
    val to = (from + 1).coerceAtMost(lastIndex)
    return this[from] + (this[to] - this[from]) * (away - from).coerceIn(0f, 1f)
}

/** One line, [away] lines from the one in focus, of which [sung] (0 to 1) has been sung. */
@Composable
private fun SungLine(text: String, style: TextStyle, light: Boolean, away: () -> Float, sung: () -> Float, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Text(
        text = text,
        // Drawn below, where its focus can change without laying the text out again.
        color = Color.Transparent,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f - 0.06f * abs(away()).coerceAtMost(1f)
                scaleY = scaleX
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
            }
            .drawBehind {
                val drawn = layout ?: return@drawBehind
                val distance = abs(away())
                val lit = MusicLook.OnImage.copy(alpha = LIT.at(distance))
                val unlit = MusicLook.OnImage.copy(alpha = UNLIT.at(distance))
                val blur = if (light) 0f else BLUR_DP.at(distance).dp.toPx()
                val share = sung()
                when {
                    // Only the text's shadow is seen: it is soft on every Android version, where a blur needs Android 12.
                    blur >= 1f -> (if (share > 0.5f) lit else unlit).let { drawText(drawn, it.copy(alpha = 0.004f), shadow = Shadow(it, Offset.Zero, blur)) }
                    share <= 0f -> drawText(drawn, unlit)
                    share >= 1f -> drawText(drawn, lit)
                    else -> drawSweep(drawn, share * text.length, lit, unlit)
                }
            }
    )
}

/**
 * The line lighting up from [unlit] to [lit] as it is sung, [chars] characters so far, row by row. Each letter is drawn
 * once, in a colour that runs softly from one to the other, so nothing shows through at its edges.
 */
private fun DrawScope.drawSweep(text: TextLayoutResult, chars: Float, lit: Color, unlit: Color) {
    val soft = text.layoutInput.style.fontSize.toPx()
    for (row in 0 until text.lineCount) {
        val start = text.getLineStart(row)
        val end = text.getLineEnd(row, visibleEnd = true)
        if (end <= start) continue
        val share = ((chars - start) / (end - start)).coerceIn(0f, 1f)
        val left = text.getLineLeft(row)
        val right = text.getLineRight(row)
        val reach = (right - left + soft) * share
        val brush = if (text.getParagraphDirection(start) == ResolvedTextDirection.Rtl) {
            Brush.horizontalGradient(listOf(unlit, lit), startX = right - reach, endX = right - reach + soft)
        } else {
            Brush.horizontalGradient(listOf(lit, unlit), startX = left + reach - soft, endX = left + reach)
        }
        // Its own alpha, or it takes the one of the text laid out, which is transparent.
        clipRect(top = text.getLineTop(row), bottom = text.getLineBottom(row)) { drawText(text, brush, alpha = 1f) }
    }
}
