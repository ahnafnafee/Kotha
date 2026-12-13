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
import dev.patrickgold.florisboard.ime.nlp.latin.PreviousWords

internal object PersonalCompletions {
    suspend fun arrange(
        ranked: List<SuggestionCandidate>,
        typed: String,
        before: String,
        forms: PersonalSpellings,
        nextWords: Boolean,
        common: suspend (String) -> Boolean,
        continuations: suspend (String) -> List<String>,
        following: suspend (String, String) -> String?,
    ): List<SuggestionCandidate> {
        val caps = typed.length >= 2 && typed.all { it.isUpperCase() }
        val display = ranked.map { candidate ->
            val word = candidate.text.toString()
            if (caps || candidate !is WordSuggestionCandidate || word == typed || forms.saved(word) == null) {
                candidate
            } else {
                val cased = forms.preferred(word, common(word))
                if (cased == null || cased == word) candidate else candidate.copy(text = cased)
            }
        }
        if (typed.isNotEmpty() && (typed.length < 3 || !typed.all { it.isLetter() })) return display
        val email = forms.email(typed)?.let {
            WordSuggestionCandidate(it, isEligibleForUserRemoval = false, trailingSpacePolicy = CandidateTrailingSpacePolicy.NEVER)
        }
        val previous = if (typed.isEmpty()) PreviousWords.inSentence(before) else null
        val name = if (previous != null) {
            forms.saved(previous)?.takeIf { it == previous && (!common(it) || forms.email(it) != null) }
        } else if (!caps && typed.isNotEmpty()) {
            email?.let { forms.nameFromAddress(typed, it.text.toString()) }
                ?: display.asSequence().map { it.text.toString() }
                    .filter { it.length > typed.length && it.startsWith(typed, true) }
                    .mapNotNull { forms.saved(it) }
                    .firstOrNull { !common(it) || email?.text?.startsWith(it, true) == true }
        } else null
        val picks = mutableListOf<SuggestionCandidate>()
        if (email != null) {
            picks.add(email)
            if (name != null) picks.add(WordSuggestionCandidate(name))
        }
        if (name != null && nextWords) {
            // A saved first name plus a learned three-word path ending in a
            // saved proper noun is stronger evidence than a standalone article.
            for (middle in continuations(name)) {
                val end = following(name, middle) ?: continue
                val last = forms.preferred(end, common(end)) ?: continue
                val part = forms.saved(middle) ?: continue
                val context = previous?.let { NextWordSuggestionContext(it, PreviousWords.inSentence(before, 2)) }
                fun option(value: String) = WordSuggestionCandidate(
                    value, isEligibleForUserRemoval = false, nextWordContext = context, isPersonalContinuation = true,
                )
                if (previous != null) {
                    picks.add(option(part))
                    picks.add(option("$part $last"))
                } else {
                    if (email == null) {
                        display.firstOrNull { it.text.toString() == typed }?.let { picks.add(it) }
                        picks.add(option(name))
                    }
                    picks.add(option("$name $part"))
                }
                break
            }
        }
        if (picks.isEmpty()) return display
        if (email != null && picks.size == 1) {
            display.firstOrNull { it.text.toString().startsWith(typed, true) && it.text.length > typed.length }
                ?.let { picks.add(it) }
        }
        return (picks + display).distinctBy { it.text.toString().lowercase() }.take(8)
    }
}
