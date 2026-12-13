package dev.patrickgold.florisboard.ime.nlp.wm

import dev.patrickgold.florisboard.ime.nlp.NextWordSuggestionContext
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.latin.OfflineContinuations
import dev.patrickgold.florisboard.ime.nlp.latin.PreviousWords
import dev.patrickgold.florisboard.ime.text.key.KeyVariation
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MultilingualPredictionsTest : FunSpec({
    val router = MultilingualPredictions
    test("eight-word history preserves Bengali vowel marks, conjuncts, joiners and pending spaces") {
        PreviousWords.inSentence("আমি যাচ্ছি ") shouldBe "যাচ্ছি"
        PreviousWords.inSentence("আমি যাচ্ছি", 2) shouldBe "আমি"
        PreviousWords.inSentence("শক্তি র্‍যাব") shouldBe "র্‍যাব"
        PreviousWords.inSentence("আমি। তুমি", 2) shouldBe null
        val sample = "another sentence. one two three four five six seven আমি তুমি"
        val expected = listOf("two", "three", "four", "five", "six", "seven", "ami", "tumi")
        router.context(sample, TypingMode.MIXED) shouldBe expected
        router.context("$sample ", TypingMode.MIXED) shouldBe expected
    }
    test("recent Banglish routes a code switch, sentence end resets it") {
        router.bilingual(TypingMode.MIXED, "ami university te") shouldBe true
        router.bilingual(TypingMode.MIXED, "আপনি university") shouldBe true
        router.bilingual(TypingMode.MIXED, "tumi. university") shouldBe false
        router.bilingual(TypingMode.ENGLISH, "ami tumi") shouldBe false
        router.bilingual(TypingMode.BANGLISH, "university") shouldBe true
    }
    test("address fragments, other language layouts and password inputs bypass the extra route") {
        router.eligible("en", KeyVariation.NORMAL, "mail me at my@host") shouldBe false
        router.eligible("en", KeyVariation.NORMAL, "example.org") shouldBe false
        router.eligible("bn", KeyVariation.PASSWORD, "ami") shouldBe false
        router.eligible("fr", KeyVariation.NORMAL, "ami") shouldBe false
        router.eligible("bn", KeyVariation.NORMAL, "ami") shouldBe true
    }
    test("noise, repetitions, duplicate phonetic spellings and invalid weights cannot crowd out a word") {
        val noisy = listOf("k" to .5, "ki" to .12, "kore" to .1, "bhalo" to .07, "valo" to .04, "x" to Double.NaN)
        router.forecastOf(noisy, listOf("tumi", "ki"), true)?.alternatives shouldBe
            listOf("kore" to .1, "bhalo" to .07)
        router.forecastOf(listOf("kaj" to .15, "kaaj" to .08, "k" to .02), listOf("te"), true)
            ?.alternatives shouldBe listOf("kaj" to .15)
        router.forecastOf(listOf("a" to .3, "I" to .1), listOf("am"), false)?.alternatives shouldBe
            listOf("a" to .3, "I" to .1)
    }
    test("a weak beam leaves a unique repeated personal continuation in the lead") {
        val beam = router.forecastOf(listOf("kore" to .08, "bolcho" to .03), listOf("tumi", "ki"), true)!!
        OfflineContinuations.combine(beam, emptyList(), listOf("koro" to 13.0)) { null }.first() shouldBe "koro"
    }
    test("models time out cleanly and engine loading errors leave the fallback available") {
        router.bounded(5) { delay(5000); listOf("late" to .8) } shouldBe emptyList()
        router.bounded(1000) { throw UnsatisfiedLinkError() } shouldBe emptyList()
    }
    test("a request canceled at an editor boundary cannot start a native prediction") {
        var called = false
        coroutineScope {
            launch {
                cancel()
                router.bounded(500) {
                    called = true
                    emptyList()
                }
            }
        }
        called shouldBe false
    }
    test("typed Banglish stays Latin, phonetic spelling can be selected by either script") {
        val labels = router.present(TypingMode.PHONETIC, "tmr", emptyList()).map { it.text.toString() }
        labels.take(2) shouldBe listOf("tmr", "তোমার")
        router.present(TypingMode.BANGLISH, "tmr", emptyList()).none {
            it.text.any { c -> c in '\u0980'..'\u09ff' }
        } shouldBe true
    }
    test("mixed next-word suggestions preserve their learning keys and leave English alone") {
        val options = listOf("university", "jacchi", "te").map {
            WordSuggestionCandidate(it, nextWordContext = NextWordSuggestionContext("ami"))
        }
        val labels = router.present(TypingMode.MIXED, "", options)
        labels.map { it.text.toString() } shouldBe listOf("university", "যাচ্ছি", "তে")
        (labels[1] as WordSuggestionCandidate).nextWordContext?.sourceWord shouldBe "jacchi"
    }
})
