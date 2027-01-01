package com.nuvio.tv.ui.testing

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [assertLinesUp] and [assertSameEdge] find what is out of line, and leave alone what isn't. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = Screens.TV, application = Application::class)
class AlignmentTest {
    @get:Rule val compose = createComposeRule()

    /** Blocks by name: left, top, width, height in dp. */
    private fun show(vararg blocks: Pair<String, List<Int>>) = compose.setContent {
        blocks.forEach { (name, at) ->
            val (x, y, width, height) = at.map { Dp(it.toFloat()) }
            Box(Modifier.offset(x, y).size(width, height).semantics { contentDescription = name }.clickable {})
        }
    }

    private fun failure(check: () -> Unit) = assertThrows(AssertionError::class.java) { check() }.message.orEmpty()

    @Test fun `a button that starts a little to the side is found`() {
        show("Title" to listOf(40, 40, 200, 40), "Card" to listOf(44, 100, 120, 80))
        assertTrue(failure { compose.assertLinesUp() }.contains("start 4.0 dp apart"))
        compose.assertLinesUp { it.contains("Card") }
    }

    @Test fun `a list that ends a little under the picture beside it is found`() {
        show("Cover" to listOf(40, 40, 200, 200), "List" to listOf(260, 60, 200, 186))
        assertTrue(failure { compose.assertLinesUp() }.contains("bottoms"))
    }

    @Test fun `what is in line, in the middle, or far apart is left alone`() {
        show("Cover" to listOf(40, 40, 200, 200), "List" to listOf(260, 40, 200, 200), "Small" to listOf(480, 137, 40, 6), "Under" to listOf(40, 260, 80, 40), "Next" to listOf(130, 264, 80, 32), "Far" to listOf(80, 320, 60, 40))
        compose.assertLinesUp()
        compose.assertSameEdge(Edge.BOTTOM, "Cover", "List")
        assertTrue(failure { compose.assertSameEdge(Edge.END, "Cover", "List") }.contains("220.0 dp apart"))
    }
}
