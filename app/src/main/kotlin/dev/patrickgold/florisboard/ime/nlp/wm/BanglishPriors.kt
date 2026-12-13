package dev.patrickgold.florisboard.ime.nlp.wm

import java.nio.ByteBuffer

/** Sorted contextual counts. Only the two matching rows are decoded on a prediction request. */
internal class BanglishPriors private constructor(
    private val bytes: ByteArray,
    private val keys: Array<String>,
    private val offsets: IntArray,
) {
    fun blend(history: List<String>, neural: List<Pair<String, Double>>): List<Pair<String, Double>> {
        val last = history.lastOrNull()?.lowercase() ?: return emptyList()
        val previous = history.getOrNull(history.size - 2)?.lowercase()
        val scores = mutableMapOf<String, Double>()
        fun add(word: String, value: Double) {
            val folded = word.lowercase()
            val penalty = when {
                folded == last -> 0.12
                folded.length == 1 && folded !in setOf("a", "i", "o") -> 0.1
                else -> 1.0
            }
            scores[folded] = (scores[folded] ?: 0.0) + value * penalty
        }
        fun row(key: String, mass: Double) {
            val index = keys.binarySearch(key)
            if (index < 0) return
            val input = ByteBuffer.wrap(bytes).apply { position(offsets[index]) }
            // Reserve evidence for unlisted words and discount tiny contexts.
            val total = input.int + 40.0
            repeat(input.get().toInt()) {
                val length = input.get().toInt()
                val start = input.position()
                input.position(start + length)
                val frequency = input.short.toInt()
                add(bytes.decodeToString(start, start + length), mass * frequency / total)
            }
        }
        neural.forEach { (word, probability) -> add(word, probability * 0.55) }
        row(last, 0.20)
        if (previous != null) row("$previous $last", 0.25)
        return scores.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }
    }

    companion object {
        /** Big-endian SBN1. The generator limits contexts to 31 bytes and words to 15. */
        fun read(bytes: ByteArray): BanglishPriors? {
            if (bytes.size < 8) return null
            val input = ByteBuffer.wrap(bytes)
            if (input.int != 0x53424E31) return null
            val count = input.int
            if (count !in 1..65_535) return null
            val keys = Array(count) { "" }
            val offsets = IntArray(count)
            for (i in keys.indices) {
                if (!input.hasRemaining()) return null
                val keyLength = input.get().toInt()
                if (keyLength !in 1..31 || input.remaining() < keyLength + 5) return null
                val start = input.position()
                keys[i] = bytes.decodeToString(start, start + keyLength)
                if (i > 0 && keys[i - 1] >= keys[i]) return null
                input.position(start + keyLength)
                offsets[i] = input.position()
                var remainingCount = input.int
                val entries = input.get().toInt()
                if (remainingCount <= 0 || entries !in 1..8) return null
                repeat(entries) {
                    if (!input.hasRemaining()) return null
                    val length = input.get().toInt()
                    if (length !in 1..15 || input.remaining() < length + 2) return null
                    input.position(input.position() + length)
                    val frequency = input.short.toInt()
                    if (frequency !in 1..remainingCount) return null
                    remainingCount -= frequency
                }
            }
            return if (input.hasRemaining()) null else BanglishPriors(bytes, keys, offsets)
        }
    }
}
