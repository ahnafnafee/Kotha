package dev.patrickgold.florisboard.ime.nlp.wm

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class GemmaEngineTest : FunSpec({
    test("a new request can perform cleanup before the queued worker without a second reset") {
        val editor = GemmaEditorEpoch()
        val stale = editor.current
        var resets = 0
        editor.invalidate()
        editor.invalidate()
        (editor.current == stale) shouldBe false
        editor.applyPendingReset { resets++ }
        editor.applyPendingReset { resets++ }
        resets shouldBe 1
    }

    test("a boundary during cleanup stays pending") {
        val editor = GemmaEditorEpoch()
        var resets = 0
        editor.invalidate()
        editor.applyPendingReset {
            resets++
            editor.invalidate()
        }
        editor.applyPendingReset { resets++ }
        resets shouldBe 2
    }

    test("only the last eight words reach the model without trailing whitespace") {
        GemmaEngine.prompt("one two three four five six seven eight nine".split(" ")) shouldBe
            "two three four five six seven eight nine"
        GemmaEngine.prompt(emptyList()) shouldBe null
        GemmaEngine.prompt(listOf("a".repeat(65))) shouldBe null
    }
    test("whole words stay paired with their original probability") {
        val labels = "street\ndon't\nstreet\nhello".encodeToByteArray()
        GemmaEngine.parse(labels, doubleArrayOf(0.01, 0.03, 0.02, 0.04)) shouldBe
            listOf("hello" to 0.04, "don't" to 0.03, "street" to 0.02)
    }
    test("discard invalid labels and scores without shifting the others") {
        val labels = "first\n'\nwith space\nlast\nextra".encodeToByteArray()
        GemmaEngine.parse(labels, doubleArrayOf(Double.NaN, 1.0, 0.25, 0.5)) shouldBe listOf("last" to 0.5)
        GemmaEngine.parse(null, doubleArrayOf()) shouldBe emptyList()
    }
})
