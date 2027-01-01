package com.nuvio.tv.music

import android.app.Application
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.nuvio.tv.core.tvlink.OnTvField
import com.nuvio.tv.core.tvlink.PhoneSays
import com.nuvio.tv.core.tvlink.TvTyping
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Music's text boxes (Integrations, servers) take what a phone types, as soon as they are highlighted. */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = Application::class)
class MusicTypingTest {
    @get:Rule val compose = createComposeRule()
    private var page: View? = null
    private var words by mutableStateOf("")
    private val typing = TvTyping({ page?.rootView }) { false }
    private val box get() = compose.onNode(isFocused())

    private fun open(password: Boolean = false) {
        compose.setContent {
            page = LocalView.current
            NuvioTheme { MusicTextField("Name", words, "Your name", { words = it }, password = password) }
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).requestFocus()
    }

    @Test fun `keys from a phone's remote app are typed in a box that is only highlighted`() {
        open()
        box.performKeyInput { pressKey(Key.A); pressKey(Key.B); pressKey(Key.C) }
        assertEquals("abc", words)
    }

    @Test fun `keys after OK go on where the words end`() {
        words = "me@"
        open()
        box.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        box.performKeyInput { pressKey(Key.A) }
        box.performKeyInput { pressKey(Key.B) }
        assertEquals("me@ab", words)
    }

    @Test fun `keys that come at once after OK are not lost`() {
        open()
        box.performKeyInput { pressKey(Key.DirectionCenter); pressKey(Key.A); pressKey(Key.B) }
        assertEquals("ab", words)
    }

    @Test fun `after OK the connected phone types in it, and a password stays one`() {
        open(password = true)
        box.performKeyInput { pressKey(Key.DirectionCenter) }
        val field = compose.runOnIdle { typing.look() }!!
        assertEquals(OnTvField.Kind.PASSWORD, field.kind)
        compose.runOnIdle { typing.type(PhoneSays.Type("secret", field.number)) }
        compose.waitForIdle()
        assertEquals("secret", words)
    }
}
