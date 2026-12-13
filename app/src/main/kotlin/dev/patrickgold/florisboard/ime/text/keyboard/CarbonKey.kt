package dev.patrickgold.florisboard.ime.text.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.text.key.KeyCode

/** The cap moves inside its fixed touch bounds. Reflections are confined to adjacent caps. */
@Composable
internal fun Modifier.carbonKey(code: Int, pressed: Boolean, reducedMotion: Boolean, highlight: Color, active: Boolean): Modifier {
    val cap = dev.patrickgold.florisboard.ime.theme.LocalBramsPalette.current?.key(code)
    val accent = when (code) {
        KeyCode.ENTER, KeyCode.SHIFT, KeyCode.DELETE, KeyCode.FN, KeyCode.VIEW_CHARACTERS,
        KeyCode.VIEW_SYMBOLS, KeyCode.VIEW_SYMBOLS2, KeyCode.IME_UI_MODE_MEDIA -> true
        else -> false
    }
    val pressure = animateFloatAsState(
        if (pressed) 1f else 0f,
        tween(if (reducedMotion) 0 else if (pressed) 36 else 105),
        label = "Carbon key travel",
    )
    return drawWithCache {
        val radius = minOf(size.width * 0.19f, size.height * 0.14f)
        val corner = CornerRadius(radius)
        val depth = size.height * 0.088f
        val face = Size(size.width, size.height - depth)
        val edge = cap?.edge ?: if (accent) Color(0xff7e370f) else Color(0xff292929)
        val paint = if (cap != null) {
            Brush.verticalGradient(listOf(cap.top, cap.bottom))
        } else if (accent) {
            Brush.verticalGradient(listOf(Color(0xffc95a19), Color(0xfffc7222)))
        } else {
            Brush.verticalGradient(listOf(Color(0xff414141), Color(0xff505050)))
        }
        val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.21f)))
        val lit = if (highlight == Color.Unspecified) null else Brush.verticalGradient(
            listOf(androidx.compose.ui.graphics.lerp(highlight, Color.Black, 0.14f),
                androidx.compose.ui.graphics.lerp(highlight, Color.White, 0.07f))
        )
        val rimWidth = 0.85.dp.toPx()
        val shadow = 1.6.dp.toPx()
        onDrawWithContent {
            val amount = pressure.value
            val travel = if (reducedMotion) 0f else amount * depth * 0.76f
            val brightness = if (active) 1f else amount
            drawRoundRect(Color.Black.copy(alpha = 0.48f), Offset(0f, shadow * (1 - amount)), size, corner)
            drawRoundRect(if (lit != null) androidx.compose.ui.graphics.lerp(edge, highlight, 0.52f * brightness) else edge, Offset(0f, travel), Size(size.width, size.height - travel), corner)
            translate(top = travel) {
                drawRoundRect(paint, size = face, cornerRadius = corner)
                if (lit != null && brightness > 0f) {
                    drawRoundRect(lit, size = face, cornerRadius = corner, alpha = brightness)
                }
                drawRoundRect(
                    rim, Offset(rimWidth / 2, rimWidth / 2), Size(face.width - rimWidth, face.height - rimWidth),
                    corner, style = Stroke(rimWidth),
                )
                if (amount > 0f) {
                    drawRoundRect(Color.Black.copy(alpha = 0.17f * amount), size = face, cornerRadius = corner)
                }
            }
            translate(top = travel - depth / 2) { this@onDrawWithContent.drawContent() }
        }
    }.graphicsLayer {
        colorFilter = if (highlight != Color.Unspecified && (active || pressed)) {
            ColorFilter.tint(if (highlight.luminance() > 0.45f) Color.Black else Color.White)
        } else cap?.let { ColorFilter.tint(it.ink) }
    }
}
