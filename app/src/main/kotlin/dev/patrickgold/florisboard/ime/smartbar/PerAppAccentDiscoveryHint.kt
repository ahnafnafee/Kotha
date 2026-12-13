/*
 * Copyright (C) 2026 SwiftFloris Contributors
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

package dev.patrickgold.florisboard.ime.smartbar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.smartbar.quickaction.overflowColors
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.ime.theme.PerAppAccentDiscoveryHintState
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText

@Composable
fun PerAppAccentDiscoveryHint(modifier: Modifier = Modifier) {
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()
    val colors = overflowColors()

    fun dismiss() {
        scope.launch {
            prefs.theme.perAppAccentDiscoveryHintState.set(PerAppAccentDiscoveryHintState.DISMISSED)
        }
    }

    SnyggRow(
        elementName = FlorisImeUi.SmartbarCandidatesRow.elementName,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SnyggText(
            modifier = Modifier.weight(1.7f),
            text = stringRes(R.string.ime__per_app_accent_hint__message),
            colorOverride = colors.foreground,
            fontSizeOverride = 14.sp,
            shrinkToFitMinScale = 0.8f,
        )
        @Composable
        fun HintAction(label: Int, primary: Boolean, onClick: () -> Unit) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(vertical = 6.dp)
                    .clip(CircleShape)
                    .background(if (primary) colors.accent else colors.surface),
                contentAlignment = Alignment.Center,
            ) {
                SnyggText(
                    text = stringRes(label),
                    colorOverride = if (primary) colors.onAccent else colors.foreground,
                    fontSizeOverride = 14.sp,
                    shrinkToFitMinScale = 0.8f,
                )
            }
        }
        HintAction(R.string.ime__per_app_accent_hint__enable, primary = true) {
            scope.launch {
                prefs.theme.perAppAccentEnabled.set(true)
                prefs.theme.perAppAccentDiscoveryHintState.set(PerAppAccentDiscoveryHintState.DISMISSED)
            }
        }
        HintAction(R.string.ime__per_app_accent_hint__dismiss, primary = false, onClick = ::dismiss)
    }
}
