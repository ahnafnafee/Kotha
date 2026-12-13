package dev.patrickgold.florisboard.ime.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.roundToInt

/** Keep the sampled dark surface levels while following the hue of the Material You action key. */
internal fun fluentDarkScheme(scheme: ColorScheme): ColorScheme {
    val accent = scheme.primaryContainer
    val midpoint = (maxOf(accent.red, accent.green, accent.blue) +
        minOf(accent.red, accent.green, accent.blue)) / 2f
    fun tint(level: Float, strength: Float): Color {
        fun channel(c: Float) = (level + (c - midpoint) * 255f * strength).roundToInt().coerceIn(0, 255)
        return Color(channel(accent.red), channel(accent.green), channel(accent.blue))
    }
    val background = tint(29.25f, 0.12f)
    return scheme.copy(
        surfaceContainerLow = background,
        surfaceContainerHigh = tint(51.4f, 0.24f),
        surfaceContainerHighest = tint(66f, 0.32f),
        secondaryContainer = tint(78.4f, 0.54f),
        onSecondaryContainer = Color.White,
        onPrimaryContainer = if (accent.luminance() < 0.18f) Color.White else Color.Black,
        onSurface = Color.White,
    )
}
