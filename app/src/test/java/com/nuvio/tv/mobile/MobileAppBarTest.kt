package com.nuvio.tv.mobile

import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.DrawerItem
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.music.MusicBarButtons
import com.nuvio.tv.music.MusicPlayerStore
import com.nuvio.tv.music.MusicTab
import com.nuvio.tv.music.MusicTopNavigation
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.testing.TabletPill
import com.nuvio.tv.youtube.NuTubeBarPages
import com.nuvio.tv.youtube.NuTubeSearchState
import com.nuvio.tv.youtube.YtTab
import com.nuvio.tv.youtube.YtUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** nuTube's and Music's own pages in a phone's bar ([MobileAppBar]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h924dp-port-xhdpi", application = android.app.Application::class)
class MobileAppBarTest {
    @get:Rule(order = 1) val compose = createComposeRule()
    @get:Rule(order = 0) val touch = TabletPill(byFinger = true)

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int) = context.getString(id)

    @Before fun touchscreen() = touch.touch()
    @After fun clear() { MobileAppBar.app = null; MobileAppBar.under = null; MobileAppBar.wanted = null; MobileAppBar.set(context, true) }

    private fun settle() = repeat(14) { compose.mainClock.advanceTimeBy(100); Thread.sleep(20); compose.waitForIdle() }

    private fun whole(label: String) {
        val laidOut = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(laidOut)
        assertFalse("$label is cut off", laidOut.single().hasVisualOverflow)
        assertTrue("$label is broken inside a word", laidOut.single().lineCount <= label.split(' ', '-').size)
    }

    private var nuvio: String? = null

    private fun nuTube(name: String) {
        var state by mutableStateOf(YtUiState(tab = YtTab.HOME, signedIn = true))
        val search = NuTubeSearchState()
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
            NuTubeBarPages(state, search) { state = state.copy(tab = it) }
            MobileAppBar.app?.let { MobileAppPagesBar(it, onNuvio = { route -> nuvio = route }, onMore = {}, Modifier.align(Alignment.BottomCenter)) }
        } } }
        settle()
        touch.picture(compose, "appbar-nutube-$name")
        listOf(R.string.nutube_tab_home, R.string.nav_search, R.string.library_title, R.string.phone_app_menu).forEach { whole(text(it)) }
        compose.onNodeWithText(text(R.string.nutube_tab_home)).assertIsSelected()
        compose.onNodeWithText(text(R.string.nav_search)).performClick()
        assertTrue(search.expanded)
        search.collapse()
        compose.onNodeWithText(text(R.string.library_title)).performClick()
        settle()
        assertEquals(YtTab.LIBRARY, state.tab)
        compose.onNodeWithText(text(R.string.library_title)).assertIsSelected()
    }

    @Test fun `holding Home or Search opens Nuvio's own`() {
        nuTube("phone")
        listOf(R.string.nutube_tab_home to "home", R.string.nav_search to "search").forEach { (label, route) ->
            compose.onNodeWithText(text(label)).performTouchInput { down(center); advanceEventTime(900) }
            compose.mainClock.advanceTimeBy(900)
            compose.onNodeWithText(text(label)).performTouchInput { up() }
            settle()
            assertEquals(route, nuvio)
        }
        assertEquals("A hold doesn't also open the page", "library", MobileAppBar.app!!.pages.single { it.selected }.label.lowercase())
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-port-xhdpi")
    fun `in German on a small phone`() = nuTube("german")

    @Test
    @Config(qualifiers = "ru-w360dp-h640dp-port-xhdpi")
    fun `in Russian on a small phone`() = nuTube("russian")

    @Test
    @Config(qualifiers = "sw800dp-w800dp-h1280dp-port-xhdpi")
    fun `on a tablet held upright`() = nuTube("tablet")

    @Test
    fun `over an upright video the bar stays, and a page picked there opens once the video is left`() {
        var state by mutableStateOf(YtUiState(tab = YtTab.HOME, signedIn = true))
        var watching by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
            if (!watching) NuTubeBarPages(state, NuTubeSearchState()) { state = state.copy(tab = it) }
            (if (watching) MobileAppBar.overVideo { watching = false } else MobileAppBar.app)?.let { MobileAppPagesBar(it, onNuvio = {}, onMore = {}, Modifier.align(Alignment.BottomCenter)) }
        } } }
        settle()
        watching = true
        settle()
        compose.onNodeWithText(text(R.string.nutube_tab_home)).assertIsSelected()
        compose.onNodeWithText(text(R.string.library_title)).performClick()
        settle()
        assertFalse(watching)
        assertEquals(YtTab.LIBRARY, state.tab)
        assertEquals(null, MobileAppBar.wanted)
    }

    @Test
    fun `More has Nuvio's pages under its name`() {
        val pages = listOf("library" to R.string.nav_library, "search" to R.string.nav_search, "home" to R.string.nav_home, "discover" to R.string.nav_discover)
            .map { (route, label) -> DrawerItem(route, text(label), iconRes = R.raw.sidebar_library) }
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
            MobileMoreSheet(nuvioPagesInMore(pages), DrawerItem("settings", text(R.string.nav_settings), iconRes = R.raw.sidebar_settings), UserProfile(1, "Sam", "#1E88E5"), "music", {}, {}, title = text(R.string.app_name))
        } } }
        settle()
        touch.picture(compose, "appbar-more")
        whole(text(R.string.app_name))
        listOf(R.string.phone_nuvio_home, R.string.phone_nuvio_search, R.string.phone_nuvio_library).forEach { whole(text(it)) }
    }

    @Test
    fun `the three bars side by side`() {
        val nuvio = listOf(DrawerItem("home", text(R.string.nav_home), icon = Icons.Default.Home), DrawerItem("search", text(R.string.nav_search), iconRes = R.raw.sidebar_search),
            DrawerItem("youtube", "nuTube", iconRes = R.raw.sidebar_nutube), DrawerItem("music", "Music", icon = Icons.Default.LibraryMusic))
        var app by mutableStateOf<List<AppPages>>(emptyList())
        var step by mutableStateOf(0)
        var look by mutableStateOf(BarLook(BarStyle.STANDARD))
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { CompositionLocalProvider(LocalBarLook provides look) { Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background), Arrangement.spacedBy(NuvioTheme.spacing.xl)) {
            MobileBottomBar(nuvio, "home", moreSelected = false, onSelect = {}, onMore = {})
            when (step) {
                0 -> NuTubeBarPages(YtUiState(tab = YtTab.HOME, signedIn = true), NuTubeSearchState()) {}
                1 -> NuTubeBarPages(YtUiState(tab = YtTab.HOME, signedIn = true), NuTubeSearchState().apply { open() }) {}
                2 -> NuTubeBarPages(YtUiState(tab = YtTab.LIBRARY, signedIn = true), NuTubeSearchState()) {}
                3 -> com.nuvio.tv.music.MusicBarPages(MusicTab.HOME, searching = false) {}
                4 -> com.nuvio.tv.music.MusicBarPages(MusicTab.HOME, searching = true) {}
                5 -> com.nuvio.tv.music.MusicBarPages(MusicTab.LIBRARY, searching = false) {}
            }
            app.forEach { MobileAppPagesBar(it, onNuvio = {}, onMore = {}) }
        } } } }
        repeat(6) {
            settle()
            compose.runOnIdle { app = app + MobileAppBar.app!!; step++ }
        }
        settle()
        assertEquals(listOf("youtube", "youtube", "youtube", "music", "music", "music"), app.map { it.route })
        assertEquals(listOf(AppMark.CORNER, AppMark.LENS, AppMark.CARD), app[3].pages.mapNotNull { it.mark })
        BarStyle.entries.forEach { style ->
            compose.runOnIdle { look = BarLook(style) }
            settle()
            touch.picture(compose, "appbar-three-${style.key}")
        }
    }

    private fun music(name: String) {
        compose.mainClock.autoAdvance = false
        val search = NuTubeSearchState()
        var tab by mutableStateOf(MusicTab.HOME)
        val chip = mutableStateOf<com.nuvio.tv.music.LibChip?>(null)
        val opened = mutableListOf<String>()
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
            MusicTopNavigation(tab, { tab = it }, MusicPlayerStore.State(), null, false, {}, {}, { opened += "settings" }, { opened += "party" }, {}, MusicBarButtons(), FocusRequester(), search = search, onBack = {}.takeIf { search.expanded }, inBar = true, libraryChip = chip)
        } } }
        settle()
        touch.picture(compose, "appbar-music-top-$name")
        compose.onNodeWithText(text(R.string.music_nav_label)).assertDoesNotExist()
        listOf(R.string.music_tab_discover, R.string.music_tab_local, R.string.radio_nav_label).forEach { whole(text(it)) }
        compose.onNodeWithText(text(R.string.music_tab_discover)).performClick()
        settle()
        assertEquals(MusicTab.DISCOVER, tab)
        touch.picture(compose, "appbar-music-chip-$name")
        compose.onNodeWithContentDescription(text(R.string.music_settings_content_description)).performClick()
        settle()
        assertEquals("Your picture opens the settings", listOf("settings"), opened)
        compose.runOnIdle { tab = MusicTab.LIBRARY }
        settle()
        compose.onNodeWithText(text(R.string.music_section_playlists)).performClick()
        settle()
        assertEquals(com.nuvio.tv.music.LibChip.PLAYLISTS, chip.value)
        touch.picture(compose, "appbar-music-library-$name")
        compose.runOnIdle { search.open() } // Also over an album, where Back is in the line
        settle()
        touch.picture(compose, "appbar-music-search-$name")
        assertTrue(search.shown)
        compose.onNodeWithText(text(R.string.music_section_playlists)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.music_tab_search)).assertExists()
    }

    @Test fun `Music's top line has chips and your picture, no name`() = music("phone")

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-port-xhdpi")
    fun `Music's top line in German on a small phone`() = music("german")
}
