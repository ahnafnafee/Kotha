package dev.patrickgold.florisboard.ime.smartbar.quickaction

import android.widget.Toast
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.nlp.wm.TypingMode
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

internal data class OverflowColors(val foreground: Color, val accent: Color, val onAccent: Color) {
    val surface get() = foreground.copy(alpha = 0.09f)
}

@Composable
internal fun overflowColors(): OverflowColors {
    val fallback = MaterialTheme.colorScheme
    val key = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionKey.elementName)
    val button = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionsOverflowCustomizeButton.elementName)
    val accent = button.background(default = fallback.primary)
    return OverflowColors(
        foreground = key.foreground(default = fallback.onSurface),
        accent = if (accent.alpha < 0.5f) fallback.primary else accent,
        onAccent = if (accent.alpha < 0.5f) fallback.onPrimary else button.foreground(default = fallback.onPrimary),
    )
}

@Composable
internal fun OverflowHeading(modifier: Modifier, onClose: () -> Unit) {
    val colors = overflowColors()
    Row(modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        SnyggText(
            text = stringRes(R.string.typing_mode_picker),
            modifier = Modifier.weight(1f).padding(start = 6.dp).semantics { heading() },
            colorOverride = colors.foreground,
            fontSizeOverride = 15.sp,
            shrinkToFitMinScale = 0.8f,
        )
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, stringRes(R.string.action__close), tint = colors.foreground)
        }
    }
}

private val TypingMode.label: Int
    get() = when (this) {
        TypingMode.ENGLISH -> R.string.typing_mode_english
        TypingMode.BANGLISH -> R.string.typing_mode_banglish
        TypingMode.PHONETIC -> R.string.typing_mode_phonetic
        TypingMode.MIXED -> R.string.typing_mode_mixed
    }

/** Resolve tap versus hold before dispatching either action, so a hold never switches subtype. */
@Composable
internal fun typingModeGlobeModifier(
    action: QuickAction,
    languageLabel: String,
    canSwitchLanguage: Boolean,
    interactionSource: MutableInteractionSource,
): Modifier {
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val current by prefs.suggestion.typingMode.collectAsState()
    val feedback = LocalInputFeedbackController.current
    val pickerLabel = stringRes(R.string.typing_mode_picker)
    val selectedMode = stringRes(current.label)
    val tapLabel = if (canSwitchLanguage) languageLabel else pickerLabel
    fun dispatch(target: QuickAction) {
        target.onPointerDown(context)
        target.onPointerUp(context)
    }
    return Modifier
        .aspectRatio(1f)
        .semantics {
            contentDescription = tapLabel
            stateDescription = selectedMode
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            role = Role.Button,
            onClickLabel = tapLabel,
            onLongClickLabel = pickerLabel,
            onLongClick = { dispatch(ToggleOverflowPanelAction) },
            onClick = {
                feedback.keyPress()
                dispatch(if (canSwitchLanguage) action else ToggleOverflowPanelAction)
            },
        )
}

@Composable
internal fun TypingModePicker() {
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()
    val prefs by FlorisPreferenceStore
    val current by prefs.suggestion.typingMode.collectAsState()
    val feedback = LocalInputFeedbackController.current
    val scope = rememberCoroutineScope()
    val colors = overflowColors()
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Two columns keep the full phonetic label readable on narrow portrait keyboards.
        for (pair in TypingMode.entries.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (mode in pair) {
                    val active = current == mode
                    val label = stringRes(mode.label)
                    val foreground = if (active) colors.onAccent else colors.foreground
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) colors.accent else colors.surface)
                            .selectable(
                                selected = active,
                                role = Role.RadioButton,
                                onClick = {
                                    feedback.keyPress()
                                    scope.launch {
                                        if (!active) prefs.suggestion.typingMode.set(mode)
                                        keyboardManager.activeState.isActionsOverflowVisible = false
                                        if (!active) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.typing_mode_current, label),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                            )
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        if (active) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = foreground,
                                modifier = Modifier.padding(end = 4.dp).size(18.dp),
                            )
                        }
                        SnyggText(
                            text = label,
                            colorOverride = foreground,
                            fontSizeOverride = 14.sp,
                            shrinkToFitMinScale = 0.8f,
                        )
                    }
                }
            }
        }
    }
}
