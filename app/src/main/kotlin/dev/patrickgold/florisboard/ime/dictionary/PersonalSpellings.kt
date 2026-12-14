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

package dev.patrickgold.florisboard.ime.dictionary

import java.util.concurrent.ConcurrentHashMap

/** Keep original spelling separate from normalized n-gram keys and correction frequencies. */
internal class PersonalSpellings(words: Sequence<String>) {
    private val forms = ConcurrentHashMap<String, String>()
    private val lower = ConcurrentHashMap.newKeySet<String>()
    private val emails = ConcurrentHashMap<String, String>()

    init {
        words.forEach(::remember)
    }

    fun remember(word: String) {
        if (word.length !in 2..254) return
        val key = word.lowercase()
        if ('@' in word) {
            val host = word.substringAfter('@')
            if (word.indexOf('@') > 0 && '@' !in host && '.' in host &&
                !host.startsWith('.') && !host.endsWith('.') && word.none { it.isWhitespace() }) {
                emails.putIfAbsent(key, word)
            }
        } else if (word.length <= 64 && word.all { it.isLetter() || it == '-' || it == '\'' }) {
            if (word == key) lower.add(key)
            else forms.merge(key, word) { old, new ->
                // Prefer a mixed-case brand, then title case over an all-caps variant.
                if (priority(new) > priority(old)) new else old
            }
        }
    }

    /** Case is read from the letters: the apostrophe in "DON'T" must not make it a mixed-case brand. */
    private fun priority(word: String): Int {
        val letters = word.filter { it.isLetter() }
        return when {
            letters.all { it.isUpperCase() } -> 0
            letters.drop(1).any { it.isUpperCase() } -> 2
            else -> 1
        }
    }

    fun forget(word: String) {
        val key = word.lowercase()
        forms.remove(key)
        lower.remove(key)
        emails.remove(key)
    }

    fun email(prefix: String): String? {
        if (prefix.length < 4) return null
        val key = prefix.lowercase()
        return emails.entries.asSequence().filter { it.key.startsWith(key) }
            .minWithOrNull(compareBy({ it.key.length }, { it.key }))?.value
    }

    // A saved address can disambiguate a prefix even if the base model
    // filled all three slots with spelling corrections.
    fun nameFromAddress(prefix: String, address: String): String? {
        val local = address.substringBefore('@').takeWhile { it.isLetter() }
        for (length in minOf(local.length, 64) downTo prefix.length + 1) {
            saved(local.take(length))?.takeIf { it.first().isUpperCase() }?.let { return it }
        }
        return null
    }

    fun saved(word: String) = forms[word.lowercase()]

    fun preferred(word: String, common: Boolean): String? {
        val key = word.lowercase()
        val form = forms[key] ?: return null
        if (priority(form) == 2) return form
        if (common && (key in lower || form.length <= 2)) return null
        return form
    }
}
