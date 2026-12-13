package dev.patrickgold.florisboard.ime.clipboard

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ScreenshotHistoryTest : FunSpec({
    val first = ScreenshotFile("first", 12, "image/png")
    val second = ScreenshotFile("second", 12, "image/webp")
    val latest = ScreenshotFile("third", 30, "image/jpeg")
    test("ignores historical images, non-images and repeated notifications") {
        sequenceOf(first, second, first, latest, latest, latest.copy(id = "video", mime = "video/mp4"))
            .pendingScreenshots(15, emptySet(), 20) shouldBe listOf(latest)
    }
    test("two screenshots in one timestamp bucket are each recorded once") {
        sequenceOf(latest, second, first, second)
            .pendingScreenshots(12, setOf(first.fingerprint), 20) shouldBe listOf(second, latest)
    }
    test("only the newest clips up to the history limit are cloned, oldest first") {
        sequenceOf(latest, first, second).pendingScreenshots(0, emptySet(), 2) shouldBe listOf(second, latest)
    }
})
