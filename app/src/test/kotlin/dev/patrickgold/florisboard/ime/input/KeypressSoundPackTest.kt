package dev.patrickgold.florisboard.ime.input

import dev.patrickgold.florisboard.ime.text.key.KeyCode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

class KeypressSoundPackTest : FunSpec({
    test("key groups keep modifiers separate from letters and special actions") {
        soundGroup(KeyCode.ENTER) shouldBe "enter"
        soundGroup(KeyCode.DELETE) shouldBe "back"
        soundGroup(KeyCode.SPACE) shouldBe "space"
        soundGroup(KeyCode.SHIFT) shouldBe "mod"
        soundGroup(KeyCode.TAB) shouldBe "mod"
        soundGroup(KeyCode.UNSPECIFIED) shouldBe "letter"
        soundGroup('a'.code) shouldBe "letter"
    }

    test("bundled pack variants match the expected key and release groups") {
        val root = listOf(File("src/main/assets/keypress"), File("app/src/main/assets/keypress")).first { it.isDirectory }
        val packs = KeypressSoundPack.entries.filter { it.bundled }
        root.listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet() shouldBe packs.map { it.name.lowercase() }.toSet()
        for (pack in packs) {
            val variants = mapOf("letter" to 4, "back" to 3, "space" to 3, "enter" to 3, "mod" to 2)
            val expected = buildSet {
                for ((key, count) in variants) {
                    for (i in 1..count) add("${key}_down_$i.wav")
                    if (pack.hasRelease) {
                        add("${key}_up_1.wav")
                        if (key == "letter") add("${key}_up_2.wav")
                    }
                }
            }
            val files = root.resolve(pack.name.lowercase()).listFiles()!!
            files.map { it.name }.toSet() shouldBe expected
            for (file in files) {
                file.inputStream().use { it.readNBytes(4).decodeToString() } shouldBe "RIFF"
            }
        }
    }
})
