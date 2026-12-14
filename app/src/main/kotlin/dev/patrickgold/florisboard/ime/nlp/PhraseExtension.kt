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

/**
 * The right slot's two-word offer while a word is typed: the middle word, which space is about to commit, with
 * the word the user most often types after it ("don't know" beside "don't"). SwiftKey extends only its top
 * prediction this way, and only by a word the user has typed there several times.
 */
internal object PhraseExtension {
    suspend fun apply(
        ranked: List<SuggestionCandidate>,
        typed: String,
        following: suspend (String) -> String?,
    ): List<SuggestionCandidate> {
        if (typed.isBlank() || ranked.size < 2) return ranked
        val middle = ranked[1] as? WordSuggestionCandidate ?: return ranked
        val word = middle.text.toString()
        if (word.any { !it.isLetter() && it != '\'' }) return ranked
        val next = following(word)?.takeIf { it.isNotBlank() } ?: return ranked
        // The store keeps words in lower case; the pronoun is the one it can't.
        val phrase = "$word " + if (next == "i" || next.startsWith("i'")) next.replaceFirstChar { it.uppercase() } else next
        if (ranked.any { it.text.toString().equals(phrase, ignoreCase = true) }) return ranked
        val extension = WordSuggestionCandidate(
            text = phrase,
            confidence = middle.confidence,
            isEligibleForUserRemoval = false,
            sourceProvider = middle.sourceProvider,
        )
        return ranked.take(2) + extension + ranked.drop(2)
    }
}
