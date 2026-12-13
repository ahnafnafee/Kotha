package dev.patrickgold.florisboard.ime.nlp.wm

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class BanglishEngineTest : FunSpec({
    fun index(): ByteArray = ByteArrayOutputStream().also { buffer ->
        DataOutputStream(buffer).use { writer ->
            writer.writeInt(0x53424E31)
            writer.writeInt(2)
            for ((key, word) in listOf("ami ki" to "korbo", "ki" to "jani")) {
                writer.writeByte(key.length)
                writer.writeBytes(key)
                writer.writeInt(80)
                writer.writeByte(1)
                writer.writeByte(word.length)
                writer.writeBytes(word)
                writer.writeShort(80)
            }
        }
    }.toByteArray()

    test("conversation history uses the latest eight normalized words") {
        BanglishEngine.normalizedContext(listOf("past", "a", "b", "c", "d", "e", "f", "g", "cafe\u0301")) shouldBe
            "a b c d e f g café"
    }
    test("invalid tokens and nonfinite probabilities are never offered") {
        BanglishEngine.parse("korbo\t0.1\nkore\tNaN\n##piece\t0.2\ninvalid\t1.2\nKORBO\t0.08\n") shouldBe
            listOf("korbo" to 0.1)
        BanglishEngine.parse(null) shouldBe emptyList()
    }
    test("contextual counts work without native scores and only affect matching contexts") {
        val priors = checkNotNull(BanglishPriors.read(index()))
        priors.blend(listOf("KI"), emptyList()).map { it.first } shouldBe listOf("jani")
        priors.blend(listOf("ami", "ki"), emptyList()).map { it.first } shouldBe listOf("korbo", "jani")
        priors.blend(listOf("ami"), emptyList()) shouldBe emptyList()
    }
    test("neural and count evidence combine without duplicate words or normalization of the top eight") {
        val priors = checkNotNull(BanglishPriors.read(index()))
        val ranked = priors.blend(listOf("ami", "ki"), listOf("jani" to 0.3, "k" to 0.4, "ki" to 0.2))
        ranked.map { it.first } shouldBe listOf("jani", "korbo", "k", "ki")
        (ranked.sumOf { it.second } < 1.0) shouldBe true
    }
    test("truncated contextual data never reaches the prediction path") {
        val bytes = index()
        for (n in bytes.indices) BanglishPriors.read(bytes.copyOf(n)) shouldBe null
        BanglishPriors.read(bytes + 1.toByte()) shouldBe null
    }
})
