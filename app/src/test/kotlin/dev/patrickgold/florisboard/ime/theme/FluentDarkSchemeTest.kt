package dev.patrickgold.florisboard.ime.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import org.florisboard.lib.snygg.SnyggStylesheet

class FluentDarkSchemeTest : FunSpec({
    test("Fluent dark reproduces the reference surfaces for the sampled Material You accent") {
        val colors = fluentDarkScheme(darkColorScheme(primaryContainer = Color(0xff494267)))
        colors.surfaceContainerLow shouldBe Color(0xff1c1b1f)
        colors.surfaceContainerHigh shouldBe Color(0xff312f38)
        colors.secondaryContainer shouldBe Color(0xff484458)
        colors.onSurface shouldBe Color.White
        val green = fluentDarkScheme(darkColorScheme(primaryContainer = Color(0xff226622)))
        (green.surfaceContainerHigh.green > green.surfaceContainerHigh.red) shouldBe true
    }

    test("both Fluent stylesheets parse with the new typography") {
        for (mode in listOf("dark", "light")) {
            val path = "src/main/assets/ime/theme/org.florisboard.themes.my/stylesheets/fluent_dynamic_$mode.json"
            SnyggStylesheet.fromJson(File(path).readText()).getOrThrow()
        }
    }
})
