package com.nuvio.tv.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.SkinPiece
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The theme's colours following the highlighted picture (docs/THEMES.md). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtworkAccentTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val fire = Color(0xFFD8661C)
    private val grass = Color(0xFF5F8F3A)

    /** Another test's loader, with pictures of its own, can still be there. */
    @OptIn(DelicateCoilApi::class)
    @Before fun setUp() = SingletonImageLoader.reset()

    @After fun tearDown() = ArtworkAccent.leave(PAGE)

    @Test
    fun `the strongest colour of a picture is taken, and none from a grey one`() {
        val pixels = IntArray(1000) { if (it % 3 == 0) fire.toArgb() else 0xFF202020.toInt() }
        assertTrue(ArtworkAccent.sameHue(fire, ArtworkAccent.pick(pixels)!!))
        assertNull(ArtworkAccent.pick(IntArray(1000) { 0xFF808080.toInt() }))
        assertNull(ArtworkAccent.pick(IntArray(1000) { if (it % 50 == 0) fire.toArgb() else 0xFF808080.toInt() }))
        assertFalse(ArtworkAccent.sameHue(fire, grass))
    }

    /** A change of colours must stay cheap on a TV: only what reads them is drawn again. */
    @Test
    fun `resting on a picture recolours the shared parts and leaves the page alone`() {
        page = 0
        compose.setContent { NuvioTheme(appTheme = AppTheme.OCEAN, launcherSkin = AppSkin.MATERIAL) { Page(); Part() } }
        val own = compose.runOnIdle { highlight }
        val drawn = page

        ArtworkAccent.show(PAGE, picture(fire))
        compose.waitUntil(10_000) { compose.runOnIdle { highlight } != own }
        assertTrue(ArtworkAccent.sameHue(fire, highlight))
        assertEquals(drawn, page)

        ArtworkAccent.leave(PAGE)
        compose.waitUntil(10_000) { compose.runOnIdle { highlight } == own }
        assertEquals(drawn, page)
    }

    /** The side menu in Material over a Classic page: its own theme, in the picture's colours, and the page knows it is there. */
    @Test
    fun `a piece with a theme of its own follows the picture too`() {
        page = 0
        val seen = mutableListOf<AppSkin>()
        compose.setContent {
            NuvioTheme(appTheme = AppTheme.OCEAN, ownSkins = mapOf(SkinPiece.SIDEBAR to AppSkin.MATERIAL)) {
                Page()
                PieceTheme(SkinPiece.SIDEBAR) { Part() }
                val out = listOf(NuvioTheme.skin, NuvioTheme.sidebarSkin).map { it.id }
                SettingsTheme { PieceTheme(SkinPiece.QUICK_SETTINGS) {
                    val within = listOf(NuvioTheme.skin, NuvioTheme.sidebarSkin).map { it.id }
                    SideEffect { seen.clear(); seen += out + within }
                } }
            }
        }
        val own = compose.runOnIdle { highlight }
        val drawn = page
        assertEquals(listOf(AppSkin.CLASSIC, AppSkin.MATERIAL, AppSkin.CLASSIC, AppSkin.MATERIAL), seen)

        ArtworkAccent.show(PAGE, picture(fire))
        compose.waitUntil(10_000) { compose.runOnIdle { highlight } != own }
        assertTrue(ArtworkAccent.sameHue(fire, highlight))
        assertEquals(drawn, page)
    }

    @Test
    fun `other themes keep their colours`() {
        compose.setContent { NuvioTheme(appTheme = AppTheme.OCEAN, launcherSkin = AppSkin.GLASS) { Part() } }
        val own = compose.runOnIdle { highlight }
        ArtworkAccent.show(PAGE, picture(fire))
        compose.mainClock.advanceTimeBy(3 * ArtworkAccent.REST_MS)
        Thread.sleep(300)
        assertEquals(own, compose.runOnIdle { highlight })
    }

    private fun picture(color: Color): String = folder.newFile().apply {
        val bitmap = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(color.toArgb()) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    private companion object { const val PAGE = "test" }
}

private var page = 0
private var highlight = Color.Unspecified

@Composable
private fun Part() {
    val fill = NuvioTheme.partSkin.navFocus!!.fill
    SideEffect { highlight = fill }
}

@Composable
private fun Page() {
    NuvioTheme.colors.Background
    SideEffect { page++ }
}
