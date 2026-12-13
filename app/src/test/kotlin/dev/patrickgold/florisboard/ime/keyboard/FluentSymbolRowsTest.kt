package dev.patrickgold.florisboard.ime.keyboard

import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.math.abs

class FluentSymbolRowsTest : FunSpec({
    test("symbol pages share four rows with the same total width and bottom corner keys") {
        for (more in listOf(false, true)) {
            val rows = fluentSymbolRows(TextKeyData(code = KeyCode.ENTER), more)
            rows.size shouldBe 4
            rows.forEach { row ->
                (abs(row.sumOf { it.layoutWidth!!.toDouble() } - 10.0) < 0.001) shouldBe true
            }
            val keys = rows.map { row -> row.map { (it.data as TextKeyData).code } }
            keys[2].first() shouldBe if (more) KeyCode.VIEW_SYMBOLS else KeyCode.VIEW_SYMBOLS2
            keys[2].last() shouldBe KeyCode.DELETE
            keys.last().first() shouldBe KeyCode.VIEW_CHARACTERS
            keys.last().last() shouldBe KeyCode.ENTER
            keys.last().count { it == KeyCode.SPACE } shouldBe 1
            if (more) {
                keys.first() shouldBe "£€¥¢©®™~¿".map { it.code }
                keys[1].first() shouldBe KeyCode.TAB
                keys[2].subList(1, 8) shouldBe "\u0060;÷\\|¦¬".map { it.code }
                keys.last().subList(2, 6) shouldBe "×§¶°".map { it.code }
            }
        }
    }
})
