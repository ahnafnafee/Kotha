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

package dev.patrickgold.florisboard.ime.nlp.latin

/** Casing for next-word predictions, which carry whatever case the word was learned in. */
internal object SentenceCase {
    /**
     * Capitalizes [prediction] at a sentence start. Elsewhere, a word learned at the start of a
     * sentence ("The") goes back to lowercase when [isKnownLowercase] knows the lowercase form,
     * so names and acronyms ("Ahmed", "GMU") keep their capitals.
     */
    fun apply(prediction: String, textBeforeCursor: String, isKnownLowercase: (String) -> Boolean): String {
        if (prediction.isEmpty()) return prediction
        val sentenceStart = textBeforeCursor.isBlank() ||
            textBeforeCursor.trimEnd().lastOrNull()?.let { it == '.' || it == '!' || it == '?' || it == '\n' } == true
        return prediction.split(' ').mapIndexed { i, word ->
            when {
                word.equals("i", ignoreCase = true) -> "I"
                word.startsWith("i'", ignoreCase = true) -> "I" + word.drop(1)
                i == 0 && sentenceStart -> word.replaceFirstChar { it.uppercaseChar() }
                else -> midSentence(word, isKnownLowercase)
            }
        }.joinToString(" ")
    }

    private fun midSentence(word: String, isKnownLowercase: (String) -> Boolean): String {
        if (word.isEmpty() || !word[0].isUpperCase() || word.drop(1).any { it.isUpperCase() }) return word
        val lower = word.replaceFirstChar { it.lowercaseChar() }
        return if (isKnownLowercase(lower)) lower else word
    }
}
