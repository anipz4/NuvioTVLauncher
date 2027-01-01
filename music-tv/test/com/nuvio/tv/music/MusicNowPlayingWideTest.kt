package com.nuvio.tv.music

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithTag
import com.nuvio.tv.R
import androidx.compose.ui.test.assertIsDisplayed
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ArtistPage
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.LocalWindowInfo
import android.util.LruCache
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.allowHardware
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.radio.RadioLibrary
import com.nuvio.tv.radio.RadioSongLike
import com.nuvio.tv.radio.RadioStation
import com.nuvio.tv.radio.prepareRadio
import com.nuvio.tv.ui.screens.home.LayoutTestApp
import com.nuvio.tv.ui.testing.TabletPill
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.testing.Edge
import com.nuvio.tv.ui.testing.assertNothingCutOff
import com.nuvio.tv.ui.testing.assertSameEdge
import com.nuvio.tv.ui.testing.assertTapsFit
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.youtube.AccountScope
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import kotlinx.coroutines.flow.flowOf

/** Now Playing on a TV, laid out as on a tablet on its side: the cover with the song and the lyrics side by side, the seek bar and the buttons under both. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = LayoutTestApp::class)
class MusicNowPlayingWideTest {
    @get:Rule(order = 1) val compose = createComposeRule()
    @get:Rule(order = 0) val screen = TabletPill()

    private val remote = object : InputModeManager {
        override val inputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = true
    }
    private val long = "Flower In A Hurricane [From GTAVI: Original Score] (feat. Everyone Who Was There)"
    private var shown by mutableStateOf(true)
    private var windowFocused by mutableStateOf(true)
    private val window = object : WindowInfo { override val isWindowFocused get() = windowFocused }
    private val panels = NowPlayingPanels()

    private val art by lazy {
        val file = File.createTempFile("art", ".png")
        val picture = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        Canvas(picture).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 600f, 600f, 0xFF6A357A.toInt(), 0xFFE0903A.toInt(), Shader.TileMode.CLAMP) })
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 90, it) }
        "file://${file.path}"
    }
    private fun song(i: Int) = Song(
        "v$i", if (i % 3 == 0) long else "Let It Happen $i", if (i % 3 == 0) "Justice, Tame Impala, SZA, and a Whole Orchestra" else "Tame Impala", art,
        durationText = "7:4$i", albumId = "MPRE$i", albumName = "Currents"
    )

    @Before fun openMusic() {
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext<android.content.Context>()).allowHardware(false).coroutineContext(Dispatchers.Main.immediate).build())
        val opening = CoroutineScope(Dispatchers.Main).launch { MusicRuntime.attach(1, AccountScope.MUSIC) {} }
        repeat(100) { if (opening.isActive) { Thread.sleep(20); ShadowLooper.idleMainLooper() } }
        assertTrue(opening.isCompleted)
        prepareRadio(ApplicationProvider.getApplicationContext())
        mockkObject(MusicLyricsRepository, YtMusicRepository)
        coEvery { YtMusicRepository.resolveVideo(any()) } answers { song(2) } // Not asked online: a late answer took Music Video away again
        every { MusicLyricsRepository.search(any()) } returns flowOf(MusicLyricsRepository.Search(listOf(MusicLyricsRepository.Lyrics("LRCLIB", List(30) { LyricLine(it * 4000L, if (it % 4 == 1) "All this running around, I can't fight it much longer, something's trying to get out" else "It's always around me, all this noise $it") }),
            MusicLyricsRepository.Lyrics("NetEase Cloud Music", List(30) { LyricLine(it * 4000L + 500, "Another source has this line as number $it") })), done = true))
    }

    @After fun closeMusic() {
        shown = false // It leaves the page before Music closes
        settle()
        MusicRuntime.current?.close(ApplicationProvider.getApplicationContext())
        unmockkAll()
    }

    private fun settle() = repeat(8) { compose.mainClock.advanceTimeBy(100); Thread.sleep(5); compose.waitForIdle() }

    private fun open(song: Song, change: MusicPlayerStore.State.() -> MusicPlayerStore.State = { this }) {
        val state = MusicPlayerStore.State(
            song = song, queue = listOf(song) + (4..14).map(::song), index = 0, isPlaying = true, positionMs = 22_000, durationMs = 225_000,
            videoAvailable = true, videoSong = song(2)
        ).change()
        val field = MusicPlayerStore::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        fun play() { (field.get(MusicPlayer) as MutableStateFlow<MusicPlayerStore.State>).value = state }
        play()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(AppTheme.OCEAN) { if (shown) MusicTextTheme { CompositionLocalProvider(LocalInputModeManager provides remote, LocalWindowInfo provides window) {
                MusicNowPlayingScreen(panels, {}, {}, null, { _, _ -> }, {}, {})
            } } }
        }
        settle()
        play() // The video looked up for it is there now
        settle()
    }

    private fun place(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot()
    private fun light(name: String) { compose.onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.RequestFocus); settle() }

    /** Presses the remote's [way] and checks that [name] is highlighted then. */
    private fun go(way: Key, name: String) {
        compose.onNode(isFocused()).performKeyInput { pressKey(way) }
        settle()
        val lit = compose.onNode(isFocused()).fetchSemanticsNode().config
        val names = lit.getOrElseNullable(SemanticsProperties.ContentDescription) { null }.orEmpty() + lit.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().map { it.text }
        assertTrue("$way should reach $name, not $names", name in names)
    }

    @Test fun `on a TV`() {
        asTelevision()
        open(song(1))
        screen.picture(compose, "tv player")
        val bar = compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot()
        assertTrue("The seek bar runs under the lyrics too", bar.right > place("Info").right)
        val name = place("Let It Happen 1")
        assertTrue("The song is over the seek bar, as wide as the page", name.right > place("Lyrics").right && name.bottom < bar.top)
        compose.assertSameEdge(Edge.START, NOW_PLAYING_COVER, "Let It Happen 1")
        fiveLines()
        light("Like")
        screen.picture(compose, "tv player like")
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `on a TV, a long name that can't be played`() {
        asTelevision()
        open(song(3)) { copy(isPlaying = false, error = "This track can't be played right now. Check your connection and try again.") }
        screen.picture(compose, "tv long name")
        fiveLines()
        compose.assertNothingCutOff { settle() }
    }

    /** All five lines around the one being sung (the sixth) have room between the tabs and the seek bar. */
    private fun fiveLines() {
        val top = place("Lyrics").bottom
        val bottom = compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot().top
        listOf("It's always around me, all this noise 3", "It's always around me, all this noise 4", "All this running around", "It's always around me, all this noise 6", "It's always around me, all this noise 7").forEach {
            val line = compose.onNodeWithText(it, substring = true).getUnclippedBoundsInRoot()
            assertTrue("$it is at $line, between $top and $bottom", line.top >= top - 1.dp && line.bottom <= bottom + 1.dp)
        }
    }

    /** The source is a caption of the lyrics: in line with them, right under the last line that shows, and over the seek bar. */
    private fun caption(last: String) {
        val source = place("Lyrics: LRCLIB")
        val line = compose.onNodeWithText(last, substring = true).getUnclippedBoundsInRoot()
        assertTrue("The source is at $source, the last line at $line", source.top >= line.bottom && source.top <= line.bottom + 12.dp && kotlin.math.abs((source.left + LINK_ROOM - line.left).value) < 1.5f)
        assertTrue(source.bottom <= compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot().top)
    }

    @Test fun `the lyrics' source is right under the last line, a short one, a long one and the song's last`() {
        asTelevision()
        open(song(1))
        caption("noise 7")
        val field = MusicPlayerStore::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val playing = field.get(MusicPlayer) as MutableStateFlow<MusicPlayerStore.State>
        fun at(line: Int) { playing.value = playing.value.copy(positionMs = line * 4000L + 2000); settle() }
        val source = place("Lyrics: LRCLIB")
        // The cover ends 14 dp over the song's name, and the lyrics with it, whichever lines show.
        fun endsWithCover(line: String) = compose.onAllNodesWithText(line, substring = true).fetchSemanticsNodes().maxOf { it.positionInRoot.y + it.size.height }
            .let { assertEquals("$line ends with the cover", cover().bottom, it, 4f) }
        endsWithCover("noise 7")
        at(7)
        screen.picture(compose, "tv source long line")
        endsWithCover("All this running around")
        assertEquals("The source stays in its place", source, place("Lyrics: LRCLIB"))
        compose.assertNothingCutOff { settle() }
        at(28)
        screen.picture(compose, "tv source end")
        endsWithCover("All this running around")
    }

    @Test fun `lyrics without times have their source under them`() {
        asTelevision()
        every { MusicLyricsRepository.search(any()) } returns flowOf(MusicLyricsRepository.Search(listOf(MusicLyricsRepository.Lyrics("LRCLIB", List(30) { LyricLine(0L, "Plain line $it") }), MusicLyricsRepository.Lyrics("Genius", List(3) { LyricLine(0L, "Other $it") })), done = true))
        open(song(1))
        screen.picture(compose, "tv source untimed")
        assertTrue(place("Lyrics: LRCLIB").bottom <= compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot().top)
        compose.assertNothingCutOff { settle() }
        // The remote scrolls through them all, and then goes on to the source.
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "Lyrics: LRCLIB")
        press(Key.DirectionUp)
        screen.picture(compose, "tv untimed lit")
        compose.onNodeWithText("Plain line 29").assertDoesNotExist()
        press(Key.DirectionDown)
        screen.picture(compose, "tv untimed scrolled")
        repeat(15) { if (compose.onAllNodesWithText("Plain line 29").fetchSemanticsNodes().isEmpty()) press(Key.DirectionDown) }
        repeat(2) { if (sourceIsLit()) return@repeat; press(Key.DirectionDown) }
        screen.picture(compose, "tv untimed end")
        assertTrue(place("Plain line 29").bottom <= place("Lyrics: LRCLIB").top)
        assertTrue("Down at their end reaches the source", sourceIsLit())
        fun onTab() = compose.onNode(isFocused()).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().any { it.text == "Lyrics" }
        repeat(20) { if (!onTab()) press(Key.DirectionUp) }
        compose.onNodeWithText("Plain line 0").assertExists()
        assertTrue("Up at their top reaches the tab", onTab())
        go(Key.DirectionRight, "Queue")
    }

    private fun sourceIsLit() = compose.onNode(isFocused()).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().any { it.text == "Lyrics: LRCLIB" }
    private fun press(way: Key) { compose.onNode(isFocused()).performKeyInput { pressKey(way) }; settle() }
    private fun playing(): MutableStateFlow<MusicPlayerStore.State> {
        @Suppress("UNCHECKED_CAST")
        return MusicPlayerStore::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(MusicPlayer) as MutableStateFlow<MusicPlayerStore.State>
    }

    @Test fun `in the clean view the remote scrolls lyrics without times too`() {
        asTelevision()
        every { MusicLyricsRepository.search(any()) } returns flowOf(MusicLyricsRepository.Search(listOf(MusicLyricsRepository.Lyrics("LRCLIB", List(30) { LyricLine(0L, "Plain line $it") })), done = true))
        open(song(1))
        panels.lyricsExpanded = true
        settle(); settle()
        compose.onNodeWithContentDescription("Seek bar").assertIsFocused()
        press(Key.DirectionUp)
        repeat(3) { press(Key.DirectionDown) }
        screen.picture(compose, "tv clean untimed")
        compose.onNodeWithText("Plain line 0").assertDoesNotExist()
        repeat(15) { press(Key.DirectionDown) }
        compose.onNodeWithContentDescription("Seek bar").assertIsFocused()
    }

    @Test fun `the seek bar stays in its place as the time counts up`() {
        asTelevision()
        open(song(1)) { copy(durationMs = 725_000) }
        fun bar(at: Long) = playing().let { it.value = it.value.copy(positionMs = at); settle(); compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot() }
        val start = bar(0)
        listOf(8_000L, 71_000L, 131_000L, 600_000L, 671_000L, 700_000L).forEach { assertEquals("At $it", start, bar(it)) }
    }

    @Test fun `the queue shows whole songs only, and holding Down goes to Add Songs`() {
        asTelevision()
        open(song(1))
        compose.onNodeWithText("Queue").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val add = compose.onNodeWithText("Add Songs").fetchSemanticsNode().boundsInRoot
        fun whole() = (4..14).flatMap { i -> compose.onAllNodesWithText("7:4$i").let { all -> all.fetchSemanticsNodes().filter { it.boundsInRoot.height > 0f } } }
            .also { rows -> rows.forEach { assertTrue("A song at ${it.boundsInRoot}, over $add", it.boundsInRoot.height >= it.size.height - 1 && it.boundsInRoot.bottom <= add.top) } }.size
        val fit = whole()
        compose.onNodeWithText("Let It Happen 4").performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        screen.picture(compose, "tv queue top")
        repeat(3) { press(Key.DirectionDown) }
        screen.picture(compose, "tv queue middle")
        assertEquals(fit, whole())
        compose.onNode(isFocused()).performKeyInput { keyDown(Key.DirectionDown); advanceEventTime(1_500) }
        settle()
        compose.onNode(isFocused()).performKeyInput { keyUp(Key.DirectionDown) }
        settle()
        compose.onNode(isFocused()).assert(hasText("Add Songs"))
        press(Key.DirectionDown)
        compose.onNodeWithContentDescription("Seek bar").assertIsFocused()
    }

    @Test fun `picking the song that is on opens Now Playing and leaves it playing`() {
        asTelevision()
        playing().value = MusicPlayerStore.State(song = song(1), queue = listOf(song(1)), index = 0, isBuffering = true, positionMs = 22_000)
        val picked = mutableListOf<Int>()
        compose.setContent { NuvioTheme { MusicTextTheme { androidx.compose.foundation.layout.Column {
            for (i in 1..2) MusicTrackRow(song(i), i, i == 1, i == 1, { picked += i })
        } } } }
        MusicLaunch.nowPlaying.value = false
        compose.onNodeWithText("Let It Happen 2").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(2), picked)
        assertTrue(!MusicLaunch.nowPlaying.value)
        compose.onNodeWithText("Let It Happen 1").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(2), picked)
        assertTrue(MusicLaunch.nowPlaying.value)
        assertEquals(22_000L, MusicPlayer.state.value.positionMs)
        MusicLaunch.nowPlaying.value = false
        playing().value = playing().value.copy(isBuffering = false, error = "It failed")
        assertTrue("One that failed starts again", !MusicLaunch.openIfOn("v1"))
    }

    @Test fun `your picture opens the settings, which have the account`() {
        asTelevision()
        var open by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { MusicTextTheme { CompositionLocalProvider(LocalInputModeManager provides remote) {
            MusicTopNavigation(
                MusicTab.HOME, {}, MusicPlayerStore.State(song = song(3), isPlaying = true), art, false, {}, {}, { open = true }, {}, {}, androidx.compose.runtime.remember { MusicBarButtons() },
                androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() },
                settings = if (open) { { bar -> MusicSettingsScreen(bar, { open = false }, {}) { MusicAccountRow("Someone") {} } } } else null
            )
        } } } }
        settle()
        light("Listening Party")
        go(Key.DirectionRight, "Music Settings")
        screen.picture(compose, "tv bar picture")
        compose.onNode(isFocused()).performSemanticsAction(SemanticsActions.OnClick)
        settle(); settle()
        compose.onNodeWithText("Someone").assertExists()
    }

    @Test fun `on a TV, another source for the lyrics`() {
        asTelevision()
        open(song(1))
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "Lyrics: LRCLIB")
        screen.picture(compose, "tv lyrics source")
        compose.onNode(isFocused()).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(300)
        screen.picture(compose, "tv lyrics source changing")
        settle()
        compose.onNodeWithText("Lyrics: NetEase Cloud Music").assertIsFocused()
        compose.onNodeWithText("Another source has this line as number 5").assertExists()
        compose.onNodeWithText("all this noise 4", substring = true).assertDoesNotExist()
    }

    @Test fun `the clean view has the cover, the song, its lyrics and the seek bar`() {
        asTelevision()
        open(song(3))
        light("Clean View")
        screen.picture(compose, "tv clean view button")
        compose.onNode(isFocused()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        screen.picture(compose, "tv clean view")
        // Five lines from the cover's top to its bottom, also at the song's start and end.
        for (line in listOf(4, 7, 0, 29)) {
            playing().value = playing().value.copy(positionMs = line * 4000L + 2000)
            settle()
            val lines = (compose.onAllNodesWithText("noise", substring = true).fetchSemanticsNodes() + compose.onAllNodesWithText("running around", substring = true).fetchSemanticsNodes()).filter { it.boundsInRoot.height > 0f }
            assertEquals("line $line", cover().top, lines.minOf { it.boundsInRoot.top }, 5f)
            assertEquals("line $line", cover().bottom, lines.maxOf { it.boundsInRoot.bottom }, 5f)
            if (line == 0) screen.picture(compose, "tv clean view start")
        }
        compose.onNodeWithContentDescription("Seek bar").assertIsFocused()
        listOf("Pause", "Like", "Clean View").forEach { compose.onNodeWithContentDescription(it).assertDoesNotExist() }
        listOf("Lyrics", "Queue").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText(long).assertExists()
        compose.onNodeWithText("Justice", substring = true).assertExists()
        compose.assertNothingCutOff { settle() }
        panels.lyricsExpanded = false // Back
        settle()
        compose.onNodeWithContentDescription("Clean View").assertIsFocused()
    }

    /** The cover, by its own size and place. */
    private fun cover() = compose.onNodeWithTag(NOW_PLAYING_COVER).fetchSemanticsNode().boundsInRoot

    @Suppress("UNCHECKED_CAST")
    private fun party(state: MusicPartyState) {
        val field = MusicPartyManagerStore::class.java.getDeclaredField("_state").apply { isAccessible = true }
        (field.get(MusicPartyManager) as MutableStateFlow<MusicPartyState>).value = state
        settle()
    }

    private fun partyOnScreen(name: String, touch: Boolean = false) {
        fun fits() = if (touch) compose.assertTapsFit() else compose.assertNothingCutOff { settle() }
        val running = MusicPartyState(true, "http://192.168.68.66:43009/party/3968addfdd/", guests = listOf("Theo", "Mia", "Maximilian Alexander"))
        MusicPartyManager.clearAdditions()
        party(running)
        open(song(3))
        listOf("v3" to "John", "v4" to "Theo", "v5" to "Mia", "v6" to "Maximilian Alexander", "v7" to "Mia").forEach { (id, who) -> MusicPartyManager.recordAddition(id, who, "g") }
        settle()
        screen.picture(compose, "party $name")
        val party = text(R.string.music_sidebar_party)
        compose.onNodeWithText(party).assertExists()
        compose.onNodeWithText(text(R.string.iptv_od_queue)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.music_party_qr)).assertIsDisplayed()
        listOf("John", "Theo").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertEquals("four songs", (1..4).toList(), (1..12).filter { n -> compose.onAllNodesWithText("$n").fetchSemanticsNodes().any { it.boundsInRoot.height > 0f } })
        val code = text(R.string.music_party_qr)
        compose.assertSameEdge(Edge.TOP, NOW_PLAYING_COVER, party)
        compose.assertSameEdge(Edge.TOP, "Let It Happen 4", code)
        compose.assertSameEdge(Edge.BOTTOM, NOW_PLAYING_COVER, "Let It Happen 7", text(R.string.music_party_everyone))
        compose.assertSameEdge(Edge.END, code, text(R.string.music_settings_screen_title))
        fits()
        if (!touch) light(text(R.string.music_party_options))
        screen.picture(compose, "party $name options button")
        compose.onNodeWithContentDescription(text(R.string.music_party_options)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        screen.picture(compose, "party $name options")
        compose.onNodeWithText(text(R.string.tv_link_party_open)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertTrue(MusicPartyManager.isLocked)
        compose.onNodeWithText(text(R.string.music_party_clear_up_next)).assertExists()
        compose.onNodeWithText(text(R.string.music_party_end)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNodeWithText(party).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.iptv_od_queue)).assertExists()
        party(running)
        compose.onNodeWithText(party).assertExists() // It starts while the page is open
        panels.lyricsExpanded = true
        settle()
        screen.picture(compose, "party $name clean view")
        compose.onNodeWithContentDescription(text(R.string.music_party_qr)).assertIsDisplayed()
        if (!touch) fits() // A finger anywhere leaves it, and nothing else takes a tap.
        panels.lyricsExpanded = false
        settle()
        playing().value = MusicPlayerStore.State()
        settle()
        screen.picture(compose, "party $name waiting")
        compose.onNodeWithContentDescription(text(R.string.music_party_qr)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.music_party_waiting_first), substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.music_p2_lyrics)).assertDoesNotExist()
        fits()
    }

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

    @Test fun `a party takes the queue's place`() { asTelevision(); partyOnScreen("tv") }
    @Test @Config(qualifiers = "+de") fun `a party in German`() { asTelevision(); partyOnScreen("tv german") }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun `a party on a tablet on its side`() { screen.touch(); partyOnScreen("tablet", touch = true) }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun `a party on a phone on its side`() {
        screen.touch()
        party(MusicPartyState(true, "http://192.168.68.66:43009/party/3968addfdd/"))
        open(song(3))
        MusicPartyManager.recordAddition("v4", "Theo", "g")
        settle()
        // performScrollTo waits for a clock that stands still here.
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 5_000f) }
        settle()
        screen.picture(compose, "party phone sideways")
        compose.onNodeWithContentDescription(text(R.string.music_party_qr)).assertIsDisplayed()
        compose.assertTapsFit()
    }

    @Test fun `a menu that closes leaves the highlight on its button`() {
        asTelevision()
        open(song(1))
        compose.onNodeWithContentDescription("Pause").assertIsFocused()
        light("Music Settings")
        windowFocused = false
        settle()
        windowFocused = true
        settle()
        compose.onNodeWithContentDescription("Music Settings").assertIsFocused()
    }

    /** The artist's page is known already: nothing is asked online. */
    private fun knowArtist(name: String) {
        @Suppress("UNCHECKED_CAST")
        val pages = Class.forName("com.nuvio.tv.music.MusicNowPlayingInfoKt").getDeclaredField("artistPages").apply { isAccessible = true }.get(null) as LruCache<String, ArtistPage>
        val releases = (1..9).map { ShelfItem(if (it == 2) long else "Release $it", "Album • 20${10 + it}", art, null, "MPRE$it") }
        pages.put(name, ArtistPage(emptyList(), null, listOf(HomeShelf("Albums", releases)), art, name, "The band formed in Perth in 2007 and has since become the project of one person who writes, records and produces everything alone. ".repeat(4), monthlyListenerCount = "21.4M monthly listeners"))
    }

    private fun info(name: String) {
        compose.onNodeWithText("Info").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        screen.picture(compose, name)
        // All of it is there at once.
        val bar = compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot()
        val release = compose.onAllNodesWithText("2013", substring = true)[0].getUnclippedBoundsInRoot()
        assertTrue("A release's year is at $release, above $bar", release.bottom <= bar.top && release.bottom - release.top > 8.dp)
    }

    @Test fun `on a TV, all of Info at once`() {
        asTelevision()
        knowArtist("Tame Impala")
        open(song(1))
        info("tv info known")
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "ABOUT THE ARTIST")
        screen.picture(compose, "tv info artist")
        compose.onNodeWithText("More Info", useUnmergedTree = true).assertExists()
        listOf("21.4M monthly listeners", "Tame Impala", "Currents").forEach { text ->
            compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(laid)
                assertTrue("$text is cut", laid.none { it.hasVisualOverflow })
            }
        }
        go(Key.DirectionRight, "ALBUM")
        screen.picture(compose, "tv info album")
        go(Key.DirectionDown, "Release 3")
        screen.picture(compose, "tv info release")
        go(Key.DirectionDown, "Seek bar")
        go(Key.DirectionDown, "Pause")
        repeat(2) { compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }; settle() }
        go(Key.DirectionRight, "Like")
        repeat(4) { compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }; settle() }
        go(Key.DirectionRight, "Music Video")
        go(Key.DirectionUp, "Seek bar")
        compose.assertNothingCutOff { settle() }
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun `on a tablet on its side, Info and the clean view`() {
        screen.touch()
        knowArtist("Tame Impala")
        open(song(1))
        info("tablet info")
        compose.assertTapsFit()
        panels.lyricsExpanded = true
        settle()
        screen.picture(compose, "tablet clean view")
    }

    /** Holds the remote's OK until the menu of a hold would open, and lets go. */
    private fun holdOk() {
        val lit = compose.onNode(isFocused())
        lit.performKeyInput { keyDown(Key.DirectionCenter) }
        repeat(10) { compose.mainClock.advanceTimeBy(100); Thread.sleep(5); compose.waitForIdle() }
        compose.onNode(isFocused()).performKeyInput { keyUp(Key.DirectionCenter) }
        settle()
    }

    private fun waiting() = MusicPlayer.state.value.upNext.map { it.videoId }

    @Test fun `holding OK on a song in the queue takes it out, and the highlight goes to the next one`() {
        asTelevision()
        open(song(1))
        compose.onNodeWithText("Queue").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "Add Songs")
        compose.onNodeWithText("Let It Happen 4").performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        holdOk()
        assertEquals((5..14).map { "v$it" }, waiting())
        assertEquals("The song that plays goes on", "v1", MusicPlayer.state.value.song?.videoId)
        compose.onNode(isFocused()).assert(hasText("Let It Happen 5"))
        screen.picture(compose, "tv queue removed")
        repeat(9) { holdOk() }
        assertEquals(listOf("v14"), waiting())
        holdOk()
        assertTrue(waiting().isEmpty())
        compose.onNode(isFocused()).assert(hasText("Add Songs"))
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `Add Songs under the queue has similar songs and a search, in the same place`() {
        asTelevision()
        mockkObject(MusicPlayer)
        coEvery { MusicPlayer.similarTo(any()) } returns Result.success((20..27).map(::song))
        open(song(1))
        compose.onNodeWithText("Queue").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val add = place("Add Songs")
        assertTrue("Add Songs is over the seek bar", add.bottom <= compose.onNodeWithContentDescription("Seek bar").getUnclippedBoundsInRoot().top)
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        repeat(12) { compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }; settle() }
        compose.onNodeWithText("Add Songs").performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        screen.picture(compose, "tv queue add songs button")
        compose.onNodeWithText("Add Songs").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        screen.picture(compose, "tv add songs")
        go(Key.DirectionDown, "Let It Happen 20")
        compose.onNode(isFocused()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals("v20", waiting().last())
        screen.picture(compose, "tv add songs added")
        compose.onNode(isFocused()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals("v14", waiting().last())
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `a song without lyrics opens on the queue, and has no Clean View`() {
        asTelevision()
        every { MusicLyricsRepository.search(any()) } returns flowOf(MusicLyricsRepository.Search(emptyList(), done = true))
        open(song(1))
        screen.picture(compose, "tv no lyrics")
        compose.onNodeWithText("Let It Happen 4").assertExists()
        compose.onNodeWithContentDescription("Clean View").assertIsNotEnabled()
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `on a TV, the queue`() {
        asTelevision()
        open(song(3))
        compose.onNodeWithText("Queue").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        light("Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "Add Songs")
        screen.picture(compose, "tv queue")
        go(Key.DirectionUp, "7:47") // The lowest song in view
        go(Key.DirectionUp, "7:46")
        compose.assertNothingCutOff { settle() }
        compose.onNodeWithText("Info").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        screen.picture(compose, "tv info")
        compose.assertNothingCutOff { settle() }
    }

    private val station = RadioStation(
        "1", "CFNY 102.1 \"The Edge\" Toronto, ON (MP3)", "https://a.invalid/stream", null, "Canada", "CA",
        listOf("commercial", "modern rock", "toronto"), "MP3", 128, "https://edge.invalid"
    )

    private fun openStation(onAir: String?) {
        RadioLibrary.recordPlayed(station)
        val song = station.toSong().copy(thumbnailUrl = art)
        RadioSongLike.noteOnAir(song.videoId, onAir ?: "")
        open(song.copy(artist = onAir ?: song.artist)) { copy(videoAvailable = false, videoSong = null) }
    }

    @Test fun `on a TV, a radio station has its own buttons and the song on air has others`() {
        asTelevision()
        openStation("Justice, Tame Impala, SZA, and a Whole Orchestra - $long")
        screen.picture(compose, "tv radio")
        // The two cards are in the middle of the cover's height: from 123 px down to 14 dp over the station's name. In px, as Music's parts differ in scale.
        val name = compose.onNodeWithText("CFNY 102.1 \"The Edge\" Toronto, ON").fetchSemanticsNode()
        val coverMiddle = (123f + name.boundsInRoot.top - with(name.layoutInfo.density) { 14.dp.toPx() }) / 2
        val cardsMiddle = listOf("Like", "Favorite").map { compose.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot.center.y }.average().toFloat()
        assertEquals("The cards' middle and the cover's", coverMiddle, cardsMiddle, 5f)
        compose.onNodeWithText("Info").assertDoesNotExist()
        compose.onNodeWithText("(MP3)", substring = true).assertDoesNotExist()
        compose.assertNothingCutOff { settle() }
        light("Pause")
        listOf("Previous", "Next", "Next").forEach { go(Key.DirectionRight, it) }
        go(Key.DirectionUp, "Favorite")
        screen.picture(compose, "tv radio favorite")
        go(Key.DirectionRight, "Collections")
        screen.picture(compose, "tv radio collections")
        go(Key.DirectionUp, "Playlist")
        screen.picture(compose, "tv radio playlist")
        go(Key.DirectionLeft, "Like")
        screen.picture(compose, "tv radio like")
        go(Key.DirectionDown, "Favorite")
        go(Key.DirectionDown, "Pause")
    }

    @Test fun `on a TV, an ad on the radio can't be liked, and takes the highlight to Pause`() {
        asTelevision()
        openStation("Tame Impala - Let It Happen")
        light("Like")
        RadioSongLike.noteOnAir(RadioStation.ID_PREFIX + "1", "Amazon - Uncharted - Amazon Promo")
        settle(); settle()
        compose.onNodeWithContentDescription("Like").assertDoesNotExist()
        compose.onNodeWithContentDescription("Pause").assertIsFocused()
        screen.picture(compose, "tv radio ad")
        go(Key.DirectionUp, "Favorite")
    }

    @Test fun `on a TV, a station that doesn't name its songs`() {
        asTelevision()
        openStation(null)
        screen.picture(compose, "tv radio no song")
        compose.onNodeWithContentDescription("Like").assertDoesNotExist()
        compose.assertNothingCutOff { settle() }
    }

    @Test @Config(qualifiers = "w768dp-h432dp-land-television-xhdpi") fun `on a TV with everything drawn large, a radio station`() {
        asTelevision()
        openStation("Justice, Tame Impala, SZA, and a Whole Orchestra - $long")
        screen.picture(compose, "tv radio large")
        compose.assertNothingCutOff { settle() }
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun `on a tablet on its side, a radio station`() {
        screen.touch()
        openStation("Tame Impala - Let It Happen")
        screen.picture(compose, "tablet radio")
        compose.assertTapsFit()
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun `on a phone on its side, a radio station`() {
        screen.touch()
        openStation("Tame Impala - Let It Happen")
        screen.picture(compose, "phone side radio")
        light("Favorite") // Scrolls to it
        screen.picture(compose, "phone side radio cards")
    }

    @Test @Config(qualifiers = "w768dp-h432dp-land-television-xhdpi") fun `on a TV with everything drawn large`() {
        asTelevision()
        open(song(3))
        screen.picture(compose, "tv large")
        fiveLines()
        compose.assertNothingCutOff { settle() }
    }

    @Test fun `the heart is filled for a song liked on the YouTube account, and takes it out again`() {
        asTelevision()
        val account = MusicRuntime.current!!.musicAccountRepository
        val field = account.javaClass.getDeclaredField("_liked").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val liked = field.get(account) as MutableStateFlow<List<Song>>
        open(song(1))
        compose.onNodeWithContentDescription("Like").assertExists()
        liked.value = listOf(song(1), song(2))
        settle()
        compose.onNodeWithContentDescription("Liked").assertExists()
        light("Liked")
        screen.picture(compose, "tv player liked")
        compose.assertNothingCutOff { settle() }
        mockkObject(account)
        every { account.isSignedIn() } returns true
        MusicLikes.toggle(song(1).copy(localUri = "file:///downloaded"))
        settle()
        compose.onNodeWithContentDescription("Like").assertExists()
        assertEquals(listOf("v2"), liked.value.map { it.videoId })
        assertTrue("It is not liked here instead", MusicRuntime.current!!.musicLibrary.liked.value.isEmpty())
    }

    @Test fun `the remote reaches everything`() {
        asTelevision()
        open(song(1))
        light("Pause")
        listOf("Previous", "Next", "Like", "Playlist", "Shuffle", "Repeat", "Start Song Radio", "Music Video", "Music Video").forEach { go(Key.DirectionRight, it) }
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionDown, "Pause")
        go(Key.DirectionLeft, "Pause")
        go(Key.DirectionUp, "Seek bar")
        go(Key.DirectionUp, "Lyrics: LRCLIB")
        go(Key.DirectionRight, "Lyrics: LRCLIB")
        go(Key.DirectionUp, "Lyrics")
        go(Key.DirectionDown, "Lyrics: LRCLIB")
        go(Key.DirectionLeft, "Tame Impala")
        go(Key.DirectionRight, "Lyrics: LRCLIB")
        go(Key.DirectionDown, "Seek bar")
        repeat(2) { compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }; settle() }
        listOf("Queue", "Info").forEach { go(Key.DirectionRight, it) }
        go(Key.DirectionDown, "Lyrics: LRCLIB")
        go(Key.DirectionUp, "Lyrics")
        go(Key.DirectionLeft, "Tame Impala")
        go(Key.DirectionDown, "Seek bar")
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun `on a tablet on its side`() {
        screen.touch()
        open(song(1))
        screen.picture(compose, "tablet wide player")
        compose.assertTapsFit()
    }
}
