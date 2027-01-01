package com.nuvio.tv.mobile

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.launcher.PipSize
import com.nuvio.tv.launcher.PipWindow

/** The small window's width on a phone or tablet, as a part of the room it has: the smallest and the biggest. */
@Composable
private fun pipShares(): ClosedFloatingPointRange<Float> = when {
    rememberIsMobileView() -> 0.5f..1f // Upright: up to the whole width
    rememberIsCompact() -> 0.3f..0.6f
    else -> 0.3f..0.7f
}

/** The small window's width as a part of the room it has: the size picked on a TV, the pinched one on a phone. */
@Composable
internal fun pipShare(): Float {
    val pinched = PipWindow.pinched
    if (!rememberIsPhoneDevice()) return PipWindow.size.fraction
    if (pinched <= 0f) return mobilePipFraction(PipWindow.size.fraction)
    return (mobilePipFraction(PipSize.MEDIUM.fraction) * pinched).coerceIn(pipShares())
}

/** Two fingers make the small window bigger or smaller, as in the YouTube app. It is kept for the next time. */
@Composable
internal fun Modifier.mobilePipPinch(enabled: Boolean = true): Modifier {
    if (!rememberIsPhoneDevice() || !enabled) return this
    val context = LocalContext.current
    val share by rememberUpdatedState(pipShare())
    val usual by rememberUpdatedState(mobilePipFraction(PipSize.MEDIUM.fraction))
    val shares by rememberUpdatedState(pipShares())
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var now = 0f
            do {
                // Before the drag that moves the window: with a second finger down it lets go.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } > 1) {
                    if (now == 0f) now = share
                    now = (now * event.calculateZoom()).coerceIn(shares)
                    PipWindow.pinch(now / usual)
                }
                if (now > 0f) event.changes.forEach { it.consume() } // Also the last finger's: it isn't a tap
            } while (event.changes.any { it.pressed })
            if (now > 0f) PipWindow.savePinch(context)
        }
    }
}
