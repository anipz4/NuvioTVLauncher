package com.nuvio.tv.mobile

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** The strip along the top and bottom of the screen where a pull belongs to Android. */
private val EDGE = 32.dp

/**
 * On a full-screen player, before its own touches: a pull up or down that starts at the top or bottom edge is Android's
 * (the status bar, going Home). With the bars hidden the app is sent it as well, and took it for a channel swipe, a tap
 * or a hold. A tap there, and a finger going across (the seek bar), are still the player's.
 */
@Composable
internal fun Modifier.leaveEdgePulls(enabled: Boolean = true): Modifier {
    if (!enabled || !rememberIsPhoneDevice()) return this
    return pointerInput(Unit) {
        val edge = EDGE.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.y >= edge && down.position.y <= size.height - edge) return@awaitEachGesture
            var pull = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!pull) {
                    val moved = finger.position - down.position
                    if (abs(moved.x) > viewConfiguration.touchSlop && abs(moved.x) >= abs(moved.y)) break
                    pull = abs(moved.y) > viewConfiguration.touchSlop
                }
                if (pull) event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }
}
