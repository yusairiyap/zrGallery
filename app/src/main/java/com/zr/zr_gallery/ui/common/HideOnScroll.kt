package com.zr.zr_gallery.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Watches scrolling below it and says when bars should tuck away: hidden after
 * a short scroll down, shown again after a short scroll up or a pull at the top.
 */
class HideOnScroll(private val step: Float) : NestedScrollConnection {
    var hidden by mutableStateOf(false)
    private var travel = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (available.y > 0.5f) { hidden = false; travel = 0f; return Offset.Zero }
        if (dy == 0f) return Offset.Zero
        if ((dy < 0) != (travel < 0)) travel = 0f
        travel += dy
        if (travel < -step) hidden = true else if (travel > step) hidden = false
        return Offset.Zero
    }
}

@Composable
fun rememberHideOnScroll(): HideOnScroll {
    val step = with(LocalDensity.current) { 24.dp.toPx() }
    return remember { HideOnScroll(step) }
}
