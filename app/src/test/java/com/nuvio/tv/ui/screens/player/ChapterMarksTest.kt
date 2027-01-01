package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.ui.components.picture
import com.nuvio.tv.ui.testing.asTelevision
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The chapter's name over the seek bar: only real names, never a bare "Chapter 2". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapterMarksTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `only named chapters show over the seek bar`() {
        asTelevision()
        val unnamed = listOf(PlayerChapters.fromFile(105_000, null), PlayerChapters.fromFile(180_000, null))
        val numbered = listOf(PlayerChapters.fromFile(105_000, "Chapter 1"), PlayerChapters.fromFile(180_000, "Chapter 2"))
        val named = listOf(PlayerChapters.fromFile(0, "Opening"), PlayerChapters.fromFile(180_000, "The Ride Along"))
        val youTube = listOf(PlayerChapter(0, "Start"), PlayerChapter(180_000, "Chapter 9"))
        compose.setContent {
            NuvioTheme(launcherSkin = AppSkin.entries.first()) {
                Column(Modifier.fillMaxSize().background(Color.DarkGray).padding(48.dp), Arrangement.spacedBy(48.dp)) {
                    for (chapters in listOf(unnamed, numbered, named, youTube)) Column {
                        ChapterTitle(chapters, 800_000)
                        ProgressBar(800_000, 1_320_000, onSeekPreview = {}, onSeekCommit = {}, chapters = chapters)
                    }
                }
            }
        }
        compose.onNodeWithText("The Ride Along").assertIsDisplayed()
        compose.onNodeWithText("Chapter 9").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Chapter 2").fetchSemanticsNodes().size)
        compose.picture("chapter-marks")
    }
}
