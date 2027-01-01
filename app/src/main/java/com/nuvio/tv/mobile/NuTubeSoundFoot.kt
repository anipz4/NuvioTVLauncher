package com.nuvio.tv.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.music.InAppMusic
import com.nuvio.tv.music.MusicMiniPlayer
import com.nuvio.tv.youtube.NuTubeBackground

/** nuTube's pages on an upright phone, over the video whose sound goes on without it: a tap opens that video again, holding it stops it. */
@Composable
internal fun NuTubeSoundFoot(content: @Composable () -> Unit) {
    if (!rememberIsMobileView()) return content()
    val context = LocalContext.current
    val carried by NuTubeBackground.videoId.collectAsState()
    val sound by InAppMusic.state.collectAsState()
    val id = carried?.takeIf { !NuTubeBackground.inWindow && sound.song?.videoId == it }
    MobileFootedPage(if (id == null) null else { {
        MusicMiniPlayer(sound, onOpen = { NuTubeBackground.requestReopen(id) }, onStopAndClear = { NuTubeBackground.stop(); InAppMusic.stopAndClear(context) })
    } }, content = content)
}
