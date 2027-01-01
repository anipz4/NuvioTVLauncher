package com.nuvio.tv.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.Text
import com.nuvio.tv.DrawerItem
import com.nuvio.tv.ui.testing.TabletPill
import com.nuvio.tv.ui.theme.NuvioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A page of the app with the phone's bar over it, as [MobileScaffold] draws the two. */
@Composable
internal fun UnderBar(route: String, look: BarLook, content: @Composable () -> Unit) {
    var height by remember { mutableStateOf(BAR_HEIGHT) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)) {
        CompositionLocalProvider(LocalMobileBarRoom provides MobileBarRoom(height, 24.dp, floating = look.takeIf { it.style.floats })) {
            NavHost(rememberNavController(), route) { mobilePage(route) { Box(Modifier.fillMaxSize().testTag("page")) { content() } } }
        }
        CompositionLocalProvider(LocalBarLook provides look) {
            val pages = listOf(
                DrawerItem("home", "Home", icon = Icons.Default.Home), DrawerItem("search", "Search", icon = Icons.Default.Search),
                DrawerItem("library", "Library", icon = Icons.Default.VideoLibrary), DrawerItem("live_tv", "Live TV", icon = Icons.Default.LiveTv)
            )
            val place = Modifier.align(Alignment.BottomCenter).testTag("bar").onSizeChanged { height = with(density) { it.height.toDp() } }
            MobileAppBar.app?.takeIf { it.route == route }?.let { MobileAppPagesBar(it, {}, {}, place) } ?: MobileBottomBar(pages, route, false, {}, {}, place)
        }
    }
}

/** Pages run on under the floating bar, and everything on them can still be reached. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h924dp-port-xhdpi", application = android.app.Application::class)
class MobileUnderBarTest {
    @get:Rule(order = 1) val compose = createComposeRule()
    @get:Rule(order = 0) val touch = TabletPill(byFinger = true)

    @Before fun touchscreen() = touch.touch()

    private fun show(route: String, style: BarStyle = BarStyle.EXPANDED, content: @Composable () -> Unit) {
        compose.setContent { NuvioTheme { UnderBar(route, BarLook(style), content) } }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
    private fun row(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot()
    private fun pull(by: Float, times: Int = 1) = repeat(times) {
        compose.onNodeWithTag("page").performTouchInput { swipe(center, center.copy(y = center.y + by), 250) }
        compose.waitForIdle()
    }

    @Composable
    private fun Rows(count: Int, room: PaddingValues = PaddingValues()) = LazyColumn(Modifier.fillMaxSize().testTag("list"), contentPadding = room) {
        items(count) { Text("Row $it", Modifier.fillMaxWidth().height(60.dp).background(NuvioTheme.colors.BackgroundCard)) }
    }

    @Test
    fun `every page with the bar runs on under it, but not under one across the width`() {
        var style by mutableStateOf(BarStyle.ADAPTIVE)
        var route by mutableStateOf("youtube")
        compose.setContent { NuvioTheme { androidx.compose.runtime.key(style, route) { UnderBar(route, remember { BarLook(style) }) { Rows(40) } } } }
        for (page in listOf("youtube", "music", "sports", "calendar", "settings", "live_tv", "downloads", "recordings", "home")) for (look in BarStyle.entries) {
            compose.runOnUiThread { style = look; route = page }
            compose.waitForIdle()
            val end = if (look.floats) 924.dp else bounds("bar").top
            assertEquals("$page ${look.key}", end.value, bounds("list").bottom.value, 1f)
        }
    }

    @Test
    fun `the last row clears the bar, also when more came at the end`() {
        var count by mutableIntStateOf(20)
        show("youtube") { Rows(count) }
        pull(-420f, 6)
        assertEquals(bounds("bar").top.value, row("Row 19").bottom.value, 1f)
        compose.runOnUiThread { count = 60 }
        compose.waitForIdle()
        pull(-420f, 2)
        assertEquals("back down", 924f, bounds("list").bottom.value, 1f)
    }

    @Test
    fun `a page that doesn't scroll can be pulled up`() {
        show("settings") { Column(Modifier.fillMaxSize()) { Box(Modifier.weight(1f)); Text("Last", Modifier.fillMaxWidth().height(48.dp)) } }
        assertTrue(row("Last").bottom > bounds("bar").top)
        pull(-400f)
        assertTrue(row("Last").bottom <= bounds("bar").top)
        pull(400f)
        assertEquals(924f, bounds("page").bottom.value, 1f)
    }

    @Test
    fun `a page that fills its height ends above the bar`() {
        show("calendar") { EndsAboveBar(); Box(Modifier.fillMaxSize().testTag("list")) }
        assertEquals(bounds("bar").top.value, bounds("list").bottom.value, 1f)
    }

    @Test
    fun `a list under a video has the room at its own end, and the page stays`() {
        show("live_tv") { Rows(40, PaddingValues(bottom = barEndRoom())) }
        pull(-420f, 12)
        assertEquals(bounds("bar").top.value, row("Row 39").bottom.value, 1f)
        assertEquals(924f, bounds("page").bottom.value, 1f)
    }

    @Test
    fun `what is fixed at the foot stands on the bar and the last row clears both`() {
        var player by mutableStateOf(true)
        show("music") {
            MobileFootedPage(if (player) { { Text("Song", Modifier.fillMaxWidth().height(60.dp).background(NuvioTheme.colors.Secondary).testTag("song")) } } else null) { Rows(40) }
        }
        val song = bounds("song")
        assertEquals(bounds("bar").top.value, song.bottom.value, 1f)
        assertEquals("the page goes on under it", 924f, bounds("list").bottom.value, 1f)
        touch.picture(compose, "under-foot-top")
        pull(-420f, 12)
        assertEquals("it stays", song.bottom.value, bounds("song").bottom.value, 1f)
        assertEquals(song.top.value, row("Row 39").bottom.value, 1f)
        touch.picture(compose, "under-foot-end")
        compose.runOnUiThread { player = false }
        compose.waitForIdle()
        pull(-420f)
        assertEquals("the player closed", bounds("bar").top.value, row("Row 39").bottom.value, 1f)
    }

    @Test
    fun `across the width the page ends above what is at its foot`() {
        show("music", BarStyle.STANDARD) { MobileFootedPage({ Box(Modifier.fillMaxWidth().height(60.dp).testTag("song")) }) { Rows(40) } }
        assertEquals(bounds("bar").top.value, bounds("song").bottom.value, 1f)
        assertEquals(bounds("song").top.value, bounds("list").bottom.value, 1f)
    }
}
