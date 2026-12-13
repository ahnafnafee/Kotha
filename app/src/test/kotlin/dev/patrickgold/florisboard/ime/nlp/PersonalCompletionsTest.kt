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

package dev.patrickgold.florisboard.ime.nlp

import dev.patrickgold.florisboard.ime.dictionary.PersonalSpellings
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class PersonalCompletionsTest : FunSpec({
    val email = "miran.team@example.org"
    val forms = PersonalSpellings(sequenceOf("Miran", "miran", "de", "De", "DE", "Voss", email, "GitLab", "eBay", "NASA"))
    suspend fun predict(prefix: String, before: String, vararg words: String) = PersonalCompletions.arrange(
        words.map { WordSuggestionCandidate(it) }, prefix, before, forms, true,
        common = { it.lowercase() == "de" },
        continuations = { if (it == "Miran") listOf("de") else emptyList() },
        following = { a, b -> if (a == "Miran" && b == "de") "voss" else null },
    )

    test("show the saved address beside the name without auto committing it") {
        val result = predict("mira", "mira", "mira", "mirror")
        result.take(3).map { it.text } shouldBe listOf(email, "Miran", "Miran De")
        result.first().isEligibleForAutoCommit shouldBe false
        result.first().trailingSpacePolicy shouldBe CandidateTrailingSpacePolicy.NEVER
        forms.email("mir") shouldBe null
    }

    test("capitalize the ambiguous middle word only along a learned name path") {
        predict("", "hello Miran ", "de", "other").take(2).map { it.text } shouldBe listOf("De", "De Voss")
        predict("", "hello ", "de").first().text shouldBe "de"
    }

    test("preserve brand spelling and acronyms mid sentence") {
        predict("", "use ", "gitlab", "ebay", "nasa").map { it.text } shouldBe listOf("GitLab", "eBay", "NASA")
    }
})
