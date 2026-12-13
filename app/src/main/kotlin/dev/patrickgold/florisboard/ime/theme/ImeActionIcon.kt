package dev.patrickgold.florisboard.ime.theme

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing

/** Set the vector viewport before Snygg inherits the surrounding text size. Touch targets stay unchanged. */
@Composable
internal fun Modifier.imeActionIcon(fallback: Dp? = null, height: Dp = FlorisImeSizing.smartbarHeight): Modifier =
    when {
        isFluentTheme() -> size(minOf(24.dp, height * 0.5f))
        fallback != null -> size(fallback)
        else -> this
    }
