package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/** Between two parts: a frame to draw the last one, and one that is free for the remote. */
private const val FRAMES_PER_PART = 2

/**
 * How many of a long page's [total] parts to build so far: the [first] ones (what the screen shows) with the page, the
 * rest one at a time. Built in one go, a long page held the remote up for 0.3 s on a weak box. [whole]: all at once,
 * for a page that opens further down; so does a page with a setting to jump to (Search).
 */
@Composable
internal fun rememberPartsBuilt(first: Int, total: Int, whole: Boolean = false): Int {
    val jumps = LocalSettingsSearchJump.current != null
    var built by remember { mutableIntStateOf(if (whole || jumps) Int.MAX_VALUE else first) }
    LaunchedEffect(total) {
        while (built < total) {
            repeat(FRAMES_PER_PART) { withFrameNanos { } }
            built++
        }
    }
    return built
}
