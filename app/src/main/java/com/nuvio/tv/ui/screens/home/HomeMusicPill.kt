package com.nuvio.tv.ui.screens.home

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.music.MusicLaunch
import com.nuvio.tv.music.InAppMusic
import com.nuvio.tv.music.NowPlayingChip

/**
 * The Music "now playing" pill on Home, under the Notifications, Settings and time bar.
 * Shown only while a song is loaded. OK opens the Now Playing page; holding OK stops and clears the music,
 * the same as the pill on the Music page. Fork file; `LauncherHomeOverlays` makes the one call.
 */
@Composable
fun BoxScope.HomeMusicPill(
    onOpenMusic: () -> Unit,
    onVisibilityChanged: (Boolean) -> Unit = {}
) {
    val playback by InAppMusic.state.collectAsStateWithLifecycle()
    val context: Context = LocalContext.current
    val contentFocusRequester = com.nuvio.tv.LocalContentFocusRequester.current
    val focusManager = LocalFocusManager.current
    // The Now playing card in the top bar shows Music already; a nuTube video carried on as audio is never Music's.
    val nowPlayingCard by remember { com.nuvio.tv.launcher.LauncherNowPlayingSettings.cardOnHome(context) }.collectAsStateWithLifecycle()
    val isVisible = playback.song != null && !nowPlayingCard && !com.nuvio.tv.youtube.NuTubeBackground.owns(playback.song)
    DisposableEffect(isVisible) {
        onVisibilityChanged(isVisible)
        onDispose { if (isVisible) onVisibilityChanged(false) }
    }
    if (!isVisible) return
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            // Below the top bar (28dp from the top, ~36dp tall), same right edge.
            .padding(end = 48.dp, top = 72.dp)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    HomeTopBarFocus.leaveDownward(contentFocusRequester) || focusManager.moveFocus(FocusDirection.Down)
                } else {
                    false
                }
            }
    ) {
        NowPlayingChip(
            playback = playback,
            onClick = {
                MusicLaunch.openNowPlaying()
                onOpenMusic()
            },
            onLongClick = {
                com.nuvio.tv.launcher.PipWindow.swallowHeldOk() // The pill goes: letting go mustn't press what gets the highlight
                InAppMusic.stopAndClear(context)
            }
        )
    }
}
