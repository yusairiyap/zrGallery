package com.zr.zr_gallery.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pinch a grid to change how many columns it has: spread for fewer and
 * bigger, pinch in for more and smaller. One finger still scrolls.
 */
fun Modifier.pinchColumns(columns: Int, min: Int, max: Int, onColumns: (Int) -> Unit, onPinching: (Boolean) -> Unit = {}) = composed {
    val cols by rememberUpdatedState(columns)
    val change by rememberUpdatedState(onColumns)
    val pinching by rememberUpdatedState(onPinching)
    pointerInput(min, max) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var current = cols
            var active = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                if (pressed >= 2) {
                    if (!active) { active = true; pinching(true) }
                    zoom *= event.calculateZoom()
                    if (zoom > 1.28f && current > min) { current--; change(current); zoom = 1f }
                    else if (zoom < 0.78f && current < max) { current++; change(current); zoom = 1f }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
            if (active) pinching(false)
        }
    }
}

/** Press and hold for [onHold] true, let go for false. Quick taps pass through. */
fun Modifier.holdToPeek(onHold: (Boolean) -> Unit) = composed {
    val hold by rememberUpdatedState(onHold)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // Null only when the press outlasted the long-press time. A lift,
            // a scroll or a button that took the press all end it early.
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation()
                true
            }
            if (ended == null) {
                hold(true)
                try {
                    waitForUpOrCancellation()
                } finally {
                    hold(false)
                }
            }
        }
    }
}
