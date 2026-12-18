package com.zr.zr_gallery.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tap, long press, and "keep holding and move" on a grid tile, without
 * getting in the way of scrolling.
 */
fun Modifier.tileGestures(
    enabled: Boolean = true,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onHoldMove: (Offset) -> Unit = {},
    onRelease: () -> Unit = {},
) = composed {
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)
    val move by rememberUpdatedState(onHoldMove)
    val release by rememberUpdatedState(onRelease)
    val haptic = LocalHapticFeedback.current
    if (!enabled) return@composed this
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            // Wait for the long press; bail out if the finger moves (a scroll) or lifts (a tap).
            var cancelled = false
            var tapped = false
            val reached = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Final)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: run { cancelled = true; return@withTimeoutOrNull false }
                    if (!c.pressed) { tapped = !c.isConsumed; return@withTimeoutOrNull false }
                    if (c.isConsumed || (c.position - down.position).getDistance() > slop || e.changes.size > 1) {
                        cancelled = true; return@withTimeoutOrNull false
                    }
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (reached == null && !cancelled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                long()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    move(c.position - down.position)
                    c.consume()
                }
                release()
            } else if (tapped) {
                tap()
            }
        }
    }
}
