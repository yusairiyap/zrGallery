package com.zr.zr_gallery.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.zr.zr_gallery.R
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.zr.zr_gallery.data.AppSettings

val Seed = Color(0xFF7C5CFF)

/** Whether the app is drawn dark right now. */
val LocalDark = staticCompositionLocalOf { true }

/** Text and icon colours on glass. */
object Ink {
    val onGlass: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalDark.current) Color.White else Color(0xFF15131F)

    val muted: Color
        @Composable @ReadOnlyComposable
        get() = onGlass.copy(alpha = if (LocalDark.current) 0.62f else 0.6f)

    val accent: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.primary
}

private fun hsl(c: Color): FloatArray = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }

private fun fromHsl(h: Float, s: Float, l: Float) =
    Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

/**
 * A full colour scheme from one accent. Tones are picked by lightness so
 * text on each colour stays readable in both modes; a picked colour stays
 * close to what the user chose.
 */
fun schemeFor(seed: Color, dark: Boolean): ColorScheme {
    val (h, s, _) = hsl(seed).let { Triple(it[0], it[1], it[2]) }
    val sat = s.coerceAtLeast(0.08f)
    val second = (h + 30f) % 360f
    val third = (h + 300f) % 360f
    return if (dark) {
        darkColorScheme(
            primary = fromHsl(h, sat, 0.74f),
            onPrimary = fromHsl(h, sat, 0.14f),
            primaryContainer = fromHsl(h, sat * 0.7f, 0.28f),
            onPrimaryContainer = fromHsl(h, sat, 0.9f),
            secondary = fromHsl(second, sat * 0.5f, 0.75f),
            onSecondary = fromHsl(second, sat * 0.5f, 0.15f),
            secondaryContainer = fromHsl(second, sat * 0.35f, 0.26f),
            onSecondaryContainer = fromHsl(second, sat * 0.4f, 0.9f),
            tertiary = fromHsl(third, sat * 0.6f, 0.76f),
            onTertiary = fromHsl(third, sat * 0.6f, 0.15f),
            background = Color(0xFF07070C),
            surface = Color(0xFF101017),
            surfaceVariant = Color(0xFF24232E),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFC9C6D6),
            outline = Color(0xFF6E6B7A),
            error = Color(0xFFFF8A8A),
        )
    } else {
        lightColorScheme(
            primary = fromHsl(h, sat, 0.42f),
            onPrimary = Color.White,
            primaryContainer = fromHsl(h, sat, 0.9f),
            onPrimaryContainer = fromHsl(h, sat, 0.16f),
            secondary = fromHsl(second, sat * 0.45f, 0.4f),
            onSecondary = Color.White,
            secondaryContainer = fromHsl(second, sat * 0.5f, 0.9f),
            onSecondaryContainer = fromHsl(second, sat * 0.5f, 0.15f),
            tertiary = fromHsl(third, sat * 0.55f, 0.42f),
            onTertiary = Color.White,
            background = Color(0xFFF3F2FA),
            surface = Color(0xFFFBFAFF),
            surfaceVariant = Color(0xFFE6E4F0),
            onSurface = Color(0xFF15131F),
            onSurfaceVariant = Color(0xFF4A4757),
            outline = Color(0xFF8C8999),
            error = Color(0xFFC62828),
        )
    }
}

@Composable
fun isDark(settings: AppSettings): Boolean = when (settings.themeMode) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

/** The app theme, with the interface size from Settings applied. */
@Composable
fun ZrTheme(settings: AppSettings, accent: Color? = null, content: @Composable () -> Unit) {
    val dark = isDark(settings)
    val seed = accent ?: settings.accentColor?.let { Color(it.toInt()) } ?: Seed
    val scheme = remember(seed, dark) { schemeFor(seed, dark) }
    val base = LocalDensity.current
    // Glides to a new interface size instead of jumping, so the whole app
    // grows or shrinks smoothly when the size is changed in Settings.
    val scale by androidx.compose.animation.core.animateFloatAsState(
        settings.uiScale,
        androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "ui size",
    )
    val density = remember(base, scale) { Density(base.density * scale, base.fontScale) }
    val type = remember(settings.font) { appType(fontById(settings.font).family) }
    CompositionLocalProvider(LocalDark provides dark, LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}

/** Re-themes [content] with another accent, keeping everything else. */
@Composable
fun AccentScope(accent: Color?, content: @Composable () -> Unit) {
    if (accent == null) {
        content()
        return
    }
    val dark = LocalDark.current
    val scheme = remember(accent, dark) { schemeFor(accent, dark) }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
}

/** A font picked in Settings > Look. [res] 0 is a font built into the phone. */
@OptIn(ExperimentalTextApi::class)
class AppFont(val id: String, val name: String, val res: Int = 0, val system: FontFamily? = null) {
    val family: FontFamily? by lazy {
        if (res == 0) system else FontFamily(
            listOf(300, 400, 500, 600, 700, 800).map { w ->
                Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            },
        )
    }
}

val appFonts = listOf(
    AppFont("system", "Phone default"),
    AppFont("manrope", "Manrope", R.font.manrope),
    AppFont("jakarta", "Jakarta", R.font.plusjakartasans),
    AppFont("outfit", "Outfit", R.font.outfit),
    AppFont("sora", "Sora", R.font.sora),
    AppFont("nunito", "Nunito", R.font.nunito),
    AppFont("quicksand", "Quicksand", R.font.quicksand),
    AppFont("grotesk", "Space Grotesk", R.font.spacegrotesk),
    AppFont("serif", "Serif", system = FontFamily.Serif),
)

fun fontById(id: String) = appFonts.firstOrNull { it.id == id } ?: appFonts.first()

private fun appType(family: FontFamily?): Typography {
    val t = Typography().run {
        copy(
            headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
            headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
            titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
            titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
    if (family == null) return t
    fun TextStyle.f() = copy(fontFamily = family)
    return t.copy(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}

/** Small bold labels, in the font picked in Settings. */
val SmallLabel: TextStyle
    @Composable @ReadOnlyComposable
    get() = LocalTextStyle.current.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

/** Ready-made app backgrounds: a gradient for dark mode and one for light. */
data class BackgroundPreset(val id: String, val name: String, val dark: List<Color>, val light: List<Color>) {
    fun colors(isDark: Boolean) = if (isDark) dark else light
}

val backgroundPresets = listOf(
    BackgroundPreset(
        "aurora", "Aurora",
        listOf(Color(0xFF071A24), Color(0xFF10233F), Color(0xFF2A1240)),
        listOf(Color(0xFFDDF6F1), Color(0xFFE3E9FF), Color(0xFFF3E2FF)),
    ),
    BackgroundPreset(
        "sunset", "Sunset",
        listOf(Color(0xFF2A0F1E), Color(0xFF3A1622), Color(0xFF14090F)),
        listOf(Color(0xFFFFE6D6), Color(0xFFFFD9E4), Color(0xFFFFF4E8)),
    ),
    BackgroundPreset(
        "ocean", "Ocean",
        listOf(Color(0xFF041527), Color(0xFF072B44), Color(0xFF03101C)),
        listOf(Color(0xFFDDEFFF), Color(0xFFD5F2FA), Color(0xFFEFF7FF)),
    ),
    BackgroundPreset(
        "forest", "Forest",
        listOf(Color(0xFF07170F), Color(0xFF0E2618), Color(0xFF050D08)),
        listOf(Color(0xFFE4F4E6), Color(0xFFEDF6DE), Color(0xFFF5FAF0)),
    ),
    BackgroundPreset(
        "ember", "Ember",
        listOf(Color(0xFF1C0B04), Color(0xFF341306), Color(0xFF0E0603)),
        listOf(Color(0xFFFFEBD9), Color(0xFFFFE0CC), Color(0xFFFFF6EC)),
    ),
    BackgroundPreset(
        "mono", "Graphite",
        listOf(Color(0xFF121214), Color(0xFF1B1B1F), Color(0xFF09090A)),
        listOf(Color(0xFFF2F2F4), Color(0xFFE8E8EC), Color(0xFFFAFAFB)),
    ),
)

fun presetById(id: String) = backgroundPresets.firstOrNull { it.id == id }

val accentPresets = listOf(
    Color(0xFF7C5CFF), Color(0xFF3D7BFF), Color(0xFF00B3C7), Color(0xFF18B36B), Color(0xFFF2B01E),
    Color(0xFFFF7A2F), Color(0xFFFF4D6A), Color(0xFFE94BC2), Color(0xFF8E8E9A),
)

/** Grid columns for photos: the preferred count on phones, more on wide screens. */
fun gridColumnsFor(preferred: Int, widthDp: Float): Int {
    if (widthDp >= 600) {
        val per = 560f / preferred
        return (widthDp / per).toInt().coerceIn(preferred, 12)
    }
    return (widthDp / (360f / preferred) + 0.3f).toInt().coerceIn(1, preferred)
}

/** Columns for album cards. [preferred] 0 picks from the width. */
fun albumColumnsFor(widthDp: Float, flat: Boolean, preferred: Int = 0): Int {
    if (widthDp < 240) return 1
    val auto = if (flat) (widthDp / 115f).toInt().coerceIn(2, 10) else cardColumns(widthDp)
    if (preferred <= 0) return auto
    return preferred.coerceIn(1, maxAlbumColumns(widthDp, flat))
}

fun maxAlbumColumns(widthDp: Float, flat: Boolean) = (widthDp / (if (flat) 70f else 110f)).toInt().coerceIn(1, 10)

fun cardColumns(widthDp: Float, cardWidth: Float = 190f) =
    if (widthDp < 320) 1 else (widthDp / cardWidth).toInt().coerceIn(2, 6)
