/*
 * Copyright (C) 2026 SwiftFloris Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.dictionary

import kotlin.math.pow

internal object PersonalNgramRecency {
    private const val DAY_MS = 86_400_000.0
    private const val HALF_LIFE_DAYS = 21.0

    /**
     * How long an unused n-gram stays suggestible. Recency orders the suggestions; it doesn't
     * decide whether a phrase is remembered, so one typed twice isn't forgotten after a few
     * weeks away. LatinIME drops user-history entries after 300 idle days.
     */
    private const val MAX_IDLE_DAYS = 365.0

    /** Whether an n-gram last seen at [lastSeenMs] is still within memory. Legacy rows (0) are. */
    fun isRemembered(lastSeenMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (lastSeenMs <= 0L) return true
        return (nowMs - lastSeenMs).coerceAtLeast(0L).toDouble() / DAY_MS <= MAX_IDLE_DAYS
    }

    // A full import can give every old phrase a higher count than a new one. Give the
    // most recently used eighth of each table a week to earn repeat sightings.
    private fun <K> retain(
        keys: Set<K>, keep: Int, nowMs: Long, lastSeen: (K) -> Long, score: (K) -> Double,
    ): Set<K> {
        if (keep <= 0) return emptySet()
        if (keys.size <= keep) return keys.toSet()
        val ranked = keys.map { Triple(it, lastSeen(it), score(it)) }
        val recent = ranked.filter { it.second > 0L && nowMs - it.second in 0L..604_800_000L }
            .sortedWith(compareByDescending<Triple<K, Long, Double>> { it.second }.thenByDescending { it.third })
            .take(keep / 8)
            .mapTo(LinkedHashSet()) { it.first }
        for (entry in ranked.sortedWith(
            compareByDescending<Triple<K, Long, Double>> { it.third }.thenByDescending { it.second },
        )) {
            recent.add(entry.first)
            if (recent.size == keep) break
        }
        return recent
    }

    fun <K> keysToKeep(counts: Map<K, Int>, lastSeen: Map<K, Long>?, keep: Int, nowMs: Long): Set<K> =
        retain(counts.keys, keep, nowMs, { lastSeen?.get(it) ?: 0L }) {
            decayedScore(counts.getValue(it), lastSeen?.get(it) ?: 0L, nowMs)
        }

    fun contextsToKeep(
        counts: Map<String, Map<String, Int>>,
        lastSeen: Map<String, Map<String, Long>>,
        keep: Int,
        nowMs: Long,
    ): Set<String> = retain(counts.keys, keep, nowMs, { lastSeen[it]?.values?.maxOrNull() ?: 0L }) {
        totalScore(counts.getValue(it), lastSeen[it], nowMs)
    }

    /** Recency-weighted total of [counts], for ranking whole contexts against each other. */
    fun <K> totalScore(counts: Map<K, Int>, lastSeen: Map<K, Long>?, nowMs: Long): Double {
        return counts.entries.sumOf { decayedScore(it.value, lastSeen?.get(it.key) ?: 0L, nowMs) }
    }

    fun decayedScore(count: Int, lastSeenMs: Long, nowMs: Long = System.currentTimeMillis()): Double {
        if (count <= 0) return 0.0
        val safeLastSeen = lastSeenMs.takeIf { it > 0L } ?: nowMs
        val ageDays = ((nowMs - safeLastSeen).coerceAtLeast(0L).toDouble() / DAY_MS)
        val recency = 0.5.pow(ageDays / HALF_LIFE_DAYS)
        return count.toDouble() * recency
    }

    fun normalizedScore(
        count: Int,
        lastSeenMs: Long,
        maxScore: Double,
        nowMs: Long = System.currentTimeMillis(),
    ): Double {
        if (maxScore <= 0.0) return 0.0
        return (decayedScore(count, lastSeenMs, nowMs) / maxScore).coerceIn(0.0, 1.0)
    }
}
