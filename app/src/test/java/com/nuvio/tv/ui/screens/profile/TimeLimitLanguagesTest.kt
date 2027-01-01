package com.nuvio.tv.ui.screens.profile

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The time limit menus and the "time is up" page, whole in the languages with the longest texts. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimeLimitLanguagesTest(private val language: String, private val screen: String) {
    @get:Rule val compose = createComposeRule()
    private val phone = screen != "tv"
    private val now = ZonedDateTime.of(2026, 12, 30, 17, 0, 0, 0, ZoneId.of("America/New_York")) // A Wednesday
    private val night = LockedHours(22 * 60 + 30, 10 * 60 + 30)
    private val limits = TimeLimits(rules = mapOf(2 to TimeRules(90).with(DayOfWeek.entries, night))).watch(2, "tv", 42 * 60, now.toLocalDate())
    private lateinit var context: Context

    @After fun clear() { MobileMode.phoneDevice = false }

    private fun show(page: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(SCREENS.getValue(screen))
        RuntimeEnvironment.setQualifiers("+$language")
        MobileMode.phoneDevice = phone
        if (!phone) asTelevision()
        compose.setContent {
            context = LocalContext.current
            NuvioTheme { Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) { page() } }
        }
        compose.waitForIdle()
    }

    private fun check(name: String) {
        compose.picture("time limits $language $screen $name")
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("No text", texts.size >= 3)
        val words = texts.map { it.config[SemanticsProperties.Text].joinToString() }
        assertEquals("Two full stops in $language on $name", emptyList<String>(), words.filter { ".." in it })
        val cut = texts.filter { node ->
            val layout = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layout)
            layout.any { it.hasVisualOverflow || (0 until it.lineCount).any(it::isLineEllipsized) }
        }.map { it.config[SemanticsProperties.Text].joinToString() }
        assertEquals("Cut off in $language on $name", emptyList<String>(), cut)
        if (phone) compose.assertTapsFit() else compose.assertNothingCutOff { compose.waitForIdle() }
    }

    private fun press(text: Int, last: Boolean = true) {
        val rows = compose.onAllNodes(hasText(context.getString(text)) and hasClickAction())
        (if (last) rows.onLast() else rows.onFirst()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun menus() = show { TimeLimitMenus(UserProfile(2, "Maximiliana", "#8E24AA"), "Maximilian", limits, now, {}, {}, {}) }

    @Test fun `the menu and the daily limit`() { menus(); check("menu"); press(R.string.time_limits_daily); check("daily") }
    @Test fun `extra time`() { menus(); press(R.string.time_limits_add); check("extra") }

    @Test fun `the week and a day`() {
        menus(); press(R.string.time_limits_locked_hours); check("week")
        val monday = DayOfWeek.MONDAY.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, context.resources.configuration.locales[0])
        compose.onAllNodes(hasText(monday, ignoreCase = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        check("day")
    }

    @Test fun `in the profile options`() {
        show {
            NuvioMenuDialog(title = "Profile Options", subtitle = "Maximiliana", onDismiss = {}) {
                NuvioMenuRow(stringResource(R.string.time_limits_title), {}, value = timeLimitsValue(limits.rulesOf(2)), description = stringResource(R.string.time_limits_description, "Maximilian"))
                NuvioMenuRow("Delete Profile", {})
            }
        }
        check("options")
    }

    @Test fun `the day is used up`() = timeUp("up", TimeState.UsedUp(90))
    @Test fun `locked hours`() = timeUp("locked", TimeState.Locked(now.withHour(10).withMinute(30)))

    private fun timeUp(name: String, state: TimeState) {
        show { TimeUpPage(HomeProfile("Maximiliana", "#8E24AA", null) {}, state, "Maximilian", {}, {}) }
        check(name)
    }

    companion object {
        private val SCREENS = mapOf(
            "tv" to "w960dp-h540dp-land-television-xhdpi",
            "phone" to "w411dp-h891dp-port-notnight-xhdpi",
            "sideways" to "w740dp-h360dp-land-notnight-xhdpi"
        )

        /** TIME_LIMIT_LANGUAGES=de,fr,... checks others. */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun cases(): List<Array<String>> =
            (System.getenv("TIME_LIMIT_LANGUAGES")?.split(",") ?: listOf("ar", "bg", "de", "el", "fr", "hu", "ru", "ta"))
                .flatMap { language -> SCREENS.keys.map { arrayOf(language, it) } }
    }
}
