package dev.patrickgold.florisboard.ime.dictionary

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln
import kotlin.math.roundToInt

/** Fluency v7 uses a length table and a depth-first tree of weighted word IDs. */
internal object SwiftKeyModel {
    data class Pattern(val words: List<String>, val weight: Int)

    fun decode(bytes: ByteArray, vocabulary: Set<String>): List<Pattern> {
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun expect(valid: Boolean) {
            if (!valid) throw DictionaryImportException("Unsupported or incomplete SwiftKey model.")
        }
        fun tag(value: String) {
            for (ch in value) expect(input.get().toInt() == ch.code)
        }
        fun skip(size: Int) {
            expect(size in 0..input.remaining())
            input.position(input.position() + size)
        }
        try {
            tag("flue")
            expect(input.int == input.remaining())
            skip(input.int)
            tag("flue")
            tag("voca")
            val vocabSize = input.int
            expect(vocabSize in 16..input.remaining())
            val vocabEnd = input.position() + vocabSize
            expect(input.int == 2 && input.short.toInt() == 0x0708)
            tag("voca")
            val dataSize = input.int
            var offset = input.position()
            skip(dataSize)
            val dataEnd = input.position()
            val size = input.int
            expect(size in 2..65536 && size <= input.remaining())
            val words = Array(size) { id ->
                val length = input.get().toInt() and 255
                expect(length <= dataEnd - offset)
                val decoded = ByteArray(length) { j ->
                    val mask = (length - id - 1) xor (173 * id * j)
                    (bytes[offset++].toInt() xor mask).toByte()
                }.decodeToString()
                if (decoded in vocabulary) PersonalNgramPersistence.normalizeToken(decoded) else ""
            }
            expect(offset == dataEnd)
            // This variant has one US English locale followed by one float per ID.
            skip(vocabEnd - 4 - size * 4 - 17 - input.position())
            expect(input.int == 1 && input.int == 5)
            tag("en_US")
            expect(input.int == size)
            skip(size * 4)
            tag("voca")
            tag("dmap")
            expect(input.int == input.remaining() - 4)
            skip(input.int)
            tag("dmap")
            val nodes = input.int
            expect(nodes in 1..500000 && input.remaining() == nodes * 8 + 12)
            val result = mutableListOf<Pattern>()
            val path = Array(4) { "" }
            var visited = 0
            fun children(depth: Int) {
                var previous = 0
                while (true) {
                    val id = input.short.toInt() and 65535
                    if (id == 0) return
                    visited++
                    expect(depth < path.size && id > previous && id < size && visited <= nodes)
                    previous = id
                    val weight = input.int
                    expect(weight >= 0)
                    path[depth] = words[id]
                    if (depth in 1..2 && weight > 0 && (0..depth).all { path[it].isNotEmpty() }) {
                        result.add(Pattern(path.take(depth + 1), weight))
                    }
                    children(depth + 1)
                }
            }
            children(0)
            expect(visited == nodes && input.short.toInt() == 0)
            tag("dmap")
            tag("flue")
            expect(!input.hasRemaining())
            if (result.isEmpty()) throw DictionaryImportException("No matching SwiftKey predictions.")
            return result.sortedByDescending { it.weight }
        } catch (_: java.nio.BufferUnderflowException) {
            throw DictionaryImportException("Incomplete SwiftKey model.")
        }
    }

    // SwiftKey weights are relative. Compress them into modest local learning counts.
    fun seed(
        patterns: List<Pattern>,
        table: MutableMap<String, MutableMap<String, Int>>,
        recency: MutableMap<String, MutableMap<String, Long>>,
        rejected: Map<String, Map<String, Int>>,
        maxContexts: Int,
        maxNext: Int,
        context: (List<String>) -> String?,
    ): Int {
        val now = System.currentTimeMillis()
        var added = 0
        for ((rank, pattern) in patterns.withIndex()) {
            val key = context(pattern.words) ?: continue
            val next = pattern.words.last()
            if (next in rejected[key].orEmpty()) continue
            if (key !in table && table.size >= maxContexts) continue
            val candidates = table.getOrPut(key) { HashMap() }
            if (next in candidates || candidates.size >= maxNext) continue
            candidates[next] = (2 + ln(pattern.weight.toDouble()).roundToInt()).coerceAtMost(24)
            // Break ties from log compression in the original weight order.
            recency.getOrPut(key) { HashMap() }[next] = now - rank
            added++
        }
        return added
    }
}
