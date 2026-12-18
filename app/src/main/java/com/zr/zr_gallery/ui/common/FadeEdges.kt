package com.zr.zr_gallery.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Fades a horizontal scroll row out at its edges, only on a side that has
 * more to scroll to, so the row looks like it slides under the panel.
 */
fun Modifier.fadeEdges(state: ScrollState, width: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 2)
        // Ease the fade in over the first bit of scrolling so it doesn't pop.
        val left = (state.value / w).coerceIn(0f, 1f)
        val right = ((state.maxValue - state.value) / w).coerceIn(0f, 1f)
        if (left > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 1f - left), Color.Black), startX = 0f, endX = w),
            size = size.copy(width = w), blendMode = BlendMode.DstIn,
        )
        if (right > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - right)), startX = size.width - w, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f),
            size = size.copy(width = w), blendMode = BlendMode.DstIn,
        )
    }
