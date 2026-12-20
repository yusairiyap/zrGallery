package com.zr.zr_gallery.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The key of the grid item under [p], or null. */
fun LazyGridState.keyAt(p: Offset): Any? = layoutInfo.visibleItemsInfo.firstOrNull {
    p.x >= it.offset.x && p.x < it.offset.x + it.size.width &&
        p.y >= it.offset.y && p.y < it.offset.y + it.size.height
}?.key

fun LazyStaggeredGridState.keyAt(p: Offset): Any? = layoutInfo.visibleItemsInfo.firstOrNull {
    p.x >= it.offset.x && p.x < it.offset.x + it.size.width &&
        p.y >= it.offset.y && p.y < it.offset.y + it.size.height
}?.key

/**
 * While selecting: a sideways swipe that starts on a photo ticks every photo
 * it passes over, from where it started to where the finger is now, like
 * Samsung's gallery. Holding near the top or bottom edge scrolls. An up or
 * down swipe still scrolls as usual.
 *
 * [onSpan] gets the key the swipe started on and the key it's on now.
 */
fun Modifier.swipeSelect(
    enabled: Boolean,
    keyAt: (Offset) -> Any?,
    scroll: suspend (Float) -> Unit,
    onSpan: (start: Any, now: Any) -> Unit,
    onEnd: () -> Unit,
) = composed {
    val hit by rememberUpdatedState(keyAt)
    val doScroll by rememberUpdatedState(scroll)
    val span by rememberUpdatedState(onSpan)
    val end by rememberUpdatedState(onEnd)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    if (!enabled) return@composed this
    pointerInput(Unit) {
        val edge = 72.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = hit(down.position) ?: return@awaitEachGesture
            if (start == "header" || start == "footer") return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            // Decide which way the swipe goes before the grid starts scrolling.
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.size > 1) return@awaitEachGesture
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!c.pressed) return@awaitEachGesture
                val d = c.position - down.position
                if (abs(d.y) > slop && abs(d.y) >= abs(d.x)) return@awaitEachGesture
                if (abs(d.x) > slop) { c.consume(); break }
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            var last = down.position
            var lastKey: Any = start
            span(start, start)
            fun update() {
                val k = hit(last) ?: return
                if (k == "header" || k == "footer" || k == lastKey) return
                lastKey = k
                span(start, k)
            }
            var auto: Job? = null
            try {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    c.consume()
                    last = c.position
                    update()
                    val speed = when {
                        last.y < edge -> -(edge - last.y) / edge * 28f
                        last.y > size.height - edge -> (last.y - (size.height - edge)) / edge * 28f
                        else -> 0f
                    }
                    if (speed != 0f && auto == null) {
                        auto = scope.launch {
                            while (isActive) {
                                val y = last.y
                                val v = when {
                                    y < edge -> -(edge - y) / edge * 28f
                                    y > size.height - edge -> (y - (size.height - edge)) / edge * 28f
                                    else -> 0f
                                }
                                if (v == 0f) break
                                doScroll(v)
                                update()
                                delay(16)
                            }
                            auto = null
                        }
                    }
                }
            } finally {
                auto?.cancel()
                end()
            }
        }
    }
}

suspend fun LazyGridState.scrollPx(v: Float) { scrollBy(v) }
suspend fun LazyStaggeredGridState.scrollPx(v: Float) { scrollBy(v) }
