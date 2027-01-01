package com.nuvio.tv.mobile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.request.SuccessResult
import com.nuvio.tv.R
import com.nuvio.tv.core.discover.DiscoverStats
import com.nuvio.tv.core.discover.DiscoverStatsSpan
import com.nuvio.tv.core.discover.DiscoverTasteSummary
import com.nuvio.tv.core.performance.PerformanceMode
import com.nuvio.tv.ui.screens.discover.DiscoverBackdrop
import com.nuvio.tv.ui.screens.discover.DiscoverStatsPage
import com.nuvio.tv.ui.screens.discover.DiscoverTasteState
import com.nuvio.tv.ui.testing.TabletPill
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The sharp copy of a page's picture on an upright phone ([MobileSharpPicture]), and Your Stats' way back beside its name. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h924dp-port-xhdpi", application = android.app.Application::class)
class MobileSharpPictureTest {
    @get:Rule(order = 1) val compose = createComposeRule()
    @get:Rule(order = 0) val touch = TabletPill(byFinger = true)

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val small = "https://image.tmdb.org/t/p/w780/a.jpg"

    @Before fun pictures() {
        touch.touch()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components {
            add(coil3.intercept.Interceptor { chain ->
                val url = chain.request.data.toString()
                asked += url
                val wide = if ("/original/" in url) 2844 else if ("/w1280/" in url) 1280 else 780
                SuccessResult(picture(wide).asImage(), chain.request, DataSource.MEMORY)
            })
        }.build())
    }

    @After fun after() { SingletonImageLoader.reset(); PerformanceMode.set(PerformanceMode.Setting.AUTOMATIC) }

    /** The same drawing at any size: fine lines and words show how far it was enlarged. */
    private fun picture(wide: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(wide, wide * 9 / 16, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(wide / 1600f, wide / 1600f)
        canvas.drawColor(Color.rgb(70, 110, 130))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 26f }
        repeat(30) { canvas.drawText("Sharp enough to read this small line of words? ".repeat(3), 0f, 30f * (it + 1), paint) }
        return bitmap
    }

    private fun settle(ms: Long) = repeat((ms / 100).toInt()) { compose.mainClock.advanceTimeBy(100); Thread.sleep(20); compose.waitForIdle() }

    private fun show(name: String, share: Float?) {
        val url = DiscoverTasteSummary(backdrops = listOf(small)).picture
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize()) { DiscoverBackdrop(url, wide = true, phoneShare = share) } } }
        settle(300)
        assertEquals("The quick one first", setOf(small.replace("w780", "w1280")), asked.toSet())
        touch.picture(compose, "sharp-$name-before")
        settle(1500)
        touch.picture(compose, "sharp-$name-after")
    }

    @Test fun `Your Taste's picture gets its full size once the page has settled`() {
        show("taste", .52f)
        assertTrue(small.replace("w780", "original") in asked)
    }

    @Test fun `and Your Stats'`() {
        show("stats", null)
        assertTrue(small.replace("w780", "original") in asked)
    }

    @Test fun `not in Performance Mode`() {
        PerformanceMode.set(PerformanceMode.Setting.ON)
        show("light", .52f)
        assertFalse(asked.any { "/original/" in it })
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun `nor on a TV`() {
        show("tv", .52f)
        assertFalse(asked.any { "/original/" in it })
    }

    @Test fun `only TMDB's smaller pictures have a full size to get`() {
        assertEquals("https://image.tmdb.org/t/p/original/a.jpg", fullPictureUrl("https://image.tmdb.org/t/p/w1280/a.jpg"))
        listOf("https://image.tmdb.org/t/p/original/a.jpg", "https://images.metahub.space/background/medium/tt1/img", null).forEach { assertEquals(null, fullPictureUrl(it)) }
    }

    private fun statsTop(name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent { NuvioTheme { Box(Modifier.fillMaxSize().padding(horizontal = discoverEdge())) {
            DiscoverStatsPage(DiscoverTasteState(), DiscoverStats(), DiscoverStatsSpan.ALL, null, {}, {}, {}, {}, {}, {})
        } } }
        settle(1000)
        touch.picture(compose, "stats-top-$name")
        val back = compose.onNodeWithText(context.getString(R.string.discover_stats_back), useUnmergedTree = true)
        val title = compose.onNodeWithText(context.getString(R.string.discover_stats_title), useUnmergedTree = true)
        listOf(back, title).forEach { node ->
            val laidOut = mutableListOf<TextLayoutResult>()
            node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(laidOut)
            assertFalse(laidOut.single().hasVisualOverflow)
        }
        val place = back.getUnclippedBoundsInRoot()
        assertTrue("Beside the title, $place", place.top < title.getUnclippedBoundsInRoot().bottom && place.right <= compose.onRoot().getUnclippedBoundsInRoot().right)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi") fun `the way back is beside Your Stats on a small phone`() = statsTop("english")
    @Test @Config(qualifiers = "pt-rPT-w360dp-h640dp-port-xhdpi") fun `and in Portuguese`() = statsTop("portuguese")
    @Test @Config(qualifiers = "ta-w360dp-h640dp-port-xhdpi") fun `and in Tamil`() = statsTop("tamil")
}
