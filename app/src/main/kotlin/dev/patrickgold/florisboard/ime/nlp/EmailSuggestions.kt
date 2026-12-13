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

import android.content.Context
import java.io.File

/** Address completions for email fields: saved addresses first, then domain completions. */
internal object EmailSuggestions {
    val COMMON_DOMAINS = listOf("gmail.com", "outlook.com", "yahoo.com", "hotmail.com", "icloud.com", "proton.me")
    private val SEPARATORS = charArrayOf(' ', '\n', '\t', ',', ';')

    /** The address being typed: everything after the last recipient separator. */
    fun token(textBeforeCursor: CharSequence): String =
        textBeforeCursor.substring(textBeforeCursor.lastIndexOfAny(SEPARATORS) + 1)

    fun suggest(token: String, known: List<String>, max: Int = 3): List<String> {
        val out = LinkedHashSet<String>()
        known.filterTo(out) { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }
        val at = token.indexOf('@')
        if (token.isNotEmpty() && at != 0 && token.indexOf('@', at + 1) < 0) {
            val local = if (at < 0) token else token.substring(0, at)
            val domainPrefix = if (at < 0) "" else token.substring(at + 1).lowercase()
            (known.map { it.substringAfter('@').lowercase() } + COMMON_DOMAINS).distinct()
                .filter { it.startsWith(domainPrefix) && it != domainPrefix }
                .mapTo(out) { "$local@$it" }
        }
        return out.take(max)
    }

    /** The strip's middle slot is the main pick, so the best address goes there. */
    fun forStrip(ranked: List<String>): List<String> =
        if (ranked.size < 2) ranked else listOf(ranked[1], ranked[0]) + ranked.drop(2)
}

/** Addresses the user typed into email fields, newest first. Kept on device only, outside backups. */
internal class EmailAddressStore(dir: File) {
    private val file = File(dir, "email_addresses.txt")
    @Volatile private var cache: List<String>? = null

    fun list(): List<String> = cache ?: runCatching { file.readLines().filter { it.isNotBlank() } }
        .getOrDefault(emptyList()).also { cache = it }

    @Synchronized
    fun learn(text: CharSequence) {
        val found = ADDRESS.findAll(text).map { it.value.lowercase() }.toList()
        if (found.isEmpty()) return
        val updated = (found + list()).distinct().take(MAX)
        if (updated == cache) return
        cache = updated
        runCatching { file.writeText(updated.joinToString("\n")) }
    }

    @Synchronized
    fun clear() {
        cache = emptyList()
        file.delete()
    }

    companion object {
        @Volatile private var instance: EmailAddressStore? = null

        fun get(context: Context): EmailAddressStore = instance ?: synchronized(this) {
            instance ?: EmailAddressStore(context.applicationContext.noBackupFilesDir).also { instance = it }
        }

        const val MAX = 20
        private val ADDRESS = Regex("""[^\s,;<>()"@]+@[^\s,;<>()"@]+\.[A-Za-z]{2,}""")
    }
}
