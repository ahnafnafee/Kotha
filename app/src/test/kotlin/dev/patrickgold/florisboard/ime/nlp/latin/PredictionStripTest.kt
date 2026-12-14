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

package dev.patrickgold.florisboard.ime.nlp.latin

import dev.patrickgold.florisboard.ime.dictionary.PersonalSpellings
import dev.patrickgold.florisboard.ime.nlp.AutoCorrectConfidencePolicy
import dev.patrickgold.florisboard.ime.nlp.PhraseExtension
import dev.patrickgold.florisboard.ime.nlp.SwiftKeyCandidateRanker
import dev.patrickgold.florisboard.ime.nlp.SwiftKeyDecoderContext
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * The three slots for a typed word on the shipped English dictionary: left, middle, right. The middle is what
 * space commits, so a fix sits there with the typed word on its left, and an offer sits on the left of the typed
 * word.
 */
class PredictionStripTest : FunSpec({
    val shipped by lazy {
        runBlocking {
            LatinDictionaryStore(readAsset = LatinDictionaryAssetReader { path -> bundledAsset(path)?.readText() })
                .dictionaryForLanguage("en")
        }
    }

    fun candidates(typed: String, overlay: Map<String, Int> = emptyMap()) = LatinDictionarySuggester.suggest(
        rawWord = typed,
        dictionary = shipped,
        maxCandidateCount = 8,
        languageCode = "en",
        userOverlay = overlay,
    )

    fun strip(
        typed: String,
        overlay: Map<String, Int> = emptyMap(),
        autoCommitThreshold: Double? = AutoCorrectConfidencePolicy.DEFAULT_THRESHOLD,
    ): List<String> {
        val key = typed.lowercase()
        return SwiftKeyCandidateRanker.rank(
            context = SwiftKeyDecoderContext(
                currentWord = typed,
                maxCandidateCount = 8,
                typedWordKnown = overlay.containsKey(key) || shipped.frequencyFor(key) > 0.0,
                autoCommitThreshold = autoCommitThreshold,
            ),
            preferred = emptyList(),
            fallback = candidates(typed, overlay).map { suggestion ->
                WordSuggestionCandidate(
                    text = suggestion.text,
                    confidence = suggestion.confidence,
                    isEligibleForAutoCommit = suggestion.isEligibleForAutoCommit,
                )
            },
        ).take(3).map { it.text.toString() }
    }

    test("a word typed without its apostrophe gets the apostrophe form in the middle") {
        listOf(
            "dont" to "don't", "thats" to "that's", "cant" to "can't", "wont" to "won't", "im" to "I'm",
            "ive" to "I've", "hes" to "he's", "shes" to "she's", "youre" to "you're", "didnt" to "didn't",
            "theyd" to "they'd", "youll" to "you'll", "weve" to "we've", "todays" to "today's",
        ).forEach { (typed, form) -> strip(typed).take(2) shouldBe listOf(typed, form) }
        // The user's own word list having "dont" in it doesn't make it the better reading.
        strip("dont", overlay = mapOf("dont" to 40)).take(2) shouldBe listOf("dont", "don't")
        strip("Dont").take(2) shouldBe listOf("Dont", "Don't")
        strip("Im").take(2) shouldBe listOf("Im", "I'm")
    }

    test("with space committing nothing the typed word keeps the middle and the fix is the offer") {
        listOf("dont" to "don't", "im" to "I'm", "teh" to "the", "becuase" to "because").forEach { (typed, fix) ->
            strip(typed, autoCommitThreshold = null).take(2) shouldBe listOf(fix, typed)
        }
    }

    test("a real word keeps the middle and offers its apostrophe form on the left") {
        listOf(
            "its" to "it's", "well" to "we'll", "hell" to "he'll", "were" to "we're", "shell" to "she'll",
            "ill" to "I'll", "id" to "I'd", "wed" to "we'd", "shed" to "she'd", "lets" to "let's",
        ).forEach { (typed, form) -> strip(typed).take(2) shouldBe listOf(form, typed) }
        strip("Its").take(2) shouldBe listOf("It's", "Its")
        // Typing the plain word often doesn't wear the offer away.
        strip("its", overlay = mapOf("its" to 5000)).take(2) shouldBe listOf("it's", "its")
        strip("lets", overlay = mapOf("lets" to 5000)).take(2) shouldBe listOf("let's", "lets")
        candidates("its").none { it.isEligibleForAutoCommit } shouldBe true
    }

    test("apostrophe forms stay out where they would be noise") {
        listOf("cats" to "cat's", "days" to "day's", "years" to "year's", "ones" to "one's").forEach { (typed, form) ->
            candidates(typed).map { it.text } shouldNotContain form
        }
        listOf("WELL" to "WE'LL", "ID" to "I'D", "ITS" to "IT'S").forEach { (typed, form) ->
            candidates(typed).map { it.text } shouldNotContain form
        }
        candidates("the").map { it.text } shouldNotContain "they'd"
        candidates("they").map { it.text } shouldContain "they're"
        candidates("don").map { it.text } shouldContain "don't"
        // A word typed with its apostrophe is not offered to itself.
        candidates("don't").map { it.text.lowercase() } shouldNotContain "don't"
    }

    test("input that is no word gets no answer and no error") {
        listOf("", " ", "'", "''", "123", "abc123", "a-b", "x".repeat(300), "asdf".repeat(20), "don''t").forEach { typed ->
            strip(typed).forEach { candidate -> candidate.isNotBlank() shouldBe true }
        }
        candidates("x".repeat(300)).size shouldBe 0
        candidates("iwill").map { it.text } shouldContain "I will"
        candidates("i'l").map { it.text } shouldContain "I'll"
    }

    test("the strip keeps following a word it doesn't know") {
        // "bothered" is two edits from "kothared", but the word grows out of the user's own "kotha".
        val own = mapOf("kotha" to 30, "kothae" to 12, "kothar" to 9)
        val made = strip("kothared", overlay = own)
        made.size shouldBe 3
        made[1] shouldBe "kothared"
        candidates("kothared", own).none { it.isEligibleForAutoCommit } shouldBe true
        candidates("kothared", own).map { it.text } shouldContain "kothar"
        candidates("kothared", own).map { it.text } shouldContain "kothae"
        // Without their words it is a slip like any other.
        strip("kothared") shouldContain "bothered"

        strip("helloworld").take(2) shouldBe listOf("hello world", "helloworld")
        strip("hellowo")[1] shouldBe "hellowo"
        candidates("hellowo").map { it.text } shouldNotContain "hello wo"
        strip("definatley") shouldContain "definitely"
        // Letters that are near nothing still get the words their beginning pointed at, and never a commit.
        listOf("asdfghjkl", "thankyouverymuchindeed", "qwrtyplkj").forEach { typed ->
            val slots = strip(typed)
            slots.size shouldBe 3
            slots[1] shouldBe typed
            candidates(typed).none { it.isEligibleForAutoCommit } shouldBe true
        }
    }

    test("the word after the middle candidate extends it in the right slot") {
        val ranked = listOf("dont", "don't", "done").map { WordSuggestionCandidate(text = it, confidence = 0.9) }
        val extended = runBlocking {
            PhraseExtension.apply(ranked, typed = "dont") { word -> "know".takeIf { word == "don't" } }
        }
        extended.map { it.text.toString() } shouldBe listOf("dont", "don't", "don't know", "done")
        runBlocking { PhraseExtension.apply(ranked, typed = "dont") { null } } shouldBe ranked
    }

    test("an all-caps apostrophe word is not the spelling shown for the word") {
        val forms = PersonalSpellings(sequenceOf("DON'T", "Don't", "don't"))
        forms.saved("don't") shouldBe "Don't"
        forms.preferred("don't", common = true) shouldBe null
    }
})

private fun bundledAsset(path: String): File? {
    return listOf(
        File("src/main/assets/$path"),
        File("app/src/main/assets/$path"),
    ).firstOrNull { it.isFile }
}
