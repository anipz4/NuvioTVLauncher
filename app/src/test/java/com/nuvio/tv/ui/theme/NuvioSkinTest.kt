package com.nuvio.tv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.AppSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class NuvioSkinTest {
    @Test
    fun `every theme in the list has its own look`() {
        AppSkin.entries.forEach { assertEquals(it, NuvioSkins.of(it, ThemeColors.Ocean).id) }
    }

    @Test
    fun `a saved theme this version does not have falls back to Classic`() {
        assertEquals(AppSkin.CLASSIC, AppSkin.of(null))
        assertEquals(AppSkin.CLASSIC, AppSkin.of("SOMETHING_NEWER"))
        assertEquals(AppSkin.GLASS, AppSkin.of("GLASS"))
    }

    @Test
    fun `Classic leaves the colours as they were`() {
        val classic = NuvioSkins.classic(ThemeColors.Ocean)
        assertSame(ThemeColors.Ocean, classic.palette)
        assertNull(classic.panel)
        assertNull(classic.controlFocusRing)
        assertFalse(classic.sideMenuPill)
        val scheme = NuvioColorScheme(ThemeColors.Ocean, amoledMode = false, amoledSurfacesMode = false)
        assertEquals(scheme.Background, scheme.Inset)
        assertEquals(NuvioPrimitives.neutral750, scheme.Border)
    }

    @Test
    fun `Glass keeps the accent colours and only changes the surfaces`() {
        val glass = NuvioSkins.of(AppSkin.GLASS, ThemeColors.Ocean).palette
        assertEquals(ThemeColors.Ocean.secondary, glass.secondary)
        assertEquals(ThemeColors.Ocean.focusRing, glass.focusRing)
        assertEquals(ThemeColors.Ocean.background, glass.background)
        assertTrue(glass.backgroundElevated.alpha < 1f)
    }

    /** Glass is the modern side menu's dark glass, with an edge as faint, and what lies on it is still seen on black. */
    @Test
    fun `Glass has the side menu's dark glass and buttons that show on black`() {
        val panel = NuvioSkins.spec(AppSkin.GLASS).panel!!
        val mixer = SkinToneMixer(ThemeColors.Ocean)
        fun SkinPaint.color() = mixer.color(stops.single().second)
        assertEquals(DarkGlass.Tint.copy(alpha = DarkGlass.OVER_BLUR), panel.fillOverFrost.color())
        assertEquals(Color.White.copy(alpha = DarkGlass.EDGE), panel.rim.color())
        assertNull(panel.sheen)
        listOf(panel.fill, panel.fillResting).forEach { assertTrue("text over a white page", contrast(Color.White, it.color().compositeOver(Color.White)) >= 7f) }
        val glass = NuvioSkins.of(AppSkin.GLASS, ThemeColors.Ocean)
        assertTrue("edge of cards and tabs", contrast(glass.controlRim!!.compositeOver(glass.palette.backgroundCard.compositeOver(Color.Black)), Color.Black) >= 1.8f)
        assertTrue("round buttons", contrast(glass.pages!!.raised.compositeOver(Color.Black), Color.Black) >= 1.4f)
        assertTrue("their edge", contrast(glass.controlRim.compositeOver(glass.pages.raised.compositeOver(Color.Black)), Color.Black) >= 2f)
    }

    @Test
    fun `pure black surfaces stay black in every theme`() {
        AppSkin.entries.forEach {
            val scheme = NuvioColorScheme(ThemeColors.Ocean, amoledMode = true, amoledSurfacesMode = true, NuvioSkins.of(it, ThemeColors.Ocean))
            assertEquals(Color.Black, scheme.BackgroundElevated)
            assertEquals(Color.Black, scheme.Background)
        }
    }

    @Test
    fun `Material takes its colours from the accent's hue`() {
        val red = NuvioSkins.of(AppSkin.MATERIAL, ThemeColors.Crimson).palette
        assertEquals(ThemeColors.Crimson.secondary.seenHue(), red.secondary.seenHue(), 3f)
        val white = NuvioSkins.of(AppSkin.MATERIAL, ThemeColors.White).palette
        assertEquals(Color.hsl(SkinToneMixer.DEFAULT_HUE, .90f, .82f).seenHue(), white.secondary.seenHue(), 3f)
    }

    private fun colour(c: Color) = c.convert(ColorSpaces.Oklab).let { hypot(it.green, it.blue) }
    private fun apart(a: Color, b: Color) = abs(a.seenHue() - b.seenHue()).let { minOf(it, 360f - it) }

    /** Nearly black with a breath of colour: a TV shows anything stronger as a wall of it. */
    @Test
    fun `Material's large areas are dark and barely coloured`() {
        AppTheme.entries.forEach { accent ->
            val base = ThemeColors.getColorPalette(accent)
            val skin = NuvioSkins.of(AppSkin.MATERIAL, base)
            val panel = NuvioSkins.spec(AppSkin.MATERIAL).panel!!
            val menus = listOf(panel.fill, panel.fillResting).map { SkinToneMixer(base).color(it.stops.single().second) }
            (menus + skin.palette.background + skin.palette.backgroundCard).forEach {
                assertTrue("$accent $it is coloured", colour(it) > 0.004f)
                assertTrue("$accent $it is quiet", colour(it) < 0.03f)
                assertTrue("$accent $it is dark", contrast(Color.White, it) >= 12f)
            }
            assertTrue("$accent icons", contrast(skin.navIcon!!, menus[1]) >= 4.5f)
            menus.forEach { assertTrue("$accent menu icons", contrast(skin.menuIcon!!, it) >= 4.5f) }
            listOf(skin.navSelected!!, skin.tab!!, skin.tabSelected!!).forEach { assertTrue("$accent $it", contrast(it.content, it.fill) >= 4.5f) }
        }
    }

    @Test
    fun `Material's parts have hues of their own`() {
        listOf(ThemeColors.Ocean, ThemeColors.Crimson, ThemeColors.Emerald, ThemeColors.Violet, ThemeColors.Amber, ThemeColors.Rose).forEach { base ->
            val skin = NuvioSkins.of(AppSkin.MATERIAL, base)
            val highlight = skin.navFocus!!.fill
            assertTrue("tabs", apart(highlight, skin.tabSelected!!.fill) >= 25f)
            assertTrue("menus", apart(highlight, skin.menuIcon!!) >= 60f)
        }
        // The pairs Google's spec gives blue: lavender and green.
        val blue = NuvioSkins.of(AppSkin.MATERIAL, ThemeColors.Ocean)
        assertEquals(291f, blue.tabSelected!!.fill.seenHue(), 6f)
        assertEquals(155f, blue.menuIcon!!.seenHue(), 6f)
    }

    /** The highlight has to be seen from the sofa, and its text read, in every theme with one of its own. */
    @Test
    fun `highlights stand out and stay readable with every accent`() {
        AppSkin.entries.filter { it != AppSkin.CLASSIC }.forEach { id ->
            AppTheme.entries.forEach { accent ->
                val scheme = ThemeColors.getColorPalette(accent).let { NuvioColorScheme(it, skin = NuvioSkins.of(id, it)) }
                val name = "$id $accent"
                val card = scheme.BackgroundCard.compositeOver(scheme.Background)
                val lit = scheme.FocusBackground.compositeOver(card)
                assertTrue("$name text", contrast(Color.White, lit) >= 4.5f)
                assertTrue("$name quiet text", contrast(scheme.TextSecondary, card) >= 4.5f)
                assertTrue("$name ring", contrast(scheme.skin.controlFocusRing!!, card) >= 4.5f)
                val entry = scheme.skin.navFocus!!
                assertTrue("$name menu text", contrast(entry.content, entry.fill) >= 4.5f)
                assertTrue("$name menu", contrast(entry.fill, card) >= 4.5f)
            }
        }
    }

    /** A theme someone made: every colour the worst it can be. */
    @Test
    fun `a theme that would hide its words is put right`() {
        val tones = listOf(Color.White, Color.Black, Color.Yellow, Color(0xFF808080), Color(0x22FFFFFF)).map { SkinTone.Fixed(it) }
        for (surface in tones) for (text in tones) for (accent in listOf(AppTheme.WHITE, AppTheme.CRIMSON)) {
            val spec = SkinSpec(
                palette = SkinPaletteSpec(accent = text, onAccent = text, ring = surface, highlight = surface, background = surface, panel = surface, card = surface, raised = surface, field = surface),
                textSecondary = text, textTertiary = text, navFocus = SkinNavSpec(surface, text), controlFocusRing = surface, overlayButton = surface, overlayInk = text
            )
            val base = ThemeColors.getColorPalette(accent)
            val skin = NuvioSkins.resolve(AppSkin.CLASSIC, spec, base, checked = true)
            val name = "$surface $text $accent"
            val page = skin.palette.background
            val card = skin.palette.backgroundCard.compositeOver(page)
            assertEquals(name, 1f, page.alpha, 0f)
            for (s in listOf(page, card, skin.palette.focusBackground.compositeOver(card), skin.palette.menu.compositeOver(page)))
                assertTrue("$name white text on $s", contrast(Color.White, s) >= 4.4f)
            assertTrue("$name quiet text", contrast(skin.textSecondary, card) >= 4.4f)
            assertTrue("$name quietest text", contrast(skin.textTertiary, card) >= 2.9f)
            assertTrue("$name ring", contrast(skin.palette.focusRing, card) >= 2.9f)
            assertTrue("$name text on the accent", contrast(skin.palette.onSecondary, skin.palette.secondary) >= 4.4f)
            skin.navFocus!!.let { assertTrue("$name menu", contrast(it.content, it.fill) >= 4.4f && contrast(it.fill, card) >= 2.9f) }
        }
    }

    @Test
    fun `Material's chosen tab stands out from the others`() {
        val skin = NuvioSkins.of(AppSkin.MATERIAL, ThemeColors.Ocean)
        val tab = skin.tabSelected!!
        assertTrue("from the others", contrast(tab.fill, skin.palette.backgroundCard) >= 2.5f)
        assertTrue("from the page", contrast(tab.fill, skin.palette.background) >= 3f)
        assertTrue("its name", contrast(tab.content, tab.fill) >= 4.5f)
        assertTrue("from the highlight", contrast(skin.navFocus!!.fill, tab.fill) >= 2.5f)
    }

    @Test
    fun `the built-in themes need nothing put right`() {
        for (id in listOf(AppSkin.GLASS, AppSkin.MATERIAL)) {
            val picked = NuvioSkins.of(id, ThemeColors.Ocean).palette
            val checked = NuvioSkins.resolve(id, NuvioSkins.spec(id), ThemeColors.Ocean, checked = true).palette
            assertEquals("$id card", picked.backgroundCard, checked.backgroundCard)
            assertEquals("$id page", picked.background, checked.background)
            assertEquals("$id accent", picked.secondary, checked.secondary)
        }
    }
}
