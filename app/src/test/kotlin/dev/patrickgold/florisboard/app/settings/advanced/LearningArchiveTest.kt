package dev.patrickgold.florisboard.app.settings.advanced

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.security.GeneralSecurityException

class LearningArchiveTest : FunSpec({
    val payload = "sample data বাংলা".toByteArray()
    val password = "test only".toCharArray()

    test("encryption mode cannot silently downgrade or mix archive formats") {
        val clear = LearningArchive.seal(payload, null)
        val encrypted = LearningArchive.seal(payload, password)
        shouldThrow<IllegalArgumentException> { LearningArchive.open(clear, password) }
        shouldThrow<IllegalArgumentException> { LearningArchive.open(encrypted, null) }
        shouldThrow<IllegalArgumentException> { LearningArchive.seal(payload, charArrayOf()) }
    }

    test("portable copies use independent salts and nonces") {
        val a = LearningArchive.seal(payload, password)
        val b = LearningArchive.seal(payload, password)
        a.contentEquals(b) shouldBe false
        LearningArchive.open(LearningArchive.read(a.inputStream()), password).contentEquals(payload) shouldBe true
    }

    test("reject an incorrect password, a modified ciphertext and a truncated file") {
        val a = LearningArchive.seal(payload, password)
        shouldThrow<GeneralSecurityException> { LearningArchive.open(a, "other".toCharArray()) }
        a[a.lastIndex] = a.last().inc()
        shouldThrow<GeneralSecurityException> { LearningArchive.open(a, password) }
        shouldThrow<IllegalArgumentException> { LearningArchive.open(a.copyOf(10), password) }
    }
})
