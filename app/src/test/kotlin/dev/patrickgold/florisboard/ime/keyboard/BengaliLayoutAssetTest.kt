package dev.patrickgold.florisboard.ime.keyboard

import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.lib.ext.ExtensionJsonConfig
import dev.patrickgold.florisboard.lib.io.loadJsonAsset
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import java.io.File

class BengaliLayoutAssetTest : FunSpec({
    val root = listOf(File("app/src/main/assets"), File("src/main/assets"))
        .first { it.isDirectory }.resolve("ime/keyboard/org.florisboard.layouts")
    val grids = mapOf(
        "probhat" to listOf("দধ ূঊ ীঈ রড় টঠ এঐ ুউ িই ওঔ পফ", "াঅ সষ ডঢ তথ গঘ হঃ জঝ কখ লং েো", "য়য শঢ় চছ আঋ বভ নণ মঙ ্।"),
        "jatiya" to listOf("ঙং যয় ডঢ পফ টঠ চছ জঝ হঞ গঘ ড়ঢ়", "ৃৗ ুূ িী বভ ্। াঅ কখ তথ দধ", "ঁঃ োৌ েৈ রল নণ সষ মশ"),
    )

    test("the existing Bengali grid and both fixed layouts are selectable") {
        val extension = loadJsonAsset(
            root.resolve("extension.json").readText(),
            KeyboardExtension.serializer(),
            ExtensionJsonConfig,
        ).getOrThrow()
        val layouts = extension.layouts.getValue(LayoutTypeId.CHARACTERS)
        for (id in listOf("bengali_bd", "bengali_probhat", "bengali_jatiya")) {
            val component = layouts.single { it.id == id }
            component.direction shouldBe "ltr"
            root.resolve(component.arrangementFile(LayoutType.CHARACTERS)).isFile shouldBe true
        }
    }

    for ((id, expected) in grids) {
        test("$id has the fixed unshifted and manual shift grids and both join controls") {
            val layout = loadJsonAsset<LayoutArrangement>(
                root.resolve("layouts/characters/bengali_$id.json").readText(),
            ).getOrThrow()
            val rows = layout.map { row ->
                row.map { key ->
                    val selector = key as ShiftStateSelector
                    val regular = selector.default as TextKeyData
                    val shift = selector.shiftedManual as TextKeyData
                    // Sentence capitalization must never change a Bengali letter.
                    selector.shiftedAutomatic shouldBe null
                    selector.shifted shouldBe null
                    selector.capsLock shouldBe shift
                    regular.label.single().code shouldBe regular.code
                    shift.label.single().code shouldBe shift.code
                    if (regular.label == "্") {
                        val popup = requireNotNull(regular.popup)
                        popup.relevant.map { (it as TextKeyData).code } shouldContainAll listOf(8204, 8205)
                    }
                    regular.label + shift.label
                }.joinToString(" ")
            }
            rows shouldBe expected
        }
    }
})
