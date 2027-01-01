package com.nuvio.tv.ui.screens.profile

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.profile.ProfileGuardViewModel
import com.nuvio.tv.core.recommendations.TvRecommendationManager
import com.nuvio.tv.core.sync.AccountNote
import com.nuvio.tv.core.sync.SyncClientIdentity
import com.nuvio.tv.core.timelimit.LockedHours
import com.nuvio.tv.core.timelimit.TimeLimitStore
import com.nuvio.tv.core.timelimit.TimeRules
import com.nuvio.tv.data.remote.supabase.SupabaseProfilePinVerifyResult
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.ui.screens.home.HomeProfile
import com.nuvio.tv.ui.screens.home.LocalHomeProfile
import com.nuvio.tv.ui.theme.NuvioTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowToast

/** The whole way: a child watches, the time runs out, and the PIN here or a parent's phone gives more. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimeLimitHostTest {
    @get:Rule val compose = createComposeRule()
    private val app = RuntimeEnvironment.getApplication()
    private var account = JsonObject(emptyMap())
    private val active = MutableStateFlow(2)
    private val hasPin = MutableStateFlow(true)
    private var switched = 0
    private val guard = mockk<ProfileGuardViewModel> {
        every { activeProfileId } returns active
        every { primaryProfile } returns MutableStateFlow(UserProfile(1, "John", "#1E88E5"))
        every { primaryHasPin } returns hasPin
        every { working } returns MutableStateFlow(false)
        every { verifyAdminPin(any(), any()) } answers {
            secondArg<(Result<SupabaseProfilePinVerifyResult>) -> Unit>()(Result.success(SupabaseProfilePinVerifyResult(unlocked = firstArg<String>() == "1234", retryAfterSeconds = 0)))
        }
    }

    private fun device(name: String): TimeLimitStore = TimeLimitStore(
        mockk<Context> { every { getSharedPreferences(any(), any()) } answers { app.getSharedPreferences("$name ${firstArg<String>()}", Context.MODE_PRIVATE) } },
        mockk<AuthManager> { every { currentUserId } returns "me" },
        mockk<AccountNote> {
            coEvery { read(any(), any()) } answers { account }
            coEvery { write(any(), any(), any()) } answers { account = thirdArg() }
        },
        mockk<SyncClientIdentity> { every { currentClientId() } returns name }
    )
    private val tv = device("tv")
    private val phone = device("phone")
    private val allDay = TimeRules(locked = (1..7).associateWith { LockedHours(0, 0) })

    @After fun clear() { TvRecommendationManager.isPlaybackActive.value = false }

    private fun show() {
        compose.mainClock.autoAdvance = false // The PIN's cursor blinks for ever
        compose.setContent {
            NuvioTheme { CompositionLocalProvider(LocalHomeProfile provides HomeProfile("Emma", "#8E24AA", null) { switched++ }) { TimeLimitHost(TimeLimitViewModel(tv), guard) } }
        }
        pass(1)
    }

    private fun pass(seconds: Int) = repeat(seconds * 2) {
        ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500))
        compose.mainClock.advanceTimeBy(500)
        compose.runOnUiThread { }
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun press(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        pass(1)
    }

    private fun pin(digits: List<Key>) = digits.forEach { compose.onNode(hasSetTextAction()).performKeyInput { pressKey(it) }; compose.mainClock.advanceTimeBy(200) }

    @Test fun `watching runs the limit down, says so, and closes`() {
        tv.setRules(2, TimeRules(15))
        tv.watched(2, 15 * 60 - 90)
        show()
        pass(60)
        assertEquals("nothing plays, nothing counts", 15 * 60 - 90L, tv.limits.value.watchedSeconds(2, LocalDate.now()))
        TvRecommendationManager.isPlaybackActive.value = true
        pass(55)
        assertEquals("1 minute left", ShadowToast.getTextOfLatestToast())
        assertEquals(false, shown("That's All for Today"))
        pass(80)
        assertTrue(shown("That's All for Today"))
        press("Switch Profile")
        assertEquals(1, switched)
    }

    @Test fun `the right PIN gives more time here`() {
        tv.setRules(2, allDay)
        show()
        assertTrue(shown("Locked Until"))
        press("Add Time")
        pin(listOf(Key.One, Key.One, Key.One, Key.One)); pass(1)
        assertTrue("a wrong PIN opens nothing", tv.limits.value.extra.isEmpty())
        pin(listOf(Key.One, Key.Two, Key.Three, Key.Four)); pass(1)
        press("30m")
        assertEquals(false, shown("Locked Until"))
        pass(5)
        assertTrue("sent to the account", "extra" in account)
    }

    @Test fun `time given on the phone opens the TV`() {
        tv.setRules(2, allDay)
        show()
        runBlocking { phone.sync(); phone.give(2, 30); phone.sync() }
        pass(12)
        assertEquals(false, shown("Locked Until"))
    }

    @Test fun `a lock set on the phone closes the TV while it plays`() {
        tv.setRules(2, TimeRules(120))
        TvRecommendationManager.isPlaybackActive.value = true
        show()
        runBlocking { phone.sync(); phone.setRules(2, allDay); phone.sync() }
        pass(62)
        assertTrue(shown("Locked Until"))
    }

    @Test fun `never the main profile, nor without a PIN to open it again`() {
        tv.setRules(2, allDay); tv.setRules(1, allDay)
        hasPin.value = false
        show()
        assertEquals(false, shown("Locked Until"))
        hasPin.value = true; active.value = 1; pass(1)
        assertEquals(false, shown("Locked Until"))
    }
}
