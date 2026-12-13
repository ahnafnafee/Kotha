package dev.patrickgold.florisboard.ime.nlp.wm

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.text.Normalizer

class TypingPolicyTest : FunSpec({
    fun phrase(mode: TypingMode, text: String) =
        text.split(" ").joinToString(" ") { TypingPolicy.replacement(mode, it) ?: it }

    test("English and Banglish keep the literal spelling") {
        phrase(TypingMode.ENGLISH, "I am going home") shouldBe "I am going home"
        phrase(TypingMode.BANGLISH, "ami bashay jacchi") shouldBe "ami bashay jacchi"
        TypingPolicy.replacement(TypingMode.ENGLISH, "ami") shouldBe null
    }

    test("phonetic boundaries work with initial capitalization and informal spellings") {
        phrase(TypingMode.PHONETIC, "Ami bashay jacchi") shouldBe
            Normalizer.normalize("আমি বাসায় যাচ্ছি", Normalizer.Form.NFC)
        phrase(TypingMode.PHONETIC, "tmr") shouldBe "তোমার"
    }

    test("mixed leaves English words, acronyms and brand capitalization intact") {
        phrase(TypingMode.MIXED, "ami university te jacchi") shouldBe "আমি university তে যাচ্ছি"
        phrase(TypingMode.MIXED, "AMI tMr") shouldBe "AMI tMr"
    }

    test("never replace partial tokens or address fragments") {
        TypingPolicy.isStandalone("ami", "", "ami") shouldBe true
        TypingPolicy.isStandalone("she said (ami", ")", "ami") shouldBe true
        listOf("@ami", "www.ami", "me@ami", "foo_ami", "https://ami", "#ami", "sami").forEach {
            TypingPolicy.isStandalone(it, "", "ami") shouldBe false
        }
        listOf("r", ".net", "@example.org").forEach {
            TypingPolicy.isStandalone("ami", it, "ami") shouldBe false
        }
    }

    test("undo requires the original position, exact converted suffix and unchanged mode") {
        val mode = TypingMode.MIXED
        val edit = TypingEdit(mode, 2, "ami", "আমি", "!")
        edit.matchingSuffix(mode, 6, "a আমি!") shouldBe "আমি!"
        edit.matchingSuffix(mode, 7, "a আমি! ") shouldBe "আমি! "
        edit.matchingSuffix(mode, 7, "aa আমি!") shouldBe null
        edit.matchingSuffix(mode, 6, "a আমি?") shouldBe null
        edit.matchingSuffix(TypingMode.PHONETIC, 6, "a আমি!") shouldBe null
        edit.copy(restored = true).matchingSuffix(mode, 5, "a ami") shouldBe "ami"
        edit.copy(boundary = " ").matchingSuffix(mode, 7, "a আমি  ") shouldBe null
    }
})
