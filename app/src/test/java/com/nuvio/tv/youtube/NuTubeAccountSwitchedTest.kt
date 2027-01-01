package com.nuvio.tv.youtube

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.livetv.ui.HomeCardSizeEntryPoint
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.EntryPointAccessors
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Another account, picked in the menu your picture opens, gets its own videos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = android.app.Application::class)
class NuTubeAccountSwitchedTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var viewModel: YouTubeViewModel
    private val accounts = MutableStateFlow(account(1))

    private fun account(id: Int) = YouTubeAccountState(
        signedIn = true, checked = true, accountName = "Me $id",
        accounts = listOf(1, 2).map { YtAccount(it, "Me $it", null, null, it == id) }
    )

    private fun row(title: String) = YtRow(title, List(6) { i ->
        YtItem(
            kind = YtKind.VIDEO, videoId = "$title$i", title = "$title $i", author = "A Channel", thumbnail = null, badge = "4:00", isLive = false,
            channelId = "UC$i", percentWatched = 0, source = mockk<MediaItem>(relaxed = true)
        )
    })

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        mockkObject(YouTubeAccountScopes)
        every { YouTubeAccountScopes.engine(any(), any<AccountScope>()) } returns mockk(relaxed = true) { every { signInService.isSigned } returns true }
        mockkStatic(EntryPointAccessors::class)
        val layout = mockk<LayoutPreferenceDataStore>(relaxed = true) {
            every { posterCardWidthDp } returns MutableStateFlow(126)
            every { continueWatchingCardStyle } returns MutableStateFlow(com.nuvio.tv.domain.model.ContinueWatchingCardStyle.CARD)
        }
        every { EntryPointAccessors.fromApplication(any(), HomeCardSizeEntryPoint::class.java) } returns mockk { every { layoutPreferences() } returns layout }
        viewModel = YouTubeViewModel(context, mockk(relaxed = true)).apply {
            feedRequested = true
            lastFeedLoadedAt = android.os.SystemClock.elapsedRealtime().coerceAtLeast(1)
        }
        viewModel._state.value = YtUiState(rows = listOf(row("Recommended")), signedIn = true, loading = false)
        val accountModel = mockk<YouTubeAccountViewModel>(relaxed = true) { every { state } returns accounts }
        val store = ViewModelStore()
        ViewModelStore::class.java.getMethod("put", String::class.java, ViewModel::class.java)
            .invoke(store, "androidx.lifecycle.ViewModelProvider.DefaultKey:" + YouTubeAccountViewModel::class.java.name, accountModel)
        val owner = object : ViewModelStoreOwner { override val viewModelStore = store }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { YouTubeScreen({}, { _, _, _ -> }, {}, viewModel) }
            }
        }
        settle()
    }

    @After fun tearDown() = unmockkAll()

    private fun settle(times: Int = 12) = repeat(times) { compose.mainClock.advanceTimeBy(100); Thread.sleep(10); compose.waitForIdle() }
    @Test fun `another account's videos are read anew`() {
        compose.onNodeWithText("Recommended 0").assertExists()
        accounts.value = account(2)
        settle()
        compose.onNodeWithText("Recommended 0").assertDoesNotExist()
    }

    @Test fun `the same account's videos stay`() {
        accounts.value = account(1).copy(accountName = "Renamed")
        settle()
        compose.onNodeWithText("Recommended 0").assertExists()
    }
}
