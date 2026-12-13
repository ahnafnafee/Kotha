package dev.patrickgold.florisboard.ime.nlp.wm

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

class BengaliPhoneticTest : FunSpec({
    val engine = BengaliPhonetic
    beforeSpec {
        val asset = "src/main/assets/ime/bangla/phonetic.tsv"
        listOf(File(asset), File("app/$asset")).first { it.isFile }.inputStream().use { engine.load(it) }
    }

    test("chat aliases preserve preferred spelling and the literal reading") {
        val examples = mapOf(
            "ami" to "আমি", "valo" to "ভালো", "bhalo" to "ভালো", "achi" to "আছি",
            "achhi" to "আছি", "asi" to "আছি", "dhormo" to "ধর্ম", "porjonto" to "পর্যন্ত",
            "tmr" to "তোমার", "amk" to "আমাকে", "trpr" to "তারপর", "boltiso" to "বলতিছো",
            "plz" to "প্লিজ", "tk" to "টাকা", "akon" to "এখন", "tmi" to "তুমি",
            "porikkha" to "পরীক্ষা", "bondhu" to "বন্ধু", "bashay" to "বাসায়", "jacchi" to "যাচ্ছি",
        )
        examples.forEach { (latin, script) ->
            engine.candidates(latin).first() shouldBe BengaliRules.normalize(script)
            engine.recognizes(latin) shouldBe true
        }
        ("আসি" in engine.candidates("asi")) shouldBe true
    }
    test("mixed mode preserves English loanwords even though phonetic mode can convert them") {
        for (word in listOf("university", "actually", "meeting", "busy", "Hello", "I", "friends", "office")) {
            engine.recognizes(word) shouldBe false
        }
        engine.candidates("university").first() shouldBe "ইউনিভার্সিটি"
        engine.recognizes("te") shouldBe true
    }
    test("raw rules handle consonant clusters, capitals and independent vowels") {
        val examples = mapOf(
            "ami valO achi" to "আমি ভালো আছি", "shokti" to "শক্তি", "skul" to "স্কুল",
            "bondhu" to "বন্ধু", "onko" to "অঙ্ক", "shonkh" to "শঙ্খ", "Taka" to "টাকা",
            "dhorrmo" to "ধর্ম", "karryo" to "কার্য", "krripa" to "কৃপা", "rriN" to "ঋণ",
            "kya" to "ক্যা", "pi anO" to "পি আনো", "pianO" to "পিয়ানো", "k`s" to "কস",
            "ahsan" to "আহসান", "ca^d" to "চাঁদ", "123." to "১২৩।", "t,," to "ৎ",
        )
        examples.forEach { (latin, script) ->
            BengaliRules.transliterate(latin) shouldBe BengaliRules.normalize(script)
        }
    }
    test("a known stem takes a suffix and an ambiguous reading remains reachable") {
        engine.candidates("boigulote").first() shouldBe "বইগুলোতে"
        engine.candidates("bondhuderke").first() shouldBe "বন্ধুদেরকে"
        engine.candidates("boier").first() shouldBe "বইয়ের"
        engine.candidates("barir").first() shouldBe "বাড়ির"
        engine.candidates("ki").take(2) shouldBe listOf("কি", "কী")
    }
    test("prefix and reverse lookup provide Latin words for the neural predictor") {
        ("tomar" in engine.completions("toma")) shouldBe true
        ("তোমার" in engine.candidates("toma")) shouldBe true
        engine.romanize("আমি") shouldBe "ami"
        engine.romanize("ধর্ম") shouldBe "dhormo"
        engine.romanize("ভালো") shouldBe "bhalo"
        engine.romanize("আছি") shouldBe "achhi"
        engine.romanize("বাসায়") shouldBe "bashay"
        engine.romanize("বন্ধু") shouldBe "bondhu"
        engine.romanize("hello আমি ২টা।") shouldBe "hello ami 2ta."
        engine.candidates("") shouldBe emptyList()
        engine.completions("a".repeat(200)) shouldBe emptyList()
    }
})
