/*
 * Copyright (C) 2022-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.smartbar.quickaction

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.ime.nlp.NlpInlineAutofill
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.profile.PerAppGestureSet
import dev.patrickgold.florisboard.ime.profile.PerAppKeyboardProfiles
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.collectAsState
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggText

@Composable
private fun OverflowShortcut(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = overflowColors()
    Row(
        modifier = modifier.clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = colors.foreground)
        SnyggText(
            text = label,
            colorOverride = colors.foreground,
            fontSizeOverride = 13.sp,
            shrinkToFitMinScale = 0.8f,
        )
    }
}

@Composable
fun QuickActionsOverflowPanel() {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()

    val inlineSuggestions by NlpInlineAutofill.suggestions.collectAsState()
    val actionArrangement by prefs.smartbar.actionArrangement.collectAsState()
    val perAppProfilesEnabled by prefs.smartbar.perAppProfilesEnabled.collectAsState()
    val perAppKeyboardProfiles by prefs.privacy.perAppKeyboardProfiles.collectAsState()
    val evaluator by keyboardManager.activeSmartbarEvaluator.collectAsState()
    val forcedGestureSet = remember(perAppKeyboardProfiles, evaluator.editorInfo.packageName) {
        PerAppKeyboardProfiles.resolve(
            rawJson = perAppKeyboardProfiles,
            packageName = evaluator.editorInfo.packageName,
        )?.gestureSet ?: PerAppGestureSet.FOLLOW_GLOBAL
    }
    val profiledActionArrangement = remember(
        actionArrangement,
        evaluator.editorInfo,
        perAppProfilesEnabled,
        forcedGestureSet,
    ) {
        SmartbarActionProfiles.apply(
            base = actionArrangement,
            editorInfo = evaluator.editorInfo,
            enabled = perAppProfilesEnabled,
            forcedGestureSet = forcedGestureSet,
        )
    }

    val dynamicActions = profiledActionArrangement.dynamicActions
    val dynamicActionsCountToShow = when {
        dynamicActions.isEmpty() -> 0
        else -> {
            (dynamicActions.size - keyboardManager.smartbarVisibleDynamicActionsCount).coerceIn(0, dynamicActions.size)
        }
    }
    val visibleActions = remember(profiledActionArrangement, dynamicActionsCountToShow) {
        profiledActionArrangement.dynamicActions.takeLast(dynamicActionsCountToShow)
    }

    SnyggBox(
        elementName = FlorisImeUi.SmartbarActionsOverflow.elementName,
        modifier = Modifier
            .fillMaxWidth()
            .height(FlorisImeSizing.keyboardUiHeight()),
    ) {
        LazyVerticalGrid(
            modifier = Modifier
                .fillMaxWidth(),
            columns = GridCells.Adaptive(80.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TypingModePicker()
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val dismiss = inlineSuggestions.isNotEmpty()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OverflowShortcut(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Lock,
                        label = stringRes(if (dismiss) R.string.autofill_dismiss else R.string.autofill_request),
                    ) {
                        keyboardManager.activeState.isActionsOverflowVisible = false
                        if (dismiss) {
                            NlpInlineAutofill.dismissForField()
                        } else if (!NlpInlineAutofill.restoreForField()) {
                            val accepted = FlorisImeService.currentInputConnection()
                                ?.performContextMenuAction(android.R.id.autofill)
                            if (accepted != true) {
                                Toast.makeText(context, R.string.autofill_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    OverflowShortcut(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Tune,
                        label = stringRes(R.string.quick_actions_overflow__customize_actions_button),
                    ) {
                        keyboardManager.activeState.isActionsEditorVisible = true
                    }
                }
            }
            items(visibleActions) { action ->
                QuickActionButton(
                    action = action,
                    evaluator = evaluator,
                    type = QuickActionBarType.INTERACTIVE_TILE,
                    iconModifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
