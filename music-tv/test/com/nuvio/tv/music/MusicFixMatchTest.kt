package com.nuvio.tv.music

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.mobile.MobileMode
import com.nuvio.tv.ui.components.NuvioActionButton
import com.nuvio.tv.ui.components.picture
import com.nuvio.tv.ui.testing.MenuPage
import com.nuvio.tv.ui.testing.Screens
import com.nuvio.tv.ui.testing.assertTapsFit
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.youtube.AccountScope
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Fix Song Match in a song's menu, and the list the right song is picked from. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = MusicScreenTestApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class MusicFixMatchTest {
    @get:Rule val compose = createComposeRule()
    private val page by lazy { MenuPage(compose) }
    protected open val name = "en"
    private val app get() = RuntimeEnvironment.getApplication()
    private val wrong = Song("coco", "Wheels on the Bus", "CoComelon", null, "2:31")
    private var fails = false

    @Before fun openMusic() {
        mockkObject(MusicSecurePreferencesStore.Companion)
        every { MusicSecurePreferencesStore.create(any(), any()) } answers { app.getSharedPreferences(secondArg(), Context.MODE_PRIVATE) }
        mockkObject(YtMusicRepository)
        coEvery { YtMusicRepository.search(any(), any()) } answers {
            if (fails) Result.failure(IllegalStateException("offline")) else Result.success(
                (if (secondArg<SearchFilter>() == SearchFilter.VIDEOS) listOf(Song("video", "The Wheels on the Bus and Many More Nursery Rhymes, Sing Along With Everyone", "Ms Rachel, Jules Hoffman, Songs for Littles and Friends", null, "1:02:15"))
                else listOf(Song("rachel", "Wheels on the Bus", "Ms Rachel", null, "2:20"), wrong, Song("simple", "Wheels on the Bus", "Super Simple Songs", null, "2:41")))
                    .map { SearchResult.Track(it) }
            )
        }
        val opening = CoroutineScope(Dispatchers.Main).launch { MusicRuntime.attach(1, AccountScope.MUSIC) { it.musicSpotify.app = app } }
        repeat(100) { if (opening.isActive) { Thread.sleep(20); ShadowLooper.idleMainLooper() } }
        assertTrue(opening.isCompleted)
        MusicLibrary.init(app)
        MusicSpotifyWebSession.init(app) // Not still opening when a test ends
        MusicHomePins.init(app)
    }

    @After fun closeMusic() {
        MusicRuntime.current?.close(app)
        unmockkAll()
    }

    private fun text(id: Int) = app.getString(id)
    private fun press(id: Int) {
        compose.onNodeWithText(text(id)).performSemanticsAction(SemanticsActions.OnClick)
        repeat(3) { page.settle() }
    }

    private fun show(menu: Boolean) {
        var open by mutableStateOf(false)
        page.show { MusicTextTheme { Box(Modifier.padding(40.dp)) {
            NuvioActionButton("Song", { open = true })
            if (open) { if (menu) MusicSongMenu(wrong, {}, { open = false }) else MusicFixMatch(wrong) { open = false } }
        } } }
    }

    @Test
    fun `the menu of a song in a playlist has it, and picking puts the right song there`() {
        val list = MusicLibrary.createPlaylist("Indie")
        MusicLibrary.addToPlaylist(list.id, wrong)
        show(menu = true)
        page.check("Song", "$name fix match menu")
        press(R.string.music_fix_match)
        compose.onNodeWithText("Ms Rachel").performSemanticsAction(SemanticsActions.OnClick)
        repeat(100) { if (MusicLibrary.playlists.value.single().songs.single().videoId != "rachel") { Thread.sleep(20); page.settle() } }
        assertEquals("Ms Rachel", MusicLibrary.playlists.value.single().songs.single().artist)
    }

    @Test
    fun `a song that is nowhere in the library doesn't have it`() {
        show(menu = true)
        page.check("Song", "$name fix match absent")
        compose.onNodeWithText(text(R.string.music_fix_match)).assertDoesNotExist()
    }

    @Test
    fun `the list, and its search`() {
        show(menu = false)
        page.check("Song", "$name fix match list")
        compose.onNodeWithText(text(R.string.music_fix_match_used), substring = true).assertExists()
        press(R.string.music_fix_match_search)
        compose.picture("$name fix match search")
        compose.onNodeWithText(text(R.string.music_fix_match_search)).assertDoesNotExist()
    }

    @Test
    fun `when YouTube Music can't be asked it says so, and tries again`() {
        fails = true
        show(menu = false)
        page.check("Song", "$name fix match failed")
        fails = false
        press(R.string.music_error_try_again)
        compose.onNodeWithText("Ms Rachel").assertExists()
    }

    @Test
    @Config(qualifiers = Screens.PHONE)
    fun `on a phone everything in the list can be tapped`() {
        MobileMode.touchscreen = true
        MobileMode.phoneDevice = true
        try {
            compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize()) { MusicTextTheme { MusicFixMatch(wrong) {} } } } }
            repeat(4) { page.settle() }
            compose.onNodeWithText("Ms Rachel").assertExists()
            compose.picture("$name phone fix match")
            compose.assertTapsFit()
            press(R.string.music_fix_match_search)
            compose.picture("$name phone fix match search") // Not assertTapsFit: it measures the text in the box, and the whole box takes the tap
        } finally {
            MobileMode.touchscreen = null
            MobileMode.phoneDevice = false
        }
    }
}

/** The same in a language with long names. */
@Config(sdk = [34], qualifiers = "de-w960dp-h540dp-land-television-xhdpi", application = MusicScreenTestApp::class)
class MusicFixMatchGermanTest : MusicFixMatchTest() {
    override val name = "de"
}
