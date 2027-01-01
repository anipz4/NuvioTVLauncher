package com.nuvio.tv.ui.screens.settings

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.mui.MuiFlag
import com.nuvio.tv.livetv.mui.backdropPaint
import com.nuvio.tv.livetv.ui.BarPart
import com.nuvio.tv.livetv.ui.GuideBackdrops
import com.nuvio.tv.livetv.ui.GuideInfoPart
import com.nuvio.tv.livetv.ui.formatClock
import com.nuvio.tv.livetv.ui.guideInfoGlass
import com.nuvio.tv.livetv.ui.modernBackdropTint
import com.nuvio.tv.mobile.touchSizeAt
import com.nuvio.tv.ui.components.nuvioRowLook
import com.nuvio.tv.ui.components.nuvioTileLook
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import java.util.Calendar

/** What the guide's drawing needs at hand. */
private class GuideLook(val live: LiveTvSettings, val change: LastChange, val phone: Boolean) {
    val hidden = BarPart.parse(live.guideInfoHidden)

    /** Without its pictures, for a background just picked to show. */
    val bare = change.key == "background"

    /** Show [part] of the info panel. */
    fun has(part: String) = part !in hidden

    fun time(hour: Int, minute: Int): String = formatClock(
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }.timeInMillis, live.use24HourClock
    )
}

/** Themes & Look > Live TV & Sports: the guide as its settings make it, or the part the last change is about. */
@Composable
internal fun GuidePreview(live: LiveTvSettings, phone: Boolean, modifier: Modifier) {
    val parts = listOf(
        GuideInfoPart.CHANNEL, GuideInfoPart.TAGS, GuideInfoPart.TITLE, GuideInfoPart.TIME, GuideInfoPart.LEFT, GuideInfoPart.CATEGORY,
        GuideInfoPart.PROGRESS, GuideInfoPart.DESCRIPTION, BarPart.POSTER
    )
    val hidden = BarPart.parse(live.guideInfoHidden)
    val change = rememberLastChange(
        "background" to live.guideBackdrop, "dark" to live.guideInfoBackground, "size" to live.modernSize, "bar" to live.modernFullBar,
        "flags" to live.modernFlags, "shape" to live.launcherCardShape, "info" to live.showProgramDetails, "video" to live.showPreview,
        "small" to live.smallHeader, "posters" to live.showPosters, "playlist" to live.showPlaylistInInfo, "names" to live.showChannelNames,
        "detailed" to live.detailedGuideRows, "lines" to live.twoLineChannelNames, "numbers" to live.showChannelNumbers, "logos" to live.showChannelLogos,
        "playing" to live.markPlayingChannel, "times" to live.showProgramTimes, "episodes" to live.showEpisodeNumbers, "now" to live.showNowLine,
        "quality" to live.showQualityBadges, "rate" to live.showFrameRate, "clock" to live.use24HourClock, *parts.map { it to (it in hidden) }.toTypedArray()
    )
    val look = GuideLook(live, change, phone)
    PreviewWindow(modifier, phone) {
        when (change.key) {
            "bar", "rate", "dark" -> PlayBar(look)
            "flags" -> Page(look) { Categories(look) }
            "shape" -> LauncherRow(look)
            else -> Page(look) {
                val base = LocalDensity.current
                val scale = when (live.modernSize) { "compact" -> 0.85f; "large" -> 1.15f; "xlarge" -> 1.3f; else -> 1f }
                val drawn = Density(base.density * scale, base.fontScale)
                CompositionLocalProvider(LocalDensity provides drawn, touchSizeAt(drawn)) {
                    when {
                        look.bare -> Background(look)
                        !phone -> TvGuide(look)
                        change.key in setOf("times", "episodes", "now", "playing", "quality") -> Timeline(look)
                        else -> PhoneList(look)
                    }
                }
            }
        }
    }
}

/** The page in the background picked, and a line round all of it when that, or its size, was just changed. */
@Composable
private fun BoxScope.Page(look: GuideLook, content: @Composable () -> Unit) {
    val picked = GuideBackdrops.normalize(look.live.guideBackdrop)
    val tint = modernBackdropTint(picked)
    if (picked != "auto") Box(Modifier.fillMaxSize().then(backdropPaint(tint)))
    if (tint != null) Box(Modifier.fillMaxSize().background(Brush.linearGradient(0f to tint.copy(alpha = 0.75f), 0.55f to tint.copy(alpha = 0.15f), 1f to tint.copy(alpha = 0.6f)))) // Stronger than on the page: in a window this small the real one is hard to tell apart
    content()
    Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(look.change, "background", "size"))
}

/** The background just picked, by name, with little of the guide over it. */
@Composable
private fun Background(look: GuideLook) = Column(Modifier.fillMaxSize()) {
    PreviewText(
        guideBackdropLabel(LocalContext.current, look.live.guideBackdrop), MaterialTheme.typography.headlineMedium,
        Modifier.padding(horizontal = NuvioTheme.spacing.lg).padding(top = if (look.phone) NuvioTheme.spacing.xl else NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.lg)
    )
    if (look.phone) PhoneList(look) else Box(Modifier.padding(NuvioTheme.spacing.lg)) { Timeline(look) }
}

@Composable
private fun TvGuide(look: GuideLook) = Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).padding(NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
    val live = look.live
    if (live.showProgramDetails || live.showPreview) Row(
        Modifier.fillMaxWidth().height(if (live.smallHeader) 104.dp else 176.dp).pointsTo(look.change, "small"), Arrangement.spacedBy(NuvioTheme.spacing.lg)
    ) {
        Part(look.change, "info", live.showProgramDetails, Modifier.weight(1.6f)) { InfoPanel(look) }
        Part(look.change, "video", live.showPreview, Modifier.weight(if (live.smallHeader) 0.6f else 1f)) { SmallVideo(Modifier.fillMaxSize()) }
    }
    Timeline(look)
}

@Composable
private fun SmallVideo(modifier: Modifier) =
    Box(modifier.nuvioTileLook(false, RoundedCornerShape(NuvioTheme.radii.lg), Color.Black)) { Scenery(ThemeColors.Crimson, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize()) } // theme-check: ok: a video

/** The panel about the highlighted show. */
@Composable
private fun InfoPanel(look: GuideLook) = Row(Modifier.fillMaxSize(), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
    val (live, change) = look.live to look.change
    val small = live.smallHeader
    val type = MaterialTheme.typography
    val quiet = NuvioTheme.colors.TextSecondary
    if (live.showPosters) Part(change, "posters", true) {
        Part(change, BarPart.POSTER, look.has(BarPart.POSTER)) { FilmCard(0, if (small) 64.dp else 108.dp, if (small) 96.dp else 162.dp) }
    } else Part(change, "posters", false) { FilmCard(0, if (small) 64.dp else 108.dp, if (small) 96.dp else 162.dp) }
    Column(Modifier.weight(1f), Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Part(change, GuideInfoPart.CHANNEL, look.has(GuideInfoPart.CHANNEL)) {
                Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Logo(0)
                    PreviewText(channel(0), type.labelLarge)
                }
            }
            Part(change, GuideInfoPart.TAGS, look.has(GuideInfoPart.TAGS)) { LiveTag() }
            Part(change, "playlist", live.showPlaylistInInfo) { PreviewText(stringResource(R.string.iptv_gx_playlist), type.labelMedium, color = quiet) }
        }
        Part(change, GuideInfoPart.TITLE, look.has(GuideInfoPart.TITLE)) { PreviewText(stringResource(SHOWS[0].first), if (small) type.titleMedium else type.titleLarge) }
        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
            Part(change, GuideInfoPart.TIME, look.has(GuideInfoPart.TIME)) { PreviewText(look.time(20, 0) + " – " + look.time(21, 0), type.labelMedium, Modifier.pointsTo(change, "clock"), quiet) }
            Part(change, GuideInfoPart.LEFT, look.has(GuideInfoPart.LEFT)) { PreviewText(stringResource(R.string.mpb_min_left, 25), type.labelMedium, color = quiet) }
            Part(change, GuideInfoPart.CATEGORY, look.has(GuideInfoPart.CATEGORY)) { PreviewText(stringResource(R.string.genre_drama), type.labelMedium, color = quiet) }
        }
        Part(change, GuideInfoPart.PROGRESS, look.has(GuideInfoPart.PROGRESS), Modifier.fillMaxWidth()) { Progress(0.58f, Modifier.fillMaxWidth(0.8f)) }
        if (!small) Part(change, GuideInfoPart.DESCRIPTION, look.has(GuideInfoPart.DESCRIPTION)) {
            Text(stringResource(R.string.sub_preview_text), style = type.bodySmall, color = quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Channels down the side, and their shows along the evening. */
@Composable
private fun Timeline(look: GuideLook) {
    val live = look.live
    val change = look.change
    val wide = look.phone
    val side = when { wide -> 96.dp; live.showChannelNames -> 196.dp; else -> 92.dp }
    Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).padding(if (wide) NuvioTheme.spacing.md else 0.dp), Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
        Row(Modifier.padding(start = side).pointsTo(change, "clock")) {
            listOf(0 to 0, 0 to 30, 1 to 0).forEach { (hour, minute) ->
                PreviewText(look.time(20 + hour, minute), MaterialTheme.typography.labelMedium, Modifier.weight(1f), NuvioTheme.colors.TextSecondary)
            }
        }
        Box {
            Column(verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
                repeat(LINES) { line ->
                    Row(Modifier.fillMaxWidth().height(if (live.detailedGuideRows && live.showChannelNames && !wide) 58.dp else if (live.showProgramTimes) 50.dp else 40.dp), Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
                        ChannelSide(look, line, Modifier.width(side).fillMaxHeight())
                        Shows(look, line)
                    }
                }
            }
            Row(Modifier.matchParentSize().padding(start = side)) {
                Spacer(Modifier.weight(0.3f))
                Box(Modifier.weight(0.7f).fillMaxHeight()) {
                    Part(change, "now", live.showNowLine, Modifier.fillMaxHeight()) { Box(Modifier.width(NuvioTheme.spacing.xxs).fillMaxHeight().background(NuvioTheme.colors.Error)) }
                }
            }
        }
    }
}

@Composable
private fun ChannelSide(look: GuideLook, line: Int, modifier: Modifier) {
    val live = look.live
    val change = look.change
    val playing = live.markPlayingChannel && line == 1
    val shape = RoundedCornerShape(NuvioTheme.radii.md)
    Row(
        modifier.then(if (line == 1) Modifier.pointsTo(change, "playing", shape = shape) else Modifier)
            .then(if (playing) Modifier.border(NuvioTheme.spacing.xxs, NuvioTheme.colors.Error, shape) else Modifier).padding(horizontal = NuvioTheme.spacing.sm), // theme-check: ok: the guide's own mark
        Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.CenterVertically
    ) {
        if (look.phone) {
            Logo(line)
            Part(change, "quality", live.showQualityBadges) { Badge(QUALITIES[line % QUALITIES.size]) }
            return@Row
        }
        Part(change, "numbers", live.showChannelNumbers) { PreviewText("${line + 1}", MaterialTheme.typography.labelLarge, color = NuvioTheme.colors.TextSecondary) }
        Part(change, "logos", live.showChannelLogos) { Logo(line) }
        Part(change, "names", live.showChannelNames, Modifier.weight(1f)) {
            Column(Modifier.pointsTo(change, "detailed", "lines")) {
                // Long enough to show what a second line is for
                Text(
                    channel(line) + " " + stringResource(R.string.home_rows_type_live), style = MaterialTheme.typography.labelLarge, color = NuvioTheme.colors.TextPrimary,
                    maxLines = if (live.twoLineChannelNames && !live.detailedGuideRows) 2 else 1, overflow = TextOverflow.Ellipsis
                )
                if (live.detailedGuideRows) PreviewText(stringResource(SHOWS[line % SHOWS.size].first), MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextSecondary)
            }
        }
        Part(change, "quality", live.showQualityBadges) { Badge(QUALITIES[line % QUALITIES.size]) }
    }
}

@Composable
private fun RowScope.Shows(look: GuideLook, line: Int) {
    val live = look.live
    (if (look.phone) PHONE_WIDTHS else WIDTHS)[line % WIDTHS.size].forEachIndexed { i, wide ->
        Column(Modifier.weight(wide).fillMaxHeight().nuvioRowLook(line == 0 && i == 0, rest = NuvioTheme.colors.BackgroundCard).padding(horizontal = NuvioTheme.spacing.md), Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
                PreviewText(stringResource(SHOWS[(line + i) % SHOWS.size].first), MaterialTheme.typography.labelLarge, Modifier.weight(1f, fill = false))
                if (i == 0) Part(look.change, "episodes", live.showEpisodeNumbers) { PreviewText("S2 E${line + 3}", MaterialTheme.typography.labelLarge, color = NuvioTheme.colors.TextSecondary) }
            }
            Part(look.change, "times", live.showProgramTimes) {
                PreviewText(if (i == 0) look.time(20, 0) else look.time(20, if (line % 2 == 0) 45 else 30), MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextSecondary)
            }
        }
    }
}

/** The guide on an upright phone: what's on each channel, and what's next. */
@Composable
private fun PhoneList(look: GuideLook) = Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).padding(NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
    if (!look.bare) Part(look.change, "video", look.live.showPreview) { SmallVideo(Modifier.fillMaxWidth().height(96.dp)) }
    repeat(LINES) { line ->
        Row(Modifier.fillMaxWidth().height(60.dp).nuvioRowLook(false, RoundedCornerShape(NuvioTheme.radii.lg), NuvioTheme.colors.BackgroundCard).padding(horizontal = NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically) {
            Part(look.change, "posters", look.live.showPosters) { FilmCard(line, 32.dp, 48.dp, shape = RoundedCornerShape(NuvioTheme.radii.sm)) }
            Logo(line)
            Column(Modifier.weight(1f)) {
                PreviewText(stringResource(SHOWS[line % SHOWS.size].first), MaterialTheme.typography.titleSmall)
                Row(Modifier, Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.CenterVertically) {
                    Progress(0.6f - line * 0.15f, Modifier.width(90.dp))
                    PreviewText(look.time(21, 0), MaterialTheme.typography.labelSmall, Modifier.pointsTo(look.change, "clock"), color = NuvioTheme.colors.TextSecondary)
                }
            }
        }
    }
}

/** The bar over a channel watched full screen. */
@Composable
private fun BoxScope.PlayBar(look: GuideLook) {
    Scenery(ThemeColors.Crimson, ThemeColors.Rose, ThemeColors.Amber, Modifier.fillMaxSize())
    val panel = look.live.modernFullBar == "panel"
    val glass = guideInfoGlass(look.live.guideInfoBackground)
    val shape = RoundedCornerShape(if (panel) NuvioTheme.radii.xl else 0.dp)
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(if (panel) NuvioTheme.spacing.lg else 0.dp)
            .then(if (panel) Modifier.background(glass, shape) else Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to glass, 1f to glass)).padding(NuvioTheme.spacing.sm))
            .pointsTo(look.change, "bar", "dark", shape = RoundedCornerShape(NuvioTheme.radii.xl)).padding(NuvioTheme.spacing.lg).padding(top = if (panel) 0.dp else 24.dp),
        Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Logo(0)
            PreviewText(stringResource(SHOWS[0].first), MaterialTheme.typography.titleLarge, Modifier.weight(1f, fill = false))
            LiveTag()
            Badge("1080p")
            Part(look.change, "rate", look.live.showFrameRate) { Badge("50 FPS") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            PreviewText(look.time(20, 0), MaterialTheme.typography.labelMedium)
            Progress(0.58f, Modifier.weight(1f))
            PreviewText(look.time(21, 0), MaterialTheme.typography.labelMedium)
        }
    }
}

/** The guide's categories, by their countries. */
@Composable
private fun Categories(look: GuideLook) = Column(Modifier.padding(NuvioTheme.spacing.xl).widthIn(max = 300.dp), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
    listOf("us" to R.string.genre_news, "gb" to R.string.home_rows_type_sports, "ca" to R.string.type_movie, "fr" to R.string.genre_drama).forEachIndexed { i, (country, name) ->
        Row(Modifier.fillMaxWidth().nuvioRowLook(i == 0, rest = NuvioTheme.colors.BackgroundCard).padding(NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically) {
            Part(look.change, "flags", look.live.modernFlags) { MuiFlag(country, NuvioTheme.spacing.xl) }
            PreviewText(country.uppercase() + " " + stringResource(name), MaterialTheme.typography.titleMedium)
        }
    }
}

/** Live TV's row on the TV's own home screen. */
@Composable
private fun LauncherRow(look: GuideLook) = Column(Modifier.padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
    PreviewText(stringResource(R.string.home_rows_type_live), MaterialTheme.typography.titleLarge)
    val (width, height) = when (look.live.launcherCardShape) { "TALL" -> 130.dp to 195.dp; "SQUARE" -> 160.dp to 160.dp; else -> 240.dp to 135.dp }
    PreviewRow(gap = NuvioTheme.spacing.lg) {
        repeat(6) { FilmCard(it, width, height, Modifier.pointsTo(look.change, "shape")) { LiveTag(Modifier.align(Alignment.BottomStart).padding(NuvioTheme.spacing.sm)) } }
    }
}

@Composable
private fun channel(line: Int) = stringResource(listOf(R.string.genre_news, R.string.home_rows_type_sports, R.string.type_movie, R.string.genre_family)[line % 4])

@Composable
private fun Logo(line: Int) = Box(Modifier.size(28.dp).background(SHOWS[line % SHOWS.size].second[1].secondary, CircleShape), Alignment.Center) {
    Icon(Icons.Filled.LiveTv, null, Modifier.size(NuvioTheme.spacing.lg), tint = Color.White) // theme-check: ok: a made-up channel's logo
}

@Composable
private fun LiveTag(modifier: Modifier = Modifier) = PreviewText(
    stringResource(R.string.home_hero_live), MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    modifier.background(NuvioTheme.colors.Error, RoundedCornerShape(NuvioTheme.radii.xs)).padding(horizontal = NuvioTheme.spacing.xs), Color.White // theme-check: ok: on red
)

/** A small label in a frame: a picture size, a frame rate. */
@Composable
internal fun Badge(text: String, modifier: Modifier = Modifier) = PreviewText(
    text, MaterialTheme.typography.labelSmall,
    modifier.border(NuvioTheme.spacing.hairline, NuvioTheme.colors.TextTertiary, RoundedCornerShape(NuvioTheme.radii.xs)).padding(horizontal = NuvioTheme.spacing.xs) // theme-check: ok: a badge in a drawing
)

@Composable
internal fun Progress(part: Float, modifier: Modifier) = Box(modifier.height(NuvioTheme.spacing.xs).background(NuvioTheme.colors.TextTertiary.copy(alpha = 0.4f), CircleShape)) {
    Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(NuvioTheme.colors.Secondary, CircleShape))
}

private const val LINES = 5
private val WIDTHS = listOf(listOf(0.5f, 0.5f), listOf(0.35f, 0.65f), listOf(1f))
private val PHONE_WIDTHS = listOf(listOf(0.62f, 0.38f), listOf(1f), listOf(0.55f, 0.45f))
private val QUALITIES = listOf("4K", "FHD", "HD")
