package dev.patrickgold.florisboard.ime.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal val LocalBramsPalette = staticCompositionLocalOf<BramsPalette?> { null }

/** Fixed QWERTY color slots. The keyboard layout and touch bounds remain independent of the theme. */
class BramsPalette private constructor(private val tokens: JsonObject, private val caps: List<Cap>) {
    data class Cap(val top: Color, val bottom: Color, val edge: Color, val ink: Color)

    val accent = color(tokens.getValue("--primary").jsonPrimitive.content)

    fun applyTo(template: String): String {
        val sheet = Json.parseToJsonElement(template).jsonObject
        val defines = JsonObject(sheet.getValue("@defines").jsonObject + tokens)
        return JsonObject(sheet + ("@defines" to defines)).toString()
    }

    fun key(code: Int): Cap {
        val c = code.toChar().lowercaseChar()
        val index = when (code) {
            KeyCode.ENTER, KeyCode.SHIFT, KeyCode.CAPS_LOCK,
            KeyCode.VIEW_SYMBOLS, KeyCode.VIEW_SYMBOLS2, KeyCode.VIEW_CHARACTERS -> 28
            KeyCode.DELETE -> 27
            KeyCode.SPACE -> 26
            in 48..57 -> "1234567890".indexOf(c)
            in 33..126 -> letters.indexOf(c).takeIf { it >= 0 } ?: (code % 26)
            else -> 29
        }
        return caps[index]
    }

    companion object {
        internal const val EXTENSION = "org.florisboard.themes.brams"
        private const val letters = "qwertyuiopasdfghjklzxcvbnm"

        private fun color(hex: String) = Color(hex.removePrefix("#").toInt(16) or 0xff000000.toInt())

        internal fun read(catalog: JsonObject, id: String): BramsPalette {
            val data = catalog.getValue(id).jsonObject
            val caps = data.getValue("caps").jsonArray.map {
                val shades = it.jsonPrimitive.content.split(' ').map(::color)
                require(shades.size == 4)
                Cap(shades[0], shades[1], shades[2], shades[3])
            }
            require(caps.size == 30)
            // The letter slots were sampled from a photo, so a few (a, z) carry a color cast; letters share one cap.
            val letterCap = caps.take(26).groupingBy { it }.eachCount().maxBy { it.value }.key
            return BramsPalette(data.getValue("tokens").jsonObject, List(26) { letterCap } + caps.drop(26))
        }
    }
}
