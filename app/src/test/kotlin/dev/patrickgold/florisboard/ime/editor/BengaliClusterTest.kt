package dev.patrickgold.florisboard.ime.editor

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BengaliClusterTest : FunSpec({
    test("backspace extends a short ICU boundary across a Bengali conjunct") {
        listOf("ক্ষি", "জ্ঞ", "ক্\u200dষ", "ক্তি", "স্ত্র", "ক্", "কি").forEach { cluster ->
            BengaliCluster.deleteLength("শ$cluster", 1) shouldBe cluster.length
        }
    }

    test("a non-joiner stops the conjunct and other ICU boundaries survive") {
        BengaliCluster.deleteLength("ক্\u200cষ", 1) shouldBe 1
        BengaliCluster.deleteLength("আমি!", 1) shouldBe 1
        BengaliCluster.deleteLength("x👩‍💻", 5) shouldBe 5
        BengaliCluster.deleteLength("", 0) shouldBe 0
    }
})
