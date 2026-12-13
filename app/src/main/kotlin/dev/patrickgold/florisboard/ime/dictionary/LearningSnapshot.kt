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

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Plaintext payload. The folder archive handles encryption and integrity checks. */
object LearningSnapshot {
    const val MAX_BYTES = 16 * 1024 * 1024
    private const val MAGIC = 0x53464C01 // SFL, version 1
    private const val MAX_WORDS = 150_000
    private const val MAX_LOCALES = 128
    private val safeTag = Regex("[A-Za-z0-9_-]{1,80}")

    private fun database() = checkNotNull(DictionaryManager.default().florisUserDictionaryDatabase()) {
        "Enable the SwiftFloris dictionary and check that it is available"
    }

    suspend fun capture(context: Context): ByteArray = withContext(Dispatchers.IO) {
        val bigrams = PersonalBigramStore.get(context)
        val trigrams = PersonalTrigramStore.get(context)
        encode(
            database().userDictionaryDao().queryAllReadOnlyTransaction(),
            listOf(
                LearningStore(bigrams.snapshotLocales(), bigrams::withLearningTables),
                LearningStore(trigrams.snapshotLocales(), trigrams::withLearningTables),
            ),
            DictionaryManager.default().pendingSnapshot(),
        )
    }

    suspend fun merge(context: Context, bytes: ByteArray): Int = withContext(Dispatchers.IO) {
        val db = database()
        val stores = listOf(
            LearningStore(emptyList(), PersonalBigramStore.get(context)::withLearningTables),
            LearningStore(emptyList(), PersonalTrigramStore.get(context)::withLearningTables),
        )
        decode(bytes, stores, DictionaryManager.default()::mergePending) { words ->
            var changed = 0
            db.inTransaction { changed = mergeWords(db.userDictionaryDao(), words) }
            if (changed > 0) UserDictionaryOverlay.get().clearAll()
            changed
        }
    }

    internal fun mergeWords(dao: UserDictionaryDao, words: List<UserDictionaryEntry>): Int {
        // Keep aliases distinct and never replace a local shortcut or local row ID.
        fun key(row: UserDictionaryEntry) = Triple(
            row.word, row.locale?.replace('-', '_')?.ifBlank { null }, row.shortcut?.ifBlank { null },
        )
        val existing = dao.queryAll().associateBy(::key)
        var changed = 0
        val strongest = words.groupingBy(::key).reduce { _, a, b -> if (a.freq >= b.freq) a else b }
        for ((identity, incoming) in strongest) {
            val local = existing[identity]
            if (local == null) {
                dao.insert(incoming.copy(id = 0, locale = identity.second))
            } else if (incoming.freq > local.freq) {
                dao.update(local.copy(freq = incoming.freq))
            } else {
                continue
            }
            changed++
        }
        return changed
    }

    internal suspend fun encode(words: List<UserDictionaryEntry>, stores: List<LearningStore>, pending: List<String> = emptyList()): ByteArray {
        require(words.size <= MAX_WORDS && stores.size == 2)
        val buffer = ByteArrayOutputStream()
        val out = DataOutputStream(buffer)
        out.writeInt(if (pending.isEmpty()) MAGIC else MAGIC + 1)
        if (pending.isNotEmpty()) {
            require(pending.size <= PendingLearnedWords.DEFAULT_MAX_ENTRIES)
            out.writeInt(pending.size)
            for (entry in pending) {
                validatePending(entry)
                out.writeUTF(entry)
            }
        }
        out.writeInt(words.size)
        for (row in words.sortedWith(compareBy({ it.locale }, { it.word }, { it.shortcut }, { it.freq }))) {
            require(row.word.isNotBlank() && row.freq in FREQUENCY_MIN..FREQUENCY_MAX)
            out.writeUTF(row.word)
            out.writeByte(row.freq)
            out.writeUTF(row.locale.orEmpty().replace('-', '_'))
            out.writeUTF(row.shortcut.orEmpty())
            require(buffer.size() <= MAX_BYTES)
        }
        for ((index, store) in stores.withIndex()) {
            require(store.tags.size <= MAX_LOCALES)
            out.writeInt(store.tags.size)
            for (tag in store.tags) {
                require(safeTag.matches(tag))
                out.writeUTF(tag)
                store.access(tag) { tables ->
                    out.writeTable(tables.learned, index)
                    out.writeTable(tables.rejected, index)
                    0
                }
            }
        }
        require(buffer.size() <= MAX_BYTES)
        return buffer.toByteArray()
    }

    private fun DataOutputStream.writeTable(table: LearningTable, index: Int) {
        writeInt(table.counts.size)
        for (prefix in table.counts.keys.sorted()) {
            validatePrefix(prefix, index)
            writeUTF(prefix)
            val words = table.counts.getValue(prefix)
            writeInt(words.size)
            for (word in words.keys.sorted()) {
                validateToken(word)
                writeUTF(word)
                writeShort(words.getValue(word))
                writeLong(table.times.getValue(prefix).getValue(word))
                require(size() <= MAX_BYTES)
            }
        }
    }

    private fun validatePending(entry: String) {
        require('\t' in entry && safeTag.matches(entry.substringBefore('\t')))
        validateToken(entry.substringAfter('\t'))
    }

    private fun validatePrefix(prefix: String, index: Int) {
        require(prefix.length <= 257)
        val parts = prefix.split('\u0000')
        require(parts.size == index + 1)
        parts.forEach(::validateToken)
    }

    private fun validateToken(token: String) {
        require(token.length in 1..128 && token.none { it.isISOControl() || it.isWhitespace() })
    }

    // Validate to EOF before changing any store. Replay the stream in a second pass
    // to avoid building a second in-memory copy of every phrase on large imports.
    internal suspend fun decode(
        bytes: ByteArray,
        stores: List<LearningStore>,
        applyPending: (List<String>) -> Int = { 0 },
        applyWords: (List<UserDictionaryEntry>) -> Int,
    ): Int {
        require(bytes.size <= MAX_BYTES && stores.size == 2)
        val input = DataInputStream(bytes.inputStream())
        val pending = when (input.readInt()) {
            MAGIC -> emptyList()
            MAGIC + 1 -> List(input.boundedCount(PendingLearnedWords.DEFAULT_MAX_ENTRIES)) {
                input.readUTF().also(::validatePending)
            }
            else -> throw IllegalArgumentException("Unsupported learning snapshot")
        }
        val words = List(input.boundedCount(MAX_WORDS)) {
            val word = input.readUTF()
            val freq = input.readUnsignedByte()
            require(word.isNotBlank() && freq in FREQUENCY_MIN..FREQUENCY_MAX)
            UserDictionaryEntry(0, word, freq, input.readUTF().ifEmpty { null }, input.readUTF().ifEmpty { null })
        }
        input.mark(bytes.size)
        input.readStores(null)
        require(input.read() == -1)
        input.reset()
        return applyWords(words) + input.readStores(stores) + applyPending(pending)
    }

    private fun DataInputStream.boundedCount(max: Int) = readInt().also { require(it in 0..max) }

    private suspend fun DataInputStream.readStores(stores: List<LearningStore>?): Int {
        var changed = 0
        repeat(2) { index ->
            val tags = mutableSetOf<String>()
            repeat(boundedCount(MAX_LOCALES)) {
                val tag = readUTF()
                require(safeTag.matches(tag) && tags.add(tag))
                if (stores == null) {
                    readTable(index, 1000, null)
                    readTable(index, 8, null)
                } else {
                    changed += stores[index].access(tag) { tables ->
                        readTable(index, 1000, tables.learned) +
                            readTable(index, 8, tables.rejected, tables.learned) +
                            tables.removeOutdatedRejections()
                    }
                }
            }
        }
        return changed
    }

    private fun DataInputStream.readTable(
        index: Int,
        maxCount: Int,
        table: LearningTable?,
        learned: LearningTable? = null,
    ): Int {
        var changed = 0
        repeat(boundedCount(50_000)) {
            val prefix = readUTF()
            validatePrefix(prefix, index)
            repeat(boundedCount(1024)) {
                val word = readUTF()
                validateToken(word)
                val count = readUnsignedShort()
                val timestamp = readLong()
                require(count in 1..maxCount && timestamp > 0)
                // Typing the phrase again clears the rejection in both stores.
                val accepted = learned?.times?.get(prefix)?.get(word) ?: 0L
                if (table != null && timestamp >= accepted && table.merge(prefix, word, count, timestamp)) changed++
            }
        }
        return changed
    }
}

internal class LearningStore(
    val tags: List<String>,
    val access: suspend (String, (LearningTables) -> Int) -> Int,
)

internal class LearningTables(val learned: LearningTable, val rejected: LearningTable) {
    fun removeOutdatedRejections(): Int {
        var removed = 0
        val contexts = rejected.counts.iterator()
        while (contexts.hasNext()) {
            val (prefix, words) = contexts.next()
            val accepted = learned.times[prefix] ?: continue
            val rejectedAt = rejected.times[prefix] ?: continue
            val keys = words.keys.iterator()
            while (keys.hasNext()) {
                val word = keys.next()
                if ((accepted[word] ?: 0L) > (rejectedAt[word] ?: 0L)) {
                    keys.remove()
                    rejectedAt.remove(word)
                    removed++
                }
            }
            if (words.isEmpty()) {
                contexts.remove()
                rejected.times.remove(prefix)
            }
        }
        return removed
    }
}

internal class LearningTable(
    val counts: MutableMap<String, MutableMap<String, Int>>,
    val times: MutableMap<String, MutableMap<String, Long>>,
    private val maxContexts: Int,
    private val maxNext: Int,
) {
    /** Replaying a snapshot must never count as another keystroke or evict a local phrase. */
    fun merge(prefix: String, word: String, count: Int, timestamp: Long): Boolean {
        if (prefix !in counts && counts.size >= maxContexts) return false
        val words = counts.getOrPut(prefix) { HashMap() }
        if (word !in words && words.size >= maxNext) return false
        val seen = times.getOrPut(prefix) { HashMap() }
        val localCount = words[word] ?: 0
        val localTime = seen[word] ?: 0L
        if (count <= localCount && timestamp <= localTime) return false
        words[word] = maxOf(localCount, count)
        seen[word] = maxOf(localTime, timestamp)
        return true
    }
}
