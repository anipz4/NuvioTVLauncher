package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.PlayerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStructureTest {

    @Test
    fun `playback sections follow the documented order`() {
        assertEquals(
            listOf(
                PlaybackSection.TV_SETUP,
                PlaybackSection.PLAYER,
                PlaybackSection.STREAM_SELECTION,
                PlaybackSection.UP_NEXT,
                PlaybackSection.SKIP_SEGMENTS,
                PlaybackSection.PLAYER_INTERFACE,
                PlaybackSection.SEEK_THUMBNAILS,
                PlaybackSection.AUDIO,
                PlaybackSection.SUBTITLES,
                PlaybackSection.VIDEO,
                PlaybackSection.BUFFER_NETWORK,
                PlaybackSection.P2P,
                PlaybackSection.DOWNLOADS
            ),
            visiblePlaybackSections(PlayerSettings(internalPlayerEngine = InternalPlayerEngine.EXOPLAYER))
        )
    }

    @Test
    fun `buffer and network is only shown for exoplayer based engines`() {
        assertTrue(PlaybackSection.BUFFER_NETWORK in visiblePlaybackSections(PlayerSettings(internalPlayerEngine = InternalPlayerEngine.EXOPLAYER)))
        assertTrue(PlaybackSection.BUFFER_NETWORK in visiblePlaybackSections(PlayerSettings(internalPlayerEngine = InternalPlayerEngine.AUTO)))
        assertFalse(PlaybackSection.BUFFER_NETWORK in visiblePlaybackSections(PlayerSettings(internalPlayerEngine = InternalPlayerEngine.MVP_PLAYER)))
    }

    @Test
    fun `audio and video are separate sections`() {
        val sections = visiblePlaybackSections(PlayerSettings())
        assertTrue(PlaybackSection.AUDIO in sections)
        assertTrue(PlaybackSection.VIDEO in sections)
    }

    @Test
    fun `layout sections follow the documented order`() {
        assertEquals(
            listOf(
                LayoutSection.HOME_CONTENT,
                LayoutSection.CONTINUE_WATCHING,
                LayoutSection.FOCUSED_POSTER,
                LayoutSection.DETAIL_PAGE
            ),
            visibleLayoutSections(focusedPosterHasOptions = true)
        )
    }

    @Test
    fun `an upright phone has the menu bar piece, and neither the sidebar, Quick Settings nor Apps`() {
        val tv = LookPiece.shown(upright = false, essential = false)
        val phone = LookPiece.shown(upright = true, essential = false)
        assertEquals(LookPiece.entries - setOf(LookPiece.PHONE, LookPiece.MENU_BAR), tv)
        assertEquals(LookPiece.entries - setOf(LookPiece.PHONE, LookPiece.SIDEBAR, LookPiece.QUICK_SETTINGS, LookPiece.APPS), phone)
    }

    @Test
    fun `focused poster section is hidden when it has nothing to show`() {
        assertFalse(
            LayoutSection.FOCUSED_POSTER in visibleLayoutSections(focusedPosterHasOptions = false)
        )
    }

    @Test
    fun `focused poster has no options on the grid layout`() {
        assertFalse(LayoutSettingsUiState(selectedLayout = com.nuvio.tv.domain.model.HomeLayout.GRID).focusedPosterHasOptions())
        assertTrue(LayoutSettingsUiState(selectedLayout = com.nuvio.tv.domain.model.HomeLayout.CLASSIC).focusedPosterHasOptions())
    }
}
