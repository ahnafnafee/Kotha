package dev.patrickgold.florisboard.ime.nlp.latin

import android.content.Context
import android.os.Build
import android.util.Log
import dev.patrickgold.florisboard.ime.dictionary.PersonalBigramStore
import dev.patrickgold.florisboard.ime.dictionary.PersonalTrigramStore
import dev.patrickgold.florisboard.ime.dictionary.UserDictionaryOverlay
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.ime.nlp.SuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import java.io.DataInputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Optional, process-local resources. Only the release build with both generated files can use them. */
internal object EdgeProjection {
    private const val WIDTH = 256
    private const val OUTPUTS = 32768
    private const val PAIRS = 8192
    private const val TAG = "EdgeProjection"
    private val started = AtomicBoolean()
    private val busy = AtomicBoolean()
    private val verified = AtomicBoolean()
    @Volatile private var model: Model? = null

    private external fun available(): Boolean
    private external fun prepare(weights: ByteArray): Boolean
    private external fun score(features: ByteArray): ByteArray?

    private class Model(
        val words: Map<String, Int>,
        val pairs: Map<Int, Int>,
        val features: ByteArray,
    ) {
        fun input(prev: String?, word: String): ByteArray? {
            val last = words[word.lowercase()] ?: return null
            val previous = prev?.lowercase()?.let(words::get)
            val row = previous?.let { pairs[(it shl 16) or last] } ?: last
            return features.copyOfRange(row * WIDTH, (row + 1) * WIDTH)
        }
    }

    fun preload(scope: CoroutineScope, context: Context) {
        if (Build.VERSION.SDK_INT < 31 || !started.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                System.loadLibrary("sfcontext")
                if (!available()) return@launch
                DataInputStream(context.assets.open("offline/context.sftpu").buffered()).use { data ->
                    require(data.readInt() == 0x53465431)
                    val words = HashMap<String, Int>(OUTPUTS * 2)
                    repeat(OUTPUTS) { id ->
                        val bytes = ByteArray(data.readUnsignedByte())
                        data.readFully(bytes)
                        words[bytes.decodeToString()] = id
                    }
                    val pairs = HashMap<Int, Int>(PAIRS * 2)
                    repeat(PAIRS) { pairs[data.readInt()] = OUTPUTS + it }
                    val features = ByteArray((OUTPUTS + PAIRS) * WIDTH)
                    data.readFully(features)
                    val weights = ByteArray(OUTPUTS * WIDTH)
                    data.readFully(weights)
                    if (prepare(weights)) model = Model(words, pairs, features)
                }
            } catch (_: LinkageError) {
                // CPU-only build.
            } catch (_: java.io.IOException) {
                Log.w(TAG, "Context asset unavailable")
            } catch (_: IllegalArgumentException) {
                Log.w(TAG, "Invalid context asset")
            }
        }
    }

    // Each request owns its result. Never wait for hardware, enqueue behind it, or
    // change a suggestion after it has become a touch target.
    fun start(
        scope: CoroutineScope,
        context: Context,
        locale: FlorisLocale,
        before: String,
        personal: Boolean,
    ): AtomicReference<ContextScores?>? {
        val current = model ?: return null
        val last = PreviousWords.inSentence(before) ?: return null
        val previous = PreviousWords.inSentence(before, 2)
        val input = current.input(previous, last)
        if (input == null && !personal) return null
        val result = AtomicReference<ContextScores?>()
        scope.launch(Dispatchers.IO) {
            if (!busy.compareAndSet(false, true)) return@launch
            try {
                ensureActive()
                val output = input?.let(::score)
                if (input != null && output == null) {
                    model = null
                    return@launch
                }
                ensureActive()
                // If personal storage is still loading, the projection can already be used.
                if (output != null) result.set(ContextScores(current.words, output, emptyMap()))
                // Keep personal weights sparse. This also covers words outside the fixed
                // projection vocabulary without hashing names together or baking them into an APK.
                val local = if (personal) {
                    val pairs = PersonalBigramStore.get(context).rankedContinuations(last, locale, 8)
                    val triples = previous?.let {
                        PersonalTrigramStore.get(context).rankedContinuations(it, last, locale, 8)
                    }.orEmpty()
                    val overlay = UserDictionaryOverlay.get()
                    ContextScores.personalWeights(pairs, triples) { overlay.contains(it, locale) }
                } else emptyMap()
                ensureActive()
                if (local.isNotEmpty()) result.set(ContextScores(current.words, output, local))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                model = null
            } catch (_: Exception) {
                // An optional scoring failure must not cancel the parent CPU request.
                Log.w(TAG, "Skipping auxiliary context scoring")
            } finally {
                busy.set(false)
            }
        }
        return result
    }

    fun apply(candidates: List<SuggestionCandidate>, scores: ContextScores?): List<SuggestionCandidate> {
        if (scores == null) return candidates
        if (scores.output != null && verified.compareAndSet(false, true)) Log.i(TAG, "Edge TPU scores ready before publication")
        return scores.rank(candidates)
    }
}

internal class ContextScores(
    private val words: Map<String, Int>,
    val output: ByteArray?,
    private val local: Map<String, Int>,
) {
    companion object {
        // Imported counts are logarithmic. Require contextual evidence before
        // rewarding dictionary membership, and favor a more specific two-word match.
        fun personalWeights(
            pairs: List<Pair<String, Double>>,
            triples: List<Pair<String, Double>>,
            saved: (String) -> Boolean,
        ): Map<String, Int> {
            val weights = mutableMapOf<String, Int>()
            fun add(entries: List<Pair<String, Double>>, multiplier: Int) {
                for ((word, count) in entries) {
                    val key = word.lowercase()
                    if (count < 2.0 || !count.isFinite()) continue
                    val weight = (count.coerceAtMost(15.0) * multiplier).toInt() + if (saved(key)) 16 else 0
                    weights[key] = maxOf(weight, weights[key] ?: 0)
                }
            }
            add(pairs, 3)
            add(triples, 6)
            return weights
        }
    }

    // Preserve quick insert, the paired left slot, and learned phrases. Only the
    // right slot can change, and only among candidates the CPU already approved.
    fun rank(candidates: List<SuggestionCandidate>): List<SuggestionCandidate> {
        if (candidates.size < 4) return candidates
        fun value(i: Int): Int? {
            val word = candidates[i] as? WordSuggestionCandidate ?: return null
            if (!word.isModelContinuation || (i == 2 && word.isPersonalContinuation)) return null
            val key = word.text.toString().lowercase()
            val id = words[key]
            val base = if (id != null && output != null) (output[id].toInt() and 255) - 64 else 0
            return base + (local[key] ?: 0)
        }
        val baseline = value(2) ?: return candidates
        var best = 2
        var threshold = maxOf(32, baseline + 16)
        for (i in 3 until minOf(6, candidates.size)) {
            val score = value(i) ?: continue
            if (score >= threshold) {
                best = i
                threshold = score + 1
            }
        }
        if (best == 2) return candidates
        return candidates.toMutableList().apply { java.util.Collections.swap(this, 2, best) }
    }
}
