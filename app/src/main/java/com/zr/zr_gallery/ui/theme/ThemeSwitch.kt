package com.zr.zr_gallery.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlin.math.hypot

/**
 * Light and dark switch with a circle that grows from where it was tapped:
 * a picture of the old look is kept on top and cut away by the circle.
 */
object ThemeSwitch {
    internal var layer: GraphicsLayer? = null
    internal var shot by mutableStateOf<ImageBitmap?>(null)
    internal var origin by mutableStateOf<Offset?>(null)
    internal val progress = Animatable(0f)
    private var running = false

    /** Runs [change] behind the reveal. [from] is in window coordinates; null grows from the middle. */
    suspend fun run(from: Offset?, change: () -> Unit) {
        val l = layer
        if (running || l == null) { change(); return }
        val img = try { l.toImageBitmap() } catch (_: Throwable) { null }
        if (img == null) { change(); return }
        running = true
        try {
            origin = from
            progress.snapTo(0f)
            shot = img
            change()
            progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        } finally {
            shot = null
            running = false
        }
    }
}

/** Records the whole app each frame so [ThemeSwitch] can keep a picture of it. */
@Composable
fun Modifier.themeSwitchSource(): Modifier {
    val layer = rememberGraphicsLayer()
    ThemeSwitch.layer = layer
    return drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

/** The old look, drawn over the new one with a growing hole. */
@Composable
fun ThemeSwitchOverlay() {
    val img = ThemeSwitch.shot ?: return
    Canvas(Modifier.fillMaxSize()) {
        val o = ThemeSwitch.origin ?: Offset(size.width / 2, size.height / 2)
        val far = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
            .maxOf { hypot(it.x - o.x, it.y - o.y) }
        val r = far * ThemeSwitch.progress.value
        val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, r)) }
        clipPath(hole, ClipOp.Difference) { drawImage(img) }
    }
}
