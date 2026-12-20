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
    // In sticker edit mode a pinch resizes the sticker, not the grid.
    if (com.zr.zr_gallery.ui.sticker.StickerEdit.editing) return@composed this
    pointerInput(min, max) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var active = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                if (pressed >= 2 && !active) { active = true; pinching(true) }
                if (active) {
                    if (pressed >= 2) {
                        zoom *= event.calculateZoom()
                        // Always step from the columns on screen now, so a step
                        // never repeats or goes the wrong way.
                        val now = cols
                        if (zoom > 1.18f && now > min) { change(now - 1); zoom = 1f }
                        else if (zoom < 0.85f && now < max) { change(now + 1); zoom = 1f }
                    }
                    // Once it's a pinch, every touch is ours until all fingers lift:
                    // no scroll jump, no long press on a tile underneath.
                    event.changes.forEach { it.consume() }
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
