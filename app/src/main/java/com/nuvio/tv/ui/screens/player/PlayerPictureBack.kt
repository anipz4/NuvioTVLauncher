package com.nuvio.tv.ui.screens.player

import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Phone: leaving Nuvio takes the video's surface away, and coming back gives it a new one. [player] then draws its picture
 * again, paused or not. When it doesn't ([PICTURE_BACK_MS]) its decoder is stuck: the video stays black and won't play,
 * so [rebuild] starts it again.
 */
internal class PictureBackWatch(private val player: ExoPlayer, private val scope: CoroutineScope, private val rebuild: () -> Unit) : Player.Listener {
    private var drawn = false
    private var lost = false
    private var waiting: Job? = null

    override fun onRenderedFirstFrame() {
        drawn = true
        stop()
    }

    override fun onSurfaceSizeChanged(width: Int, height: Int) {
        if (width == 0 || height == 0) {
            lost = drawn
            stop()
        } else if (lost) {
            lost = false
            waiting = scope.launch {
                delay(PICTURE_BACK_MS)
                // Still loading: its picture comes with the data.
                var more = PICTURE_LOADING_MS
                while (player.playbackState == Player.STATE_BUFFERING && more > 0L) {
                    delay(LOOK_MS)
                    more -= LOOK_MS
                }
                if (player.videoFormat != null && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)) rebuild()
            }
        }
    }

    fun stop() {
        waiting?.cancel()
        waiting = null
    }
}

/** Starts the video again where it is, paused if it was. */
internal fun PlayerRuntimeController.rebuildInPlace() {
    val position = _exoPlayer?.currentPosition?.takeIf { it > 0L && !_uiState.value.isLive } ?: 0L
    val paused = userPausedManually
    Log.w(PlayerRuntimeController.TAG, "no picture after coming back; rebuilding the player at ${position}ms")
    errorRetryJob?.cancel()
    errorRetryJob = scope.launch {
        releasePlayer(flushPlaybackState = false)
        if (position > 0L) _uiState.update { it.copy(pendingSeekPosition = position) }
        reinitializeCurrentStream(startPaused = paused)
    }
}

internal const val PICTURE_BACK_MS = 3_000L
internal const val PICTURE_LOADING_MS = 8_000L
private const val LOOK_MS = 250L
