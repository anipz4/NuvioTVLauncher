package com.nuvio.tv.ui.screens.settings

import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.Arrangement
import com.nuvio.tv.mobile.MobileAppBar
import com.nuvio.tv.mobile.BarStyleRows
import com.nuvio.tv.mobile.BarStyle
import com.nuvio.tv.ui.components.CardPage
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.CardDepthStyle
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.nuvio.tv.core.streams.StreamBadgePlacement
import com.nuvio.tv.core.streams.StreamBadgeSettings
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.AmbientModeSettings
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.BackgroundMode
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.DetailImdbRatingsVisibility
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.domain.model.HomeImdbRatingsVisibility
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.launcher.AppIconManager
import com.nuvio.tv.launcher.AppIconSettingsState
import com.nuvio.tv.launcher.AppIconSplash
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.ui.BarPart
import com.nuvio.tv.livetv.ui.GuideBackdrops
import com.nuvio.tv.livetv.ui.GuideInfoPart
import com.nuvio.tv.mobile.MobileMode
import com.nuvio.tv.ui.components.picture
import com.nuvio.tv.ui.testing.Screens
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.testing.assertTapsFit
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The previews of Themes & Look: each setting of a page changes what its preview shows, beyond the line drawn round it for a moment. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = Screens.TV, application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LookPreviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun after() { MobileMode.touchscreen = null; MobileMode.phoneDevice = false }

    private fun settle(ms: Long) { Snapshot.sendApplyNotifications(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }

    private fun pixels(): IntArray {
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        return IntArray(view.width * view.height).also { bitmap.getPixels(it, 0, view.width, 0, 0, view.width, view.height) }
    }

    /** From [start], each of [changes] is made and taken back: both times the preview must come to rest on a different picture. */
    private fun <T> eachChanges(name: String, phone: Boolean, start: T, changes: Map<String, (T) -> T>, preview: @Composable (T, Modifier) -> Unit) {
        if (phone) MobileMode.touchscreen = true else asTelevision()
        var now by mutableStateOf(start)
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(if (phone) Modifier.fillMaxWidth() else Modifier.width(430.dp)) { preview(now, Modifier.fillMaxWidth()) } } }
        val screen = if (phone) "phone" else "tv"
        settle(1_500)
        compose.picture("preview $screen $name")
        val same = changes.mapNotNull { (setting, change) ->
            now = change(start)
            settle(400)
            compose.picture("preview $screen $name $setting")
            settle(3_500)
            val changed = pixels()
            now = start
            settle(4_000)
            setting.takeIf { changed.contentEquals(pixels()) }
        }
        assertEquals("settings that change nothing in the preview", emptyList<String>(), same)
    }

    private val layout = LayoutSettingsUiState(posterCardWidthDp = 126, posterCardCornerRadiusDp = 12)

    private val home = mapOf<String, (LayoutSettingsUiState) -> LayoutSettingsUiState>(
        "classic" to { it.copy(selectedLayout = HomeLayout.CLASSIC) }, "grid" to { it.copy(selectedLayout = HomeLayout.GRID) },
        "landing" to { it.copy(modernHeroLandingEnabled = !it.modernHeroLandingEnabled) }, "type" to { it.copy(catalogTypeSuffixEnabled = !it.catalogTypeSuffixEnabled) },
        "ratings" to { it.copy(homeImdbRatingsVisibility = if (it.homeImdbRatingsVisibility.showRatings) HomeImdbRatingsVisibility.HIDE_ALL else HomeImdbRatingsVisibility.SHOW_ALL) }
    )

    @Test fun `home on a TV`() = eachChanges("home", false, layout, home + mapOf(
        "wide" to { it.copy(modernHeroFullScreenBackdropEnabled = !it.modernHeroFullScreenBackdropEnabled) }, "color" to { it.copy(homeBackgroundMode = BackgroundMode.DOMINANT_COLOR) }
    )) { s, m -> HomePreview(s, false, m) }

    @Test fun `classic home on a TV`() = eachChanges("classic home", false, layout.copy(selectedLayout = HomeLayout.CLASSIC), mapOf(
        "glow" to { it.copy(classicFocusGradientEnabled = !it.classicFocusGradientEnabled) }, "hero" to { it.copy(heroSectionEnabled = !it.heroSectionEnabled) },
        "addon" to { it.copy(catalogAddonNameEnabled = !it.catalogAddonNameEnabled) }
    )) { s, m -> HomePreview(s, false, m) }

    @Test fun `the carousel's row on a TV`() = eachChanges("carousel", false, layout.copy(modernHeroLandingEnabled = true), mapOf(
        "centred" to { it.copy(heroLandingCentredRowEnabled = !it.heroLandingCentredRowEnabled) }
    )) { s, m -> HomePreview(s, false, m) }

    @Test @Config(qualifiers = Screens.PHONE) fun `home on a phone`() = eachChanges("home", true, layout, home) { s, m -> HomePreview(s, true, m) }

    private val cards = mapOf<String, (LayoutSettingsUiState) -> LayoutSettingsUiState>(
        "width" to { it.copy(posterCardWidthDp = 104) }, "corner" to { it.copy(posterCardCornerRadiusDp = 0) }, "landscape" to { it.copy(modernLandscapePostersEnabled = !it.modernLandscapePostersEnabled) },
        "logo" to { it.copy(alwaysShowLandscapeClearlogo = !it.alwaysShowLandscapeClearlogo) }, "saved" to { it.copy(showLibraryBadge = !it.showLibraryBadge) },
        "names" to { it.copy(modernPosterLabelsEnabled = !it.modernPosterLabelsEnabled) }, "depth" to { it.copy(cardDepthStyle = it.cardDepthStyle.copy(enabled = !it.cardDepthStyle.enabled)) },
        "depth on posters" to { it.copy(cardDepthStyle = it.cardDepthStyle.copy(enabled = true, edgeStrength = 70)) },
        "watching wide" to { it.copy(continueWatchingCardStyle = ContinueWatchingCardStyle.WIDE) }, "watching poster" to { it.copy(continueWatchingCardStyle = ContinueWatchingCardStyle.POSTER) }
    )

    @Test fun `cards on a TV`() = eachChanges("cards", false, layout, cards + mapOf("expand" to { it.copy(focusedPosterBackdropExpandEnabled = !it.focusedPosterBackdropExpandEnabled) })) { s, m -> CardsPreview(s, false, m) }

    @Test @Config(qualifiers = Screens.PHONE) fun `cards on a phone`() = eachChanges("cards", true, layout, cards) { s, m -> CardsPreview(s, true, m) }

    /** Every slider of the depth effect and each kind of card it goes on shows, once it is on. */
    private val deep = layout.copy(cardDepthStyle = CardDepthStyle(enabled = true))
    private val depths = mapOf<String, (CardDepthStyle) -> CardDepthStyle>(
        "edge" to { it.copy(edgeStrength = 70) }, "sheen" to { it.copy(sheenStrength = 25) }, "coverage" to { it.copy(edgeCoverage = 100) }, "on posters" to { it.copy(postersEnabled = false) },
        "on watching" to { it.copy(continueWatchingEnabled = false) }, "on episodes" to { it.copy(episodeCardsEnabled = false) }, "on cast" to { it.copy(castEnabled = false) }, "on trailers" to { it.copy(trailersEnabled = false) }
    ).mapValues { (_, change) -> { s: LayoutSettingsUiState -> s.copy(cardDepthStyle = change(s.cardDepthStyle)) } }

    @Test fun `depth on a TV`() = eachChanges("depth", false, deep, depths) { s, m -> CardsPreview(s, false, m) }
    @Test @Config(qualifiers = Screens.PHONE) fun `depth on a phone`() = eachChanges("depth", true, deep, depths) { s, m -> CardsPreview(s, true, m) }

    private val pages = mapOf<String, (PageCardsLook) -> PageCardsLook>(
        "library" to { it.copy(page = CardPage.LIBRARY) }, "width" to { it.copy(own = it.own.copy(width = 140)) }, "corner" to { it.copy(own = it.own.copy(radius = 0)) },
        "nutube" to { PageCardsLook(CardPage.NUTUBE, nuTube = 104) }
    )

    @Test fun `another page's cards on a TV`() = eachChanges("pages", false, PageCardsLook(), pages) { s, m -> CardsPreview(layout, false, m, s) }
    @Test @Config(qualifiers = Screens.PHONE) fun `another page's cards on a phone`() = eachChanges("pages", true, PageCardsLook(), pages) { s, m -> CardsPreview(layout, true, m, s) }

    /** Each style of the phone's bar looks unlike the others, and Adaptive goes from names to icons and back by itself. */
    @Test @Config(qualifiers = Screens.PHONE) fun `menu bar on a phone`() {
        MobileMode.touchscreen = true
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { MenuBarPreview(ThemeSettingsUiState(), Modifier.fillMaxWidth()) } }
        settle(1_000)
        val looks = BarStyle.entries.map { style ->
            MobileAppBar.setStyle(compose.activity, style)
            settle(500)
            compose.picture("preview phone bar ${style.key}")
            pixels().toList()
        }
        assertEquals(BarStyle.entries.size - 1, looks.distinct().size) // At the top of a page Adaptive is as big as Always Expanded
        MobileAppBar.setStyle(compose.activity, BarStyle.ADAPTIVE)
        settle(600)
        val named = pixels()
        settle(1_800)
        compose.picture("preview phone bar adaptive small")
        assertFalse(named.contentEquals(pixels()))
        MobileAppBar.setStyle(compose.activity, BarStyle.STANDARD)
    }

    private fun choices(name: String, rows: @Composable () -> Unit) {
        compose.setContent { NuvioTheme { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { rows() } } }
        settle(1_000)
        compose.picture(name)
        compose.assertTapsFit()
    }

    @Composable private fun CardChoices() {
        LookSection("Posters") { LayoutPosterCardSection(layout) {} }
        LookSection("Continue Watching") { LayoutContinueWatchingCardSection(layout) {} }
    }

    @Test @Config(qualifiers = Screens.PHONE) fun `card choices on a phone`() { MobileMode.touchscreen = true; choices("choices phone cards") { CardChoices() } }
    @Test @Config(qualifiers = Screens.PHONE) fun `depth choices on a phone`() { MobileMode.touchscreen = true; choices("choices phone depth") { LookSection("Card Depth Effect") { LayoutCardDepthSection(deep) {} } } }
    @Test @Config(qualifiers = Screens.PHONE) fun `bar styles on a phone`() { MobileMode.touchscreen = true; choices("choices phone bar") { LookSection("Navigation Bar") { BarStyleRows() } } }
    @Test @Config(qualifiers = Screens.PHONE) fun `title page choices on a phone`() { MobileMode.touchscreen = true; choices("choices phone titles") { LayoutDetailLookSection(layout) {} } }

    private fun customColor(name: String, gradient: Boolean) {
        MobileMode.touchscreen = true
        compose.setContent { NuvioTheme { CustomThemeDialog(CustomThemeColors.solid(0xFFB37A), gradient, {}, {}) } }
        settle(1_500)
        if (gradient) { compose.onNodeWithText("Gradient").performClick(); settle(500) }
        compose.picture(name)
        compose.assertTapsFit()
    }

    @Test @Config(qualifiers = Screens.PHONE) fun `custom color on a phone`() = customColor("custom color phone", false)
    @Test @Config(qualifiers = Screens.PHONE) fun `custom gradient on a phone`() = customColor("custom gradient phone", true)

    private val titles = mapOf<String, (Pair<LayoutSettingsUiState, StreamBadgeSettings>) -> Pair<LayoutSettingsUiState, StreamBadgeSettings>>(
        "options artwork" to { (l, b) -> l.copy(episodeOptionsOverlayStyle = EpisodeOptionsOverlayStyle.ARTWORK) to b }, "options none" to { (l, b) -> l.copy(episodeOptionsOverlayStyle = EpisodeOptionsOverlayStyle.NONE) to b },
        "seasons" to { (l, b) -> l.copy(detailSeasonPostersEnabled = !l.detailSeasonPostersEnabled) to b }, "blur" to { (l, b) -> l.copy(blurUnwatchedEpisodes = !l.blurUnwatchedEpisodes) to b },
        "ratings" to { (l, b) -> l.copy(detailImdbRatingsVisibility = DetailImdbRatingsVisibility.HIDE_UNWATCHED_EPISODES) to b },
        "size" to { (l, b) -> l to b.copy(showFileSizeBadges = !b.showFileSizeBadges) }, "addon" to { (l, b) -> l to b.copy(showAddonLogo = !b.showAddonLogo) },
        "place" to { (l, b) -> l to b.copy(badgePlacement = StreamBadgePlacement.TOP) }, "player" to { (l, b) -> l to b.copy(showInPlayer = !b.showInPlayer) }
    )

    @Test fun `title pages on a TV`() = eachChanges("titles", false, layout to StreamBadgeSettings(), titles + mapOf(
        "cinematic" to { (l, b) -> l.copy(detailBackgroundMode = BackgroundMode.CINEMATIC) to b }, "color" to { (l, b) -> l.copy(detailBackgroundMode = BackgroundMode.DOMINANT_COLOR) to b }
    )) { (l, b), m -> TitlePreview(l, StreamBadgeSettingsUiState(b), false, m) }

    @Test @Config(qualifiers = Screens.PHONE) fun `title pages on a phone`() = eachChanges("titles", true, layout to StreamBadgeSettings(), titles) { (l, b), m -> TitlePreview(l, StreamBadgeSettingsUiState(b), true, m) }

    private val guide = mapOf<String, (LiveTvSettings) -> LiveTvSettings>(
        "onyx" to { it.copy(guideBackdrop = "onyx") }, "emerald" to { it.copy(guideBackdrop = "emerald") }, "dark" to { it.copy(guideInfoBackground = "solid") },
        "compact" to { it.copy(modernSize = "compact") }, "xlarge" to { it.copy(modernSize = "xlarge") }, "panel" to { it.copy(modernFullBar = "panel") },
        "video" to { it.copy(showPreview = !it.showPreview) }, "posters" to { it.copy(showPosters = !it.showPosters) }, "playing" to { it.copy(markPlayingChannel = !it.markPlayingChannel) },
        "times" to { it.copy(showProgramTimes = !it.showProgramTimes) }, "episodes" to { it.copy(showEpisodeNumbers = !it.showEpisodeNumbers) }, "now" to { it.copy(showNowLine = !it.showNowLine) },
        "quality" to { it.copy(showQualityBadges = !it.showQualityBadges) }, "rate" to { it.copy(showFrameRate = !it.showFrameRate) }, "clock" to { it.copy(use24HourClock = !it.use24HourClock) }
    )

    @Test fun `live TV on a TV`() = eachChanges("live", false, LiveTvSettings(), guide + mapOf(
        "flags" to { it.copy(modernFlags = !it.modernFlags) }, "tall" to { it.copy(launcherCardShape = "TALL") }, "info" to { it.copy(showProgramDetails = !it.showProgramDetails) },
        "small" to { it.copy(smallHeader = !it.smallHeader) }, "playlist" to { it.copy(showPlaylistInInfo = !it.showPlaylistInInfo) }, "names" to { it.copy(showChannelNames = !it.showChannelNames) },
        "detailed" to { it.copy(detailedGuideRows = !it.detailedGuideRows) }, "lines" to { it.copy(twoLineChannelNames = !it.twoLineChannelNames) },
        "numbers" to { it.copy(showChannelNumbers = !it.showChannelNumbers) }, "logos" to { it.copy(showChannelLogos = !it.showChannelLogos) }
    ) + listOf(
        GuideInfoPart.CHANNEL, GuideInfoPart.TAGS, GuideInfoPart.TITLE, GuideInfoPart.TIME, GuideInfoPart.LEFT, GuideInfoPart.CATEGORY, GuideInfoPart.PROGRESS, GuideInfoPart.DESCRIPTION, BarPart.POSTER
    ).associateWith { part -> { s: LiveTvSettings -> s.copy(guideInfoHidden = BarPart.toggled(s.guideInfoHidden, part)) } }) { s, m -> GuidePreview(s, false, m) }

    @Test @Config(qualifiers = Screens.PHONE) fun `live TV on a phone`() = eachChanges("live", true, LiveTvSettings(), guide) { s, m -> GuidePreview(s, true, m) }

    private val player = mapOf<String, (PlayerSettings) -> PlayerSettings>(
        "loading" to { it.copy(loadingOverlayEnabled = !it.loadingOverlayEnabled) }, "status" to { it.copy(showPlayerLoadingStatus = !it.showPlayerLoadingStatus) },
        "pause" to { it.copy(pauseOverlayEnabled = !it.pauseOverlayEnabled) }, "clock" to { it.copy(osdClockEnabled = !it.osdClockEnabled) },
        "size" to { it.copy(subtitleStyle = it.subtitleStyle.copy(size = 180)) }, "offset" to { it.copy(subtitleStyle = it.subtitleStyle.copy(verticalOffset = 30)) },
        "hdr" to { it.copy(subtitleStyle = it.subtitleStyle.copy(hdrStyleEnabled = true)) }
    )
    private val hdr = PlayerSettings().let { it.copy(subtitleStyle = it.subtitleStyle.copy(hdrStyleEnabled = true)) }
    private val dims = mapOf<String, (PlayerSettings) -> PlayerSettings>(
        "dim" to { it.copy(subtitleStyle = it.subtitleStyle.copy(hdrDimPlayerControls = true)) }, "brightness" to { it.copy(subtitleStyle = it.subtitleStyle.copy(hdrBrightness = 10)) }
    )

    @Test fun `player on a TV`() = eachChanges("player", false, PlayerSettings(), player) { s, m -> PlayerPreview(s, false, m) }
    @Test fun `HDR on a TV`() = eachChanges("player hdr", false, hdr, dims) { s, m -> PlayerPreview(s, false, m) }
    @Test @Config(qualifiers = Screens.PHONE) fun `player on a phone`() = eachChanges("player", true, PlayerSettings(), player) { s, m -> PlayerPreview(s, true, m) }

    private val screensaver = mapOf<String, (AmbientModeSettings) -> AmbientModeSettings>(
        "on" to { it.copy(enabled = !it.enabled) }, "music" to { it.copy(showDuringMusic = !it.showDuringMusic) }, "after" to { it.copy(timeoutMinutes = 15) },
        "sleep" to { it.copy(allowTvSleep = !it.allowTvSleep) }, "pace" to { it.copy(slideHoldSeconds = 60) }, "photos" to { it.copy(usePhotos = !it.usePhotos) }
    )

    @Test fun `screensaver on a TV`() = eachChanges("screensaver", false, AmbientModeSettings(slideHoldSeconds = 180), screensaver) { s, m -> ScreensaverPreview(s, false, m) }
    @Test @Config(qualifiers = Screens.PHONE) fun `screensaver on a phone`() = eachChanges("screensaver", true, AmbientModeSettings(slideHoldSeconds = 180), screensaver) { s, m -> ScreensaverPreview(s, true, m) }

    private val sidebar = mapOf<String, (Triple<LayoutSettingsUiState, ThemeSettingsUiState, LiveTvSettings>) -> Triple<LayoutSettingsUiState, ThemeSettingsUiState, LiveTvSettings>>(
        "style" to { it.copy(first = it.first.copy(modernSidebarEnabled = !it.first.modernSidebarEnabled)) }, "theme" to { it.copy(second = it.second.copy(ownSkins = mapOf(SkinPiece.SIDEBAR to AppSkin.MATERIAL))) },
        "hide" to { it.copy(first = it.first.copy(sidebarCollapsedByDefault = !it.first.sidebarCollapsedByDefault)) }, "lines" to { it.copy(third = it.third.copy(sideMenuLine = !it.third.sideMenuLine)) }
    )

    @Test fun `sidebar on a TV`() = eachChanges("sidebar", false, Triple(layout, ThemeSettingsUiState(), LiveTvSettings()), sidebar) { (l, t, s), m -> SidebarPreview("Classic", l, t, s, m) }

    @Test fun `settings on a TV`() = eachChanges("settings", false, ThemeSettingsUiState(), mapOf(
        "zen" to { it.copy(settingsUiStyle = SettingsUiStyle.ZEN) }, "horizon" to { it.copy(settingsUiStyle = SettingsUiStyle.HORIZON) }
    )) { s, m -> SettingsPreview(s, false, m) }

    @Test fun `quick settings on a TV`() = eachChanges("quick settings", false, ThemeSettingsUiState(), mapOf(
        "theme" to { it.copy(ownSkins = mapOf(SkinPiece.QUICK_SETTINGS to AppSkin.MATERIAL)) }
    )) { s, m -> QuickSettingsPreview(s, m) }

    /** The value of a row that steps through its choices stays where it is, however long the next one's name. */
    @Test @Config(qualifiers = Screens.PHONE) fun `a value on a phone stays in its place`() {
        MobileMode.touchscreen = true
        var live by mutableStateOf(LiveTvSettings())
        compose.setContent { NuvioTheme { Column { LookLiveTv(live) { change -> live = change(live) } } } }
        val places = GuideBackdrops.all.map { (key, name) ->
            compose.runOnUiThread { live = live.copy(guideBackdrop = key) }
            settle(300)
            compose.onNodeWithText(compose.activity.getString(name), useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        }
        assertEquals(1, places.distinct().size)
    }

    @Test @Config(qualifiers = Screens.PHONE) fun `subtitle appearance on a phone`() {
        MobileMode.touchscreen = true
        compose.setContent { NuvioTheme { SubtitleAppearanceDialog(PlayerSettings().subtitleStyle, {}, {}) } }
        settle(1_500)
        compose.picture("subtitle appearance phone")
        compose.assertTapsFit()
        val preview = compose.onNodeWithText("Every story begins with a little curiosity.", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("the preview is as wide as the dialog", preview.size.width > 240 * preview.layoutInfo.density.density)
    }

    @Test @Config(qualifiers = Screens.PHONE) fun `LAUNCHER in the preview has the icon's color, or is white`() {
        MobileMode.touchscreen = true
        var icon by mutableStateOf(AppIconSettingsState(launcherFollowsColour = true))
        compose.setContent { NuvioTheme { IconPreview(icon, true, Modifier.fillMaxWidth()) } }
        val empty = pixels()
        compose.waitUntil(20_000) { settle(50); pixels().let { now -> now.indices.count { now[it] != empty[it] } > 3_000 } } // The logo loads in the background
        settle(3_500)
        compose.picture("icon color")
        val coloured = pixels()
        icon = icon.copy(launcherFollowsColour = false)
        settle(4_000)
        compose.picture("icon white")
        assertFalse(coloured.contentEquals(pixels()))
    }

    @Test fun `the logo's LAUNCHER follows its setting at once`() {
        asTelevision()
        var shown: Boolean? = null
        compose.setContent { AppIconSplash.changes.let { shown = AppIconSplash.launcherFollowsColour(LocalContext.current) } }
        compose.waitForIdle()
        assertEquals(true, shown)
        val manager = AppIconManager(compose.activity)
        manager.setLauncherFollowsColour(false)
        settle(100)
        assertEquals(false, shown)
    }
}
