package dev.patrickgold.florisboard.ime.nlp.latin

/** Combine next-word probabilities with repeat counts, keeping the phrase and its first word adjacent. */
internal object OfflineContinuations {
    suspend fun combine(
        forecast: OfflineEnglishModel.Forecast,
        pairs: List<Pair<String, Double>>,
        triples: List<Pair<String, Double>>,
        extension: suspend (String) -> Pair<String, Double>?,
    ): List<String> {
        val neural = forecast.alternatives
        val top = neural.first()
        val ranked = mutableListOf<String>()
        val personal = if (forecast.hasHistory) triples else pairs
        val first = personal.firstOrNull()
        // Import counts are logarithmic. A broad set of weak continuations
        // should not displace a confident neural prediction.
        val strongContext = triples.isNotEmpty() && (triples.size == 1 ||
            triples[0].second >= 8.5 && triples[0].second - triples[1].second >= 0.9)
        val strongPair = pairs.isNotEmpty() && (pairs.size == 1 || pairs.first().second >= 13.5 ||
            (pairs.first().second >= 12.5 && pairs.size < 8))
        // A unique, repeated triple is more specific than a word pair. Allow
        // it to beat a moderate neural guess, but never a confident one.
        val specificTriple = forecast.hasHistory && triples.size == 1 && triples.first().second >= 8.5
        val preferPersonal = first != null && (top.second < 0.15 || specificTriple && top.second < 0.40) &&
            (strongContext || triples.isEmpty() && strongPair)
        // Near-tied next words can swap on one tap. Prefer the branch with a
        // substantially stronger second word without overriding a clear win.
        var lead = if (preferPersonal) first.first else top.first
        var learned = if (preferPersonal || top.second >= 0.4) extension(lead) else null
        if (preferPersonal && !forecast.hasHistory) {
            for ((alternative, weight) in personal.drop(1).take(3)) {
                if (first.second - weight > 1.1) break
                val next = extension(alternative) ?: continue
                if (next.second >= 11.5 && next.second > (learned?.second ?: 0.0) + 1.5) {
                    lead = alternative
                    learned = next
                }
            }
        }
        val tail = when {
            !preferPersonal && forecast.extension != null -> forecast.extension
            learned != null && (learned.second >= 11.5 ||
                learned.second >= 7.5 && preferPersonal && personal.size == 1) -> learned.first
            else -> null
        }
        if (tail != null && !lead.equals(tail, true)) ranked.add("$lead $tail")
        ranked.add(lead)
        if (preferPersonal && !strongContext && personal.size > 1 &&
            tail == null && personal[1].second >= 12.5 &&
            personal.size < 8
        ) ranked.add(personal[1].first)
        if (top.second >= 0.4 && triples.isNotEmpty()) {
            triples.firstOrNull { candidate ->
                !candidate.first.equals(lead, true) && candidate.second >= 8.5 &&
                    neural.any { it.first == candidate.first }
            }?.let { ranked.add(it.first) }
        }
        ranked.addAll(neural.take(2).map { it.first })
        if (!preferPersonal && forecast.unknown && first != null && first.second >= 10.5 &&
            personal.size < 8 && first.second - (personal.getOrNull(1)?.second ?: 0.0) >= 0.9
        ) ranked.add(first.first)
        ranked.addAll(neural.map { it.first })
        ranked.addAll(personal.map { it.first })
        return ranked.distinctBy { it.lowercase() }
    }
}
