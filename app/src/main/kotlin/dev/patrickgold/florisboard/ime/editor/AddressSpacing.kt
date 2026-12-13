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

package dev.patrickgold.florisboard.ime.editor

/** Local punctuation hints only. No lookup, history, or list of personal addresses. */
internal object AddressSpacing {
    private val suffixes = setOf(
        "com", "org", "net", "edu", "gov", "mil", "int", "io", "dev", "app", "ai", "xyz",
        "uk", "us", "ca", "au", "de", "fr", "jp", "bd", "info", "tech", "online", "site",
        "cloud", "blog", "shop", "biz", "tv", "gg", "co", "nz",
    )

    fun isAddress(before: String): Boolean {
        val token = before.takeLast(320).takeLastWhile { !it.isWhitespace() && it !in "<>()[]" }
        if (token.isEmpty()) return false
        val at = token.lastIndexOf('@')
        if (at > 0 || token.startsWith("www", ignoreCase = true) &&
            (token.length == 3 || token[3] == '.')) return true
        if (token.startsWith("https://", true) || token.startsWith("http://", true) ||
            token.startsWith("ftp://", true)) return true
        val host = token.substringBefore('/').substringBefore('?').substringBefore('#')
        return '.' in host && host.substringAfterLast('.').lowercase() in suffixes
    }

    // Track only the current IME-inserted space and subsequent keystrokes. A manual
    // space, edit, selection or change of editor must never trigger a rewrite.
    data class PendingDot(
        val afterDot: Int,
        val typed: String = "",
        val automaticCapital: Boolean = false,
        val joined: Boolean = false,
    ) {
        val tail get() = if (!joined) " " + typed else if (automaticCapital) {
            typed.replaceFirstChar { it.lowercaseChar() }
        } else typed

        fun advance(before: String, cursor: Int, key: String, autoShift: Boolean): PendingDot? {
            if (cursor != afterDot + tail.length || !before.endsWith("." + tail)) return null
            if (typed.length >= 64 || key.length != 1) return null
            val c = key[0]
            if (c == '@' && typed.isNotEmpty()) return copy(typed = typed + key, joined = true)
            if (c !in 'a'..'z' && c !in 'A'..'Z' && c !in '0'..'9' && c !in "_-+") return null
            val next = typed + key
            // A longer ordinary word (e.g. Company) can disprove a tentative .com.
            return copy(
                typed = next,
                automaticCapital = automaticCapital || (typed.isEmpty() && autoShift && c.isUpperCase()),
                joined = next.lowercase() in suffixes,
            )
        }
    }
}
