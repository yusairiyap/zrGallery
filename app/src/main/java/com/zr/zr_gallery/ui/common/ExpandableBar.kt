package com.zr.zr_gallery.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.zr.zr_gallery.ui.theme.Ink

/**
 * A row of tool buttons for a floating panel. When they don't all fit,
 * the row shows what fits plus a More arrow; tapping it grows the panel
 * upward to show the rest, instead of making the row scroll.
 */
@Composable
fun ExpandableBar(
    items: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 68.dp,
) {
    var open by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val perRow = (maxWidth / itemWidth).toInt().coerceIn(2, items.size + 1)
        val slot: @Composable (@Composable () -> Unit) -> Unit = { item ->
            Box(Modifier.width(itemWidth), contentAlignment = Alignment.Center) { item() }
        }
        if (items.size <= perRow) {
            Row { items.forEach { slot(it) } }
            return@BoxWithConstraints
        }
        val first = items.take(perRow - 1)
        val rest = items.drop(perRow - 1)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Only the extra rows grow in, from the bottom up; the row that
            // is already showing stays put.
            androidx.compose.animation.AnimatedVisibility(
                open,
                enter = androidx.compose.animation.expandVertically(
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    expandFrom = Alignment.Bottom,
                ) + androidx.compose.animation.fadeIn(tween(220, delayMillis = 60)),
                exit = androidx.compose.animation.shrinkVertically(
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    shrinkTowards = Alignment.Bottom,
                ) + androidx.compose.animation.fadeOut(tween(140)),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    rest.chunked(perRow).forEach { row ->
                        Row(Modifier.width(itemWidth * perRow), horizontalArrangement = Arrangement.Center) { row.forEach { slot(it) } }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
            Row {
                first.forEach { slot(it) }
                slot { MoreToggle(open) { open = !open } }
            }
        }
    }
}

@Composable
private fun MoreToggle(open: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(260), label = "more")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.KeyboardArrowUp, if (open) "Show less" else "Show more", tint = Ink.accent, modifier = Modifier.rotate(turn))
        Spacer(Modifier.height(2.dp))
        Text(if (open) "Less" else "More", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink.onGlass, maxLines = 1)
    }
}

/** A one-line label that shrinks a little instead of being cut off. */
@androidx.compose.runtime.Composable
fun FitLabel(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: Float = 11f) {
    var fontSize by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableFloatStateOf(size) }
    var ready by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.material3.Text(
        text,
        modifier.drawWithContent { if (ready) drawContent() },
        color = color,
        fontSize = fontSize.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { r ->
            if (r.didOverflowWidth && fontSize > 8.5f) fontSize -= 0.5f else ready = true
        },
    )
}
