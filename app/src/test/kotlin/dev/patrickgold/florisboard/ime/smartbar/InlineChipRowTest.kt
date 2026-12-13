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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.patrickgold.florisboard.screenshot.RoborazziHostActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h640dp-xxhdpi", sdk = [35])
class InlineChipRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<RoborazziHostActivity>()

    @Test
    fun centersSingleChipInRemainingWidth() {
        show(1)
        assertEquals(bounds("slot").center, bounds("chip0").center)
    }

    @Test
    fun overflowingGroupStartsAtLeadingEdge() {
        show(3)
        assertEquals(bounds("slot").left, bounds("chip0").left)
    }

    private fun show(count: Int) {
        compose.setContent {
            Box(Modifier.size(320.dp, 48.dp).testTag("slot")) {
                InlineChipRow(Modifier, rememberScrollState()) {
                    repeat(count) { Box(Modifier.size(160.dp, 36.dp).testTag("chip$it")) }
                }
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
}
