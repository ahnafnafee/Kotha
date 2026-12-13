package dev.patrickgold.florisboard.ime.nlp.latin

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class OfflineContinuationsTest : FunSpec({
    val fallback = OfflineEnglishModel.Forecast(
        listOf("a" to 0.08, "the" to 0.05, "and" to 0.04), null, true, false,
    )
    test("a strong local phrase stays adjacent to its single word") {
        OfflineContinuations.combine(fallback, listOf("blue" to 14.0), emptyList()) {
            "sky" to 12.0
        }.take(3) shouldBe listOf("blue sky", "blue", "a")
    }
    test("weak broad history leaves room for the neural fallback") {
        val pairs = List(8) { "word$it" to 10.0 }
        OfflineContinuations.combine(fallback, pairs, emptyList()) { null }.first() shouldBe "a"
    }
    test("an unrelated word before a familiar prefix changes the context") {
        OfflineContinuations.combine(fallback.copy(hasHistory = true), listOf("blue" to 14.0), emptyList()) {
            "sky" to 12.0
        }.first() shouldBe "a"
    }
    test("a strong unique triple beats a moderate guess even on the second step") {
        val forecast = fallback.copy(alternatives = listOf("again" to 0.24), hasHistory = true)
        OfflineContinuations.combine(forecast, emptyList(), listOf("garden" to 10.0)) {
            "gate" to 9.0
        }.take(2) shouldBe listOf("garden gate", "garden")
    }
    test("one weak extension cannot manufacture a phrase") {
        OfflineContinuations.combine(fallback, listOf("garden" to 12.0), emptyList()) {
            "gate" to 2.0
        }.first() shouldBe "garden"
    }
    test("a strong neural continuation takes precedence over a generic suffix") {
        val forecast = OfflineEnglishModel.Forecast(listOf("a" to 0.9), "book", false, true)
        OfflineContinuations.combine(forecast, emptyList(), emptyList()) { "car" to 16.0 }
            .take(2) shouldBe listOf("a book", "a")
    }
})
