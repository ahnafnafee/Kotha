package dev.patrickgold.florisboard.ime.nlp.latin

import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ContextScoresTest : FunSpec({
    val slots = listOf("left", "center", "third", "Riverstone").map {
        WordSuggestionCandidate(it, isModelContinuation = true)
    }
    val table = mapOf("third" to 0, "riverstone" to 1)
    test("projection can promote an approved alternative without moving quick insert") {
        ContextScores(table, byteArrayOf(70, 120), emptyMap()).rank(slots) shouldBe
            listOf(slots[0], slots[1], slots[3], slots[2])
    }
    test("weak margins and a protected third slot preserve the strip") {
        ContextScores(table, byteArrayOf(110, 120), emptyMap()).rank(slots) shouldBe slots
        val protected = slots.toMutableList().apply { this[2] = this[2].copy(isPersonalContinuation = true) }
        ContextScores(table, byteArrayOf(70, 120), emptyMap()).rank(protected) shouldBe protected
    }
    test("live dictionary evidence boosts an unseen continuation and forgetting removes that boost") {
        val pairs = listOf("Riverstone" to 6.0)
        val saved = ContextScores.personalWeights(pairs, emptyList()) { it == "riverstone" }
        val forgotten = ContextScores.personalWeights(pairs, emptyList()) { false }
        ContextScores(emptyMap(), null, saved).rank(slots)[2] shouldBe slots[3]
        ContextScores(emptyMap(), null, forgotten).rank(slots) shouldBe slots
    }
    test("specific phrases outweigh pairs and never inject text") {
        val local = ContextScores.personalWeights(
            listOf("riverstone" to 3.0), listOf("Riverstone" to 7.0, "absent" to 15.0),
        ) { false }
        local["riverstone"] shouldBe 42
        ContextScores(emptyMap(), null, local).rank(slots).toSet() shouldBe slots.toSet()
    }
})
