package com.nuvio.tv.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import com.nuvio.tv.R
import com.nuvio.tv.core.timelimit.LockedHours
import com.nuvio.tv.core.timelimit.TimeLimits
import com.nuvio.tv.core.timelimit.TimeRules
import com.nuvio.tv.core.timelimit.TimeState
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.mobile.MobileMode
import com.nuvio.tv.ui.components.NuvioMenuDialog
import com.nuvio.tv.ui.components.NuvioMenuRow
import com.nuvio.tv.ui.components.picture
import com.nuvio.tv.ui.screens.home.HomeProfile
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.testing.assertNothingCutOff
import com.nuvio.tv.ui.testing.assertTapsFit
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w411dp-h891dp-port-xhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-xhdpi"

/** The time limit menus, and the page over everything when time is up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimeLimitPagesTest {
    @get:Rule val compose = createComposeRule()
    private val kid = UserProfile(2, "Emma", "#8E24AA")
    private val now = ZonedDateTime.of(2026, 12, 30, 17, 0, 0, 0, ZoneId.of("America/New_York")) // A Wednesday
    private var limits by mutableStateOf(TimeLimits())
    private var given: Int? = -1

    @After fun clear() { MobileMode.phoneDevice = false }

    private fun show(phone: Boolean = false, page: @Composable () -> Unit) {
        MobileMode.phoneDevice = phone
        if (!phone) asTelevision()
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) { page() } } }
        compose.waitForIdle()
    }

    private fun menus(phone: Boolean = false) = show(phone) {
        TimeLimitMenus(kid, "John", limits, now, { limits = limits.copy(rules = mapOf(2 to it)) }, { given = it }, {})
    }

    private fun press(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun look(name: String, phone: Boolean = false) {
        compose.picture("time limits $name")
        if (phone) compose.assertTapsFit() else compose.assertNothingCutOff { compose.waitForIdle() }
    }

    private fun someLimits() {
        val night = LockedHours.NIGHT
        limits = TimeLimits(rules = mapOf(2 to TimeRules(90).with(DayOfWeek.entries, night).with(listOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), LockedHours(22 * 60, 9 * 60 + 30))))
            .watch(2, "tv", 42 * 60, now.toLocalDate())
    }

    @Test fun `the menu`() { someLimits(); menus(); look("menu") }
    @Test fun `the daily limit`() { someLimits(); menus(); press("Daily Limit"); look("daily"); press("2h"); assertEquals(120, limits.rulesOf(2).dailyMinutes) }
    @Test fun `the week`() { someLimits(); menus(); press("Locked Hours"); look("week") }
    @Test fun `extra time`() { someLimits(); menus(); press("Add Time"); look("extra"); press("Rest of Today"); assertEquals(null, given) }

    @Test fun `a day is switched on, moved and used for the whole week`() {
        menus()
        press("Locked Hours"); press("Monday"); press("Locked Hours")
        look("day")
        assertEquals(mapOf(1 to LockedHours.NIGHT), limits.rulesOf(2).locked)
        press("Starts"); look("starts"); press("9:00 PM")
        press("Every Day")
        assertEquals((1..7).associateWith { LockedHours(21 * 60, 8 * 60) }, limits.rulesOf(2).locked)
    }

    @Test @Config(qualifiers = PHONE) fun `the menu on a phone`() { someLimits(); menus(true); look("menu phone", true) }
    @Test @Config(qualifiers = PHONE) fun `the week on a phone`() { someLimits(); menus(true); press("Locked Hours"); look("week phone", true) }

    private fun timeUp(name: String, state: TimeState, phone: Boolean = false) {
        show(phone) { TimeUpPage(HomeProfile("Emma", "#8E24AA", null) {}, state, "John", {}, {}) }
        look(name, phone)
    }

    @Test fun `the day is used up`() = timeUp("up", TimeState.UsedUp(90))
    @Test fun `locked hours`() = timeUp("locked", TimeState.Locked(now.withHour(8)))
    @Test @Config(qualifiers = PHONE) fun `used up on a phone`() = timeUp("up phone", TimeState.UsedUp(90), true)
    @Test @Config(qualifiers = SIDEWAYS) fun `locked on a phone held sideways`() = timeUp("locked sideways", TimeState.Locked(now.withHour(8)), true)

    /** As the profile options draw it, between rows like its own, with the longest value and a long name. */
    private fun options(phone: Boolean = false) = show(phone) {
        someLimits()
        NuvioMenuDialog(title = "Profile Options", subtitle = "Emma", onDismiss = {}) {
            NuvioMenuRow("Lock Settings", {}, value = "Needs a PIN", description = "Settings on this profile need Maximiliana's PIN")
            NuvioMenuRow("Time Limits", {}, value = timeLimitsValue(limits.rulesOf(2)), description = stringResource(R.string.time_limits_description, "Maximiliana"))
            NuvioMenuRow("Delete Profile", {})
        }
    }

    @Test fun `in the profile options`() { options(); look("options") }
    @Test @Config(qualifiers = PHONE) fun `in the profile options on a phone`() { options(true); look("options phone", true) }

    @Test fun `the PIN page before adding time`() {
        compose.mainClock.autoAdvance = false // Its cursor blinks for ever
        show { ProfilePinOverlay(ProfilePinOverlayState.AdminUnlock(UserProfile(1, "John", "#1E88E5"), AdminPinPurpose.AddTime), false, null, {}, {}, {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.picture("time limits pin")
    }
}
