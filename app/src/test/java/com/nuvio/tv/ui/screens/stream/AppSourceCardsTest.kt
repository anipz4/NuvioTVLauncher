package com.nuvio.tv.ui.screens.stream

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nuvio.tv.core.appsources.AppSources
import com.nuvio.tv.core.streams.StreamBadgePlacement
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.ui.components.SourceChipItem
import com.nuvio.tv.ui.components.SourceChipStatus
import com.nuvio.tv.ui.screens.home.LayoutTestApp
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.theme.NuvioTheme
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import io.mockk.every
import io.mockk.mockk
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.nuvio.tv.ui.testing.assertNothingCutOff
import org.junit.Assert.assertEquals
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = LayoutTestApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppSourceCardsTest {
    @get:Rule val compose = createComposeRule()
    private val remote = object : InputModeManager {
        override val inputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = true
    }
    private val opened = mutableListOf<String?>()

    private fun app(name: String, offer: String, note: String? = null) = Stream(
        name = "Watch on $name · $offer", title = null, description = note, url = null, ytId = null, infoHash = null, fileIdx = null,
        externalUrl = "https://$name.test", behaviorHints = null, addonName = AppSources.GROUP_NAME, addonLogo = LOGO
    )
    private val apps = listOf(
        app("Prime Video", "Free With Ads", "S10 E12 · Check the episode in the app"), app("Netflix", "Subscription"), app("Apple TV", "Rent")
    )
    private fun stream(name: String, about: String, addon: String) = Stream(
        name = name, title = null, description = about, url = "https://a.test/$name$about", ytId = null,
        infoHash = null, fileIdx = null, externalUrl = null, behaviorHints = null, addonName = addon,
        addonLogo = null
    )
    private val links = listOf(
        stream("4K Remux", "Night of the Living Dead 1968 2160p Remux HDR10 DTS-HD\n48.2 GB", "My Add-on"),
        stream("1080p", "Night of the Living Dead 1968 1080p BluRay x265 AAC\n6.1 GB", "My Add-on"),
        stream("1080p", "Night of the Living Dead 1968 1080p WEB-DL\n3.4 GB", "My Add-on"),
        stream("720p", "Night of the Living Dead 1968 720p\n1.2 GB", "My Add-on")
    )
    private val store = ViewModelStore().apply {
        val prefs = mockk<PlayerSettingsDataStore>(relaxed = true) { every { playerSettings } returns flowOf(PlayerSettings()) }
        put("androidx.lifecycle.ViewModelProvider.DefaultKey:" + StreamBestPickViewModel::class.java.canonicalName, StreamBestPickViewModel(prefs))
    }

    private fun draw(streams: List<Stream>, names: List<String>, chosen: String?) {
        asTelevision()
        val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }.asImage()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext<android.content.Context>())
            .components { add(Interceptor { SuccessResult(icon, it.request, DataSource.MEMORY) }) }.build())
        val owner = object : ViewModelStoreOwner { override val viewModelStore = store }
        compose.setContent { NuvioTheme { CompositionLocalProvider(LocalInputModeManager provides remote, LocalViewModelStoreOwner provides owner) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize()) {
                    LeftContentSection("Night of the Living Dead", null, false, null, null, null, null, "Horror", "1968", Modifier.weight(0.4f).fillMaxHeight())
                    RightStreamSection(
                        downloadMode = false, isLoading = false, resumeText = null, error = null, streams = streams, availableAddons = names,
                        sourceChips = names.map { SourceChipItem(it, SourceChipStatus.SUCCESS) }, selectedAddonFilter = chosen,
                        showFileSizeBadges = true, showAddonLogo = true, badgePlacement = StreamBadgePlacement.BOTTOM,
                        onAddonFilterSelected = {}, onRefresh = {}, sharedStream = null, partySource = null, onSharedStreamSelected = {}, onStreamSelected = { opened += it.externalUrl },
                        focusedStreamIndex = 0, shouldRestoreFocusedStream = false, onRestoreFocusedStreamHandled = {}, onRetry = {}, hazeState = null, modifier = Modifier.weight(0.6f).fillMaxHeight()
                    )
                }
            }
        } } }
        settle()
    }

    private fun settle() {
        compose.mainClock.autoAdvance = false
        repeat(12) { compose.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper() }
    }

    private fun press(key: Key) { compose.onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(key) }; settle() }

    @Test fun `the apps come after the other sources, and the first source keeps the highlight`() {
        draw(links + apps, listOf("My Add-on", AppSources.GROUP_NAME), null)
        compose.onNode(isFocused()).assert(hasText("4K Remux", substring = true))
        repeat(6) { press(Key.DirectionDown) }
        compose.onNode(isFocused()).assert(hasText("Watch on Apple TV · Rent", substring = true))
        press(Key.DirectionCenter)
        assertEquals(listOf<String?>("https://Apple TV.test"), opened)
    }

    @Test fun `no app is cut off under its own filter`() {
        draw(apps, listOf("My Add-on", AppSources.GROUP_NAME), AppSources.GROUP_NAME)
        compose.assertNothingCutOff { settle() }
    }

    private companion object {
        const val LOGO = "android.resource://com.nuvio.tv/drawable/app"
    }
}
