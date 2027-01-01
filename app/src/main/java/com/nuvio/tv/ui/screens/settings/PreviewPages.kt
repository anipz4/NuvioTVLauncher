package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.streams.StreamBadgePlacement
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.AmbientModeSettings
import com.nuvio.tv.domain.model.BackgroundMode
import com.nuvio.tv.domain.model.DetailImdbRatingsVisibility
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.launcher.AppIconSettingsState
import com.nuvio.tv.mobile.touchSizeAt
import com.nuvio.tv.ui.components.LauncherLogo
import com.nuvio.tv.ui.components.NuvioButtonLook
import com.nuvio.tv.ui.components.nuvioRowLook
import com.nuvio.tv.ui.components.nuvioTileLook
import com.nuvio.tv.ui.screens.home.HomeSize
import com.nuvio.tv.ui.screens.home.LauncherClockFormat
import com.nuvio.tv.ui.screens.player.SUBTITLE_BASE_TEXT_SP
import com.nuvio.tv.ui.screens.player.StyledSubtitleText
import com.nuvio.tv.ui.screens.player.rememberSubtitleFontFamily
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import kotlinx.coroutines.delay

/** Themes & Look > Movies & Shows: a show's page with its seasons and episodes, its hold menu, or a source. */
@Composable
internal fun TitlePreview(layout: LayoutSettingsUiState, badges: StreamBadgeSettingsUiState, phone: Boolean, modifier: Modifier) {
    val change = rememberLastChange(
        "background" to layout.detailBackgroundMode, "options" to layout.episodeOptionsOverlayStyle, "seasons" to layout.detailSeasonPostersEnabled,
        "blur" to layout.blurUnwatchedEpisodes, "ratings" to layout.detailImdbRatingsVisibility, "size" to badges.showFileSizeBadges,
        "addon" to badges.showAddonLogo, "place" to badges.badgePlacement, "player" to badges.showInPlayer, "from" to badges.playerBadgeSource
    )
    PreviewWindow(modifier, phone) {
        when (change.key) {
            "size", "addon", "place" -> Source(badges, change)
            "player", "from" -> PlayerBadges(badges, change)
            "options" -> EpisodeOptions(layout, change)
            else -> ShowPage(layout, phone, change)
        }
    }
}

@Composable
private fun BoxScope.ShowPage(layout: LayoutSettingsUiState, phone: Boolean, change: LastChange) {
    if (!phone) {
        when (layout.detailBackgroundMode) {
            BackgroundMode.NORMAL -> Film(Modifier.align(Alignment.TopEnd).size(430.dp, 240.dp).fadeIntoPage())
            BackgroundMode.CINEMATIC -> Film(Modifier.fillMaxSize().fadeDown())
            BackgroundMode.DOMINANT_COLOR -> Box(Modifier.fillMaxSize().alpha(0.5f).background(ThemeColors.Ocean.secondaryVariant))
        }
        Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "background"))
    }
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().padding(start = PREVIEW_ROOM, top = NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        PreviewText(stringResource(SHOWS[0].first), type.headlineMedium)
        if (!phone) Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Part(change, "ratings", layout.detailImdbRatingsVisibility != DetailImdbRatingsVisibility.HIDE_ALL) { PreviewScore("8.1") }
            PreviewText(stringResource(R.string.genre_fantasy), type.bodyLarge, color = NuvioTheme.colors.TextSecondary)
        }
        PreviewRow(Modifier.pointsTo(change, "seasons")) {
            repeat(4) { i ->
                val season = stringResource(R.string.episodes_season, i + 1)
                if (layout.detailSeasonPostersEnabled) FilmCard(i, if (phone) 48.dp else 64.dp, if (phone) 68.dp else 92.dp, lit = i == 0) {
                    PreviewText("${i + 1}", type.titleMedium, Modifier.align(Alignment.BottomEnd).padding(NuvioTheme.spacing.xs), Color.White) // theme-check: ok: over a picture
                } else NuvioButtonLook(season, i == 0)
            }
        }
        val ratings = layout.detailImdbRatingsVisibility
        PreviewRow(gap = NuvioTheme.spacing.lg) {
            repeat(5) { i ->
                val seen = i == 0
                Column(Modifier.width(if (phone) 130.dp else 170.dp), Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
                    Box(Modifier.fillMaxWidth().height(if (phone) 74.dp else 96.dp).then(if (!seen) Modifier.pointsTo(change, "blur") else Modifier).nuvioTileLook(seen, RoundedCornerShape(NuvioTheme.radii.lg), NuvioTheme.colors.BackgroundCard)) { // theme-check: ok: a drawing
                        val colors = SHOWS[i % SHOWS.size].second
                        Scenery(colors[0], colors[1], colors[2], Modifier.fillMaxSize(), blurred = !seen && layout.blurUnwatchedEpisodes)
                        if (seen) Progress(1f, Modifier.align(Alignment.BottomStart).fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        PreviewText(stringResource(R.string.iptv_ondemand_episode_number, i + 1), type.labelLarge)
                        Part(change, "ratings", ratings.showEpisodeRatings && (seen || ratings == DetailImdbRatingsVisibility.SHOW_ALL)) { PreviewScore(SCORES[i % SCORES.size]) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Film(modifier: Modifier, blurred: Boolean = false) = Scenery(ThemeColors.Ocean, ThemeColors.Rose, ThemeColors.Amber, modifier, sunAt = 0.5f, blurred = blurred)

/** What holding an episode opens, over the background picked. */
@Composable
private fun BoxScope.EpisodeOptions(layout: LayoutSettingsUiState, change: LastChange) {
    if (layout.episodeOptionsOverlayStyle != EpisodeOptionsOverlayStyle.NONE) Film(Modifier.fillMaxSize(), blurred = layout.episodeOptionsOverlayStyle == EpisodeOptionsOverlayStyle.BLUR)
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to NuvioTheme.colors.Background.copy(alpha = 0.9f), 0.75f to Color.Transparent)))
    Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "options"))
    Column(Modifier.align(Alignment.CenterStart).padding(NuvioTheme.spacing.xl).width(180.dp), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
        PreviewText(stringResource(R.string.iptv_ondemand_episode_number, 1), MaterialTheme.typography.titleLarge)
        listOf(R.string.hero_play, R.string.nav_library, R.string.tmdb_details_title).forEachIndexed { i, name -> MiniRow(stringResource(name), i == 0, card = true) }
    }
}

/** One source in the list a title plays from. */
@Composable
private fun BoxScope.Source(badges: StreamBadgeSettingsUiState, change: LastChange) {
    val type = MaterialTheme.typography
    val chips = @Composable {
        Row(Modifier.pointsTo(change, "place"), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
            Badge("4K")
            Badge("HDR")
            Part(change, "size", badges.showFileSizeBadges) { Badge("12.4 GB") }
        }
    }
    Column(Modifier.align(Alignment.Center).padding(NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        repeat(2) { i ->
            Row(Modifier.fillMaxWidth().nuvioRowLook(i == 0, RoundedCornerShape(NuvioTheme.radii.lg), NuvioTheme.colors.BackgroundCard).padding(NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
                    if (badges.badgePlacement == StreamBadgePlacement.TOP) chips()
                    PreviewText(stringResource(SHOWS[0].first) + " " + (if (i == 0) "2160p" else "1080p"), type.titleMedium)
                    PreviewText(stringResource(R.string.type_movie), type.bodySmall, color = NuvioTheme.colors.TextSecondary)
                    if (badges.badgePlacement != StreamBadgePlacement.TOP) chips()
                }
                Part(change, "addon", badges.showAddonLogo) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Extension, null, Modifier.size(NuvioTheme.spacing.xxl), tint = NuvioTheme.colors.Secondary)
                        PreviewText(ADDON, type.labelSmall, color = NuvioTheme.colors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** The player's title, with the source's badges beside it. */
@Composable
private fun BoxScope.PlayerBadges(badges: StreamBadgeSettingsUiState, change: LastChange) {
    Film(Modifier.fillMaxSize())
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))).padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.sm)) { // theme-check: ok: over a video
        PreviewText(stringResource(SHOWS[0].first), MaterialTheme.typography.headlineSmall, color = Color.White) // theme-check: ok: over a video
        Part(change, "player", badges.showInPlayer) {
            Row(Modifier.pointsTo(change, "from"), Arrangement.spacedBy(NuvioTheme.spacing.sm)) { listOf("4K", "HDR", "Atmos").forEach { Badge(it) } }
        }
        if (change.key == "from") PreviewText(playerBadgesLabel(badges), MaterialTheme.typography.labelMedium, color = Color.White) // theme-check: ok: over a video
        Progress(0.4f, Modifier.fillMaxWidth())
    }
}

/** Themes & Look > Player & Subtitles: a movie with a subtitle in the chosen style, or the screen the last change is about. */
@Composable
internal fun PlayerPreview(settings: PlayerSettings, phone: Boolean, modifier: Modifier) {
    val style = settings.subtitleStyle
    val change = rememberLastChange(
        "loading" to settings.loadingOverlayEnabled, "status" to settings.showPlayerLoadingStatus, "pause" to settings.pauseOverlayEnabled, "clock" to settings.osdClockEnabled,
        "hdr" to Triple(style.hdrStyleEnabled, style.hdrTextColor, style.hdrBrightness), "dim" to style.hdrDimPlayerControls,
        "subtitle" to style.copy(hdrStyleEnabled = false, hdrTextColor = 0, hdrBrightness = 0, hdrDimPlayerControls = false)
    )
    val type = MaterialTheme.typography
    val white = Color.White // theme-check: ok: over a video
    PreviewWindow(modifier, phone) {
        when (change.key) {
            "loading", "status" -> {
                Part(change, "loading", settings.loadingOverlayEnabled, Modifier.fillMaxSize()) { Film(Modifier.fillMaxSize().alpha(0.55f)) }
                Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterHorizontally) {
                    if (settings.loadingOverlayEnabled) PreviewText(stringResource(SHOWS[0].first).uppercase(), type.headlineMedium, color = white)
                    Progress(0.45f, Modifier.width(160.dp))
                    Part(change, "status", settings.showPlayerLoadingStatus) { PreviewText(stringResource(R.string.stream_finding_source), type.bodyMedium, color = white) }
                }
            }
            "pause" -> {
                Film(Modifier.fillMaxSize())
                if (!settings.pauseOverlayEnabled) Icon(Icons.Filled.Pause, null, Modifier.align(Alignment.Center).size(64.dp), tint = white)
                Part(change, "pause", settings.pauseOverlayEnabled, Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).padding(NuvioTheme.spacing.xl), Arrangement.spacedBy(NuvioTheme.spacing.sm, Alignment.CenterVertically)) { // theme-check: ok: over a video
                        PreviewText(stringResource(R.string.mpb_paused), type.labelLarge, color = white)
                        PreviewText(stringResource(SHOWS[0].first), type.headlineMedium, color = white)
                        Text(stringResource(R.string.sub_preview_text), style = type.bodyMedium, color = white, maxLines = 2)
                    }
                }
            }
            else -> {
                Film(Modifier.fillMaxSize())
                Part(change, "clock", settings.osdClockEnabled, Modifier.align(Alignment.TopEnd).padding(NuvioTheme.spacing.lg)) { PreviewText(previewTime(), type.headlineSmall, color = white) }
                val hdr = change.key == "hdr" || change.key == "dim"
                if (hdr) Badge("HDR", Modifier.align(Alignment.TopStart).padding(NuvioTheme.spacing.lg))
                if (change.key == "dim") Column(Modifier.align(Alignment.Center).alpha(style.playerControlsBrightness(true)).pointsTo(change, "dim")) {
                    Icon(Icons.Filled.Pause, null, Modifier.align(Alignment.CenterHorizontally).size(56.dp), tint = white)
                    Progress(0.4f, Modifier.width(240.dp))
                }
                val shown = style.forVideo(hdr)
                StyledSubtitleText(
                    text = AnnotatedString(stringResource(R.string.sub_preview_text)), style = shown,
                    textSizePx = with(LocalDensity.current) { (SUBTITLE_BASE_TEXT_SP * shown.size / 100f * if (phone) 0.75f else 1f).sp.toPx() },
                    fontFamily = rememberSubtitleFontFamily(shown.fontId), // theme-check: ok: a preview in the chosen font
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = NuvioTheme.spacing.xl).offset(y = -(14 + shown.verticalOffset * 2).coerceIn(4, 120).dp).pointsTo(change, "subtitle", "hdr")
                )
            }
        }
    }
}

/** The time in the clock format picked for the launcher. */
@Composable
internal fun previewTime(): String {
    val context = LocalContext.current
    return com.nuvio.tv.livetv.ui.formatClock(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 20); set(java.util.Calendar.MINUTE, 15) }.timeInMillis, LauncherClockFormat.is24(context))
}

/** Themes & Look > Font & Text Size: a page to read, in the font and at the sizes picked. */
@Composable
internal fun TextPreview(font: String, phone: Boolean, modifier: Modifier) {
    val size = HomeSize.remembered()
    val change = rememberLastChange("font" to font, "interface" to size.interfacePercent, "text" to size.textPercent)
    PreviewWindow(modifier, phone) {
        Scenery(ThemeColors.Violet, ThemeColors.Rose, ThemeColors.Amber, Modifier.align(Alignment.TopEnd).size(430.dp, 240.dp).fadeIntoPage())
        val base = LocalDensity.current
        val drawn = if (phone) base else Density(base.density * size.interfacePercent / 100f, size.textPercent / 100f)
        CompositionLocalProvider(LocalDensity provides drawn, touchSizeAt(drawn)) {
            Column(Modifier.padding(NuvioTheme.spacing.xl).pointsTo(change, "font", "interface", "text"), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
                PreviewText(stringResource(SHOWS[0].first), MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.sub_preview_text), Modifier.width(280.dp), style = MaterialTheme.typography.bodyLarge, color = NuvioTheme.colors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
                    NuvioButtonLook(stringResource(R.string.hero_play), false, icon = Icons.Filled.PlayArrow, primary = true)
                    NuvioButtonLook(stringResource(R.string.nav_library), false)
                }
                if (!phone) PreviewRow(Modifier.padding(top = NuvioTheme.spacing.md)) { repeat(6) { FilmCard(it, 150.dp, 86.dp) } }
            }
        }
    }
}

/** Themes & Look > App Icon & Banner: the icon and the logo, in the colors picked. */
@Composable
internal fun IconPreview(icon: AppIconSettingsState, phone: Boolean, modifier: Modifier) {
    val change = rememberLastChange("icon" to icon.selected, "word" to icon.launcherFollowsColour)
    val context = LocalContext.current
    val picture = remember(context, icon.selected) { context.getDrawable(icon.selected.iconResource)?.toBitmap(ICON_PX, ICON_PX)?.asImageBitmap() }
    PreviewWindow(modifier, phone) {
        Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(NuvioTheme.spacing.xl), Alignment.CenterHorizontally) {
            if (picture != null) Image(picture, null, Modifier.size(if (phone) 72.dp else 112.dp).pointsTo(change, "icon").clip(RoundedCornerShape(NuvioTheme.radii.xl)))
            LauncherLogo(Modifier.width(if (phone) 270.dp else 420.dp).pointsTo(change, "word"), icon.selected, icon.launcherFollowsColour)
        }
    }
}

/** Themes & Look > Screensaver: what shows when nothing is playing, at the pace and from the place picked. */
@Composable
internal fun ScreensaverPreview(settings: AmbientModeSettings, phone: Boolean, modifier: Modifier) {
    val change = rememberLastChange(
        "on" to settings.enabled, "music" to settings.showDuringMusic, "after" to settings.timeoutMinutes, "sleep" to settings.allowTvSleep,
        "pace" to settings.slideHoldSeconds, "photos" to settings.usePhotos, "from" to settings.artworkFrom, "rows" to settings.catalogKeys, "album" to settings.photoAlbumId
    )
    var slide by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.slideHoldSeconds) {
        while (true) {
            delay(settings.slideHoldSeconds * 1_000L)
            slide++
        }
    }
    val type = MaterialTheme.typography
    val white = Color.White // theme-check: ok: over a picture
    val corner = Modifier.padding(NuvioTheme.spacing.xl)
    PreviewWindow(modifier, phone) {
        val off = !settings.enabled || change.key == "music" && !settings.showDuringMusic
        if (off) { // The page stays as it is
            Column(corner, Arrangement.spacedBy(NuvioTheme.spacing.md)) {
                if (change.key == "music") Song(change) else PreviewText(stringResource(R.string.nav_home), type.headlineMedium)
                PreviewRow { repeat(6) { FilmCard(it, 140.dp, 80.dp) } }
                if (!phone) PreviewRow { repeat(8) { FilmCard(it + 1, 100.dp, 146.dp) } }
            }
            Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "on"))
            return@PreviewWindow
        }
        val (name, colors) = SHOWS[(slide + settings.artworkFrom.size + settings.catalogKeys.size) % SHOWS.size]
        Scenery(colors[0], colors[1], colors[2], Modifier.fillMaxSize(), sunAt = 0.6f)
        Box(Modifier.fillMaxSize().padding(NuvioTheme.spacing.sm).pointsTo(change, "on", "photos", "from", "rows", "album"))
        when (change.key) {
            "after" -> Note(pluralStringResource(R.plurals.ambient_mode_timeout_minutes, settings.timeoutMinutes, settings.timeoutMinutes), corner.pointsTo(change, "after"))
            "pace" -> Note(stringResource(R.string.ambient_slide_seconds, settings.slideHoldSeconds), corner.pointsTo(change, "pace"))
            "sleep" -> if (settings.allowTvSleep) Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) { // theme-check: ok: a screen that is off
                Icon(Icons.Filled.Bedtime, null, Modifier.size(56.dp), tint = NuvioTheme.colors.TextTertiary)
            }
        }
        if (change.key == "sleep" && settings.allowTvSleep) return@PreviewWindow
        Column(Modifier.align(Alignment.BottomStart).then(corner), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
            when {
                change.key == "music" -> Song(change)
                // The device's own pictures have no title
                settings.usePhotos -> Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(NuvioTheme.spacing.xxl), tint = white)
                else -> {
                    PreviewText(stringResource(name), type.headlineLarge, color = white)
                    PreviewText(stringResource(R.string.type_movie), type.bodyLarge, color = white)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier) =
    PreviewText(text, MaterialTheme.typography.headlineMedium, modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(horizontal = NuvioTheme.spacing.xl, vertical = NuvioTheme.spacing.sm), Color.White) // theme-check: ok: over a picture

/** What plays in Music. */
@Composable
private fun Song(change: LastChange) = Row(
    Modifier.pointsTo(change, "music").nuvioRowLook(false, rest = NuvioTheme.colors.BackgroundCard).padding(NuvioTheme.spacing.md),
    Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically
) {
    Icon(Icons.Filled.MusicNote, null, Modifier.size(NuvioTheme.spacing.xl), tint = NuvioTheme.colors.Secondary)
    Column(verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)) {
        PreviewText(stringResource(R.string.music_nav_label), MaterialTheme.typography.titleMedium)
        Progress(0.4f, Modifier.width(120.dp))
    }
}

internal const val ADDON = "Cinemeta"
private const val ICON_PX = 192
