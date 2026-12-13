package dev.patrickgold.florisboard.ime.nlp.wm

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.ByteArrayOutputStream

class ModelStoreTest : FunSpec({
    val sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    test("verified bytes are staged without rewriting them") {
        val output = ByteArrayOutputStream()
        ModelStore.copyVerified("abc".byteInputStream(), output, mapOf(3L to sha256))
        output.toString("UTF-8") shouldBe "abc"
    }
    test("truncated or same-size modified content cannot be installed") {
        for (input in listOf("ab", "abd")) {
            shouldThrow<ModelStore.InvalidModel> {
                ModelStore.copyVerified(input.byteInputStream(), ByteArrayOutputStream(), mapOf(3L to sha256))
            }
        }
    }
    test("the digest must match the entry for this exact byte length") {
        val digestA = "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        val pins = mapOf(1L to digestA, 3L to sha256)
        ModelStore.copyVerified("a".byteInputStream(), ByteArrayOutputStream(), pins) shouldBe 1L
        ModelStore.copyVerified("abc".byteInputStream(), ByteArrayOutputStream(), pins) shouldBe 3L
        shouldThrow<ModelStore.InvalidModel> {
            ModelStore.copyVerified("a".byteInputStream(), ByteArrayOutputStream(), mapOf(3L to digestA))
        }
    }
    test("oversize input cannot grow the staged file beyond the expected model length") {
        val output = ByteArrayOutputStream()
        shouldThrow<ModelStore.InvalidModel> {
            ModelStore.copyVerified("abcd".byteInputStream(), output, mapOf(3L to sha256))
        }
        output.size() shouldBe 0
    }
})
