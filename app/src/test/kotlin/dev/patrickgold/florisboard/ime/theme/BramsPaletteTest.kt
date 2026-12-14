package dev.patrickgold.florisboard.ime.theme

import dev.patrickgold.florisboard.ime.text.key.KeyCode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.florisboard.lib.snygg.SnyggStylesheet

class BramsPaletteTest : FunSpec({
    test("the complete collection loads on one Fluent stylesheet with a color for every key") {
        val dir = File("src/main/assets/ime/theme/org.florisboard.themes.brams")
        val manifest = Json.parseToJsonElement(dir.resolve("extension.json").readText()).jsonObject
        val data = dir.resolve("palettes.json").readText()
        val template = dir.resolve("stylesheets/fluent.json").readText()
        val configs = manifest.getValue("themes").jsonArray
        val ids = configs.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        ids.size shouldBe 127
        ids.toSet().size shouldBe ids.size
        ids.toSet() shouldBe Json.parseToJsonElement(data).jsonObject.keys
        val catalog = Json.parseToJsonElement(data).jsonObject
        configs.forEach { entry ->
            val config = entry.jsonObject
            config.getValue("stylesheet").jsonPrimitive.content shouldBe "stylesheets/fluent.json"
            val id = config.getValue("id").jsonPrimitive.content
            val palette = BramsPalette.read(catalog, id)
            SnyggStylesheet.fromJson(palette.applyTo(template)).getOrThrow()
            for (code in -300..127) palette.key(code)
            palette.key(KeyCode.ENTER).ink.alpha shouldBe 1f
            palette.key('a'.code) shouldBe palette.key('A'.code)
            listOf(KeyCode.SHIFT, KeyCode.VIEW_SYMBOLS, KeyCode.VIEW_CHARACTERS).forEach {
                palette.key(it) shouldBe palette.key(KeyCode.DELETE)
            }
            "qwertyuiopasdfghjklzxcvbnm".forEach { palette.key(it.code) shouldBe palette.key('q'.code) }
        }
    }
})
