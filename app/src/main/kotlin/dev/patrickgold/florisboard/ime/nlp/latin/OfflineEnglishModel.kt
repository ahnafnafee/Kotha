package dev.patrickgold.florisboard.ime.nlp.latin

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import kotlin.math.exp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Read only the optional, bundled US English model. Never execute a model from a user ZIP. */
internal class OfflineEnglishModel private constructor(
    private val words: List<String>,
    private val session: OrtSession,
) {
    private val ids = words.withIndex().associate { it.value to it.index.toLong() }

    private fun id(word: String) = ids[word.lowercase()] ?: ids[word] ?: UNKNOWN

    private fun scores(input: LongArray): List<Pair<String, Double>> {
        val shape = longArrayOf(1, input.size.toLong())
        val values = OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), LongBuffer.wrap(input), shape).use { tensor ->
            session.run(mapOf("input_ids" to tensor)).use { output ->
                (output[0].value as Array<*>)[0] as FloatArray
            }
        }
        require(values.size == words.size)
        val best = mutableListOf<Pair<String, Double>>()
        for (i in values.indices) {
            if (best.size == 6 && values[i] <= best.last().second) continue
            if (!values[i].isFinite() || !words[i].first().isLetter()) continue
            val pos = best.indexOfFirst { it.second < values[i] }
            best.add(if (pos < 0) best.size else pos, words[i] to values[i].toDouble())
            if (best.size > 6) best.removeAt(6)
        }
        return best.map { it.first to exp(it.second) }
    }

    data class Forecast(
        val alternatives: List<Pair<String, Double>>,
        val extension: String?,
        val unknown: Boolean,
        val hasHistory: Boolean,
    )

    private suspend fun forecast(context: List<String>): Forecast {
        val input = context.map(::id).toLongArray()
        val alternatives = scores(input)
        val top = alternatives.first()
        // Even a diffuse first step can lead to a predictable second word.
        // Evaluate the conditional probability after appending the proposed word.
        val extension = if (input.size == 1 && input[0] == UNKNOWN) null else {
            currentCoroutineContext().ensureActive()
            val next = scores(input + ids.getValue(top.first)).firstOrNull()
            next?.takeIf { it.second >= 0.15 }?.first
        }
        return Forecast(alternatives, extension, input.last() == UNKNOWN, input.size > 1)
    }

    companion object {
        private const val UNKNOWN = 2L
        private val inference = Mutex()
        private var instance: OfflineEnglishModel? = null
        private var unavailable = false

        suspend fun preload(context: Context) {
            withModel(context) { Unit }
        }

        suspend fun predict(context: Context, history: List<String>): Forecast? {
            if (history.isEmpty()) return null
            return withModel(context) { it.forecast(history) }
        }

        // A queued request can be cancelled while another request is inside native code.
        private suspend fun <T> withModel(
            context: Context,
            action: suspend (OfflineEnglishModel) -> T,
        ): T? = inference.withLock {
            if (unavailable) return@withLock null
            try {
                val model = instance ?: withContext(Dispatchers.IO) {
                    val bytes = context.assets.open("offline/en_US.lm").use { it.readBytes() }
                    load(bytes).also { instance = it }
                }
                withContext(Dispatchers.Default) {
                    currentCoroutineContext().ensureActive()
                    action(model)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (error: Exception) {
                android.util.Log.w("OfflineEnglish", "Model unavailable: ${error.javaClass.simpleName}")
                unavailable = true
                null
            } catch (error: LinkageError) {
                android.util.Log.w("OfflineEnglish", "Runtime unavailable: ${error.javaClass.simpleName}")
                unavailable = true
                null
            }
        }

        // Fluency stores one-based vocabulary IDs before an embedded ORT flatbuffer.
        internal fun load(data: ByteArray): OfflineEnglishModel {
            val input = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(name: String) = require(name.all { input.get().toInt() == it.code })
            fun blockEnd(): Int {
                val length = input.int
                require(length in 0..input.remaining())
                return input.position() + length
            }
            tag("flue")
            require(blockEnd() == data.size)
            input.position(blockEnd())
            tag("flue")
            tag("voca")
            val end = blockEnd()
            require(input.int == 4)
            input.int
            tag("voca")
            val wordEnd = blockEnd()
            var offset = input.position()
            input.position(wordEnd)
            require(input.int == 20001 && input.get().toInt() == 0)
            val words = List(20000) { index ->
                val id = index + 1
                val length = input.get().toInt() and 255
                require(length > 0 && offset + length <= wordEnd)
                ByteArray(length) { j ->
                    (data[offset++].toInt() xor (length - id - 1) xor (173 * id * j)).toByte()
                }.decodeToString(throwOnInvalidSequence = true)
            }
            require(offset == wordEnd && words.take(3) == listOf("[BOS]", "[EOS]", "[UNK]"))
            input.position(end)
            tag("blac")
            input.position(blockEnd())
            tag("onnx")
            val modelEnd = blockEnd() - 4
            input.position(blockEnd())
            tag("onnx")
            val start = input.position()
            input.int
            tag("ORTM")
            input.position(modelEnd)
            tag("onnxflue")
            val session = OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(1)
                options.addConfigEntry("session.load_model_format", "ORT")
                OrtEnvironment.getEnvironment().createSession(data.copyOfRange(start, modelEnd), options)
            }
            return OfflineEnglishModel(words, session)
        }
    }
}
