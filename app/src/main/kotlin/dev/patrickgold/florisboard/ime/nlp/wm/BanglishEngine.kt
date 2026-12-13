package dev.patrickgold.florisboard.ime.nlp.wm

import android.content.Context
import java.security.MessageDigest
import java.text.Normalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Offline word-level transformer. The caller handles editor privacy and script conversion. */
internal object BanglishEngine {
    private const val ASSET = "offline/bn_rom_context.wmlm"
    private const val SIZE = 10_801_084
    private const val SHA256 = "2a43d0dcfb739546ad37ebdb9d0dfccf1684aabc8530122fd95dc42ed1e7b6f1"
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loading = Mutex()
    private val scoring = Mutex()

    @Volatile private var loaded: Boolean? = null
    private val hasLibrary by lazy {
        try {
            System.loadLibrary("sfwmlm")
            true
        } catch (_: LinkageError) {
            false
        }
    }

    private external fun loadModel(bytes: ByteArray): Boolean
    private external fun forecast(history: String): String?

    /** Cheap installation check for settings. Actual weights are verified on first use. */
    fun available(context: Context): Boolean = loaded ?: (hasLibrary && try {
        context.assets.open(ASSET).use { true }
    } catch (_: java.io.IOException) {
        false
    })

    fun quick(history: List<String>): List<Pair<String, Double>> =
        conversational?.blend(history, emptyList()).orEmpty()

    @Volatile private var conversational: BanglishPriors? = null

    fun preload(context: Context) {
        if (loaded != null) return
        val app = context.applicationContext
        worker.launch { prepare(app) }
    }

    private suspend fun prepare(context: Context): Boolean = loading.withLock {
        loaded?.let { return@withLock it }
        val ok = try {
            withContext(Dispatchers.IO) {
                conversational = try {
                    context.assets.open("offline/bn_rom.sfngrams").use { BanglishPriors.read(it.readBytes()) }
                } catch (_: java.io.IOException) {
                    null
                }
                if (!hasLibrary) return@withContext false
                val bytes = context.assets.open(ASSET).use { it.readBytes() }
                bytes.size == SIZE && MessageDigest.getInstance("SHA-256").digest(bytes).toHexString() == SHA256 &&
                    loadModel(bytes)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        } catch (_: LinkageError) {
            false
        }
        loaded = ok
        ok
    }

    suspend fun predict(context: Context, history: List<String>): List<Pair<String, Double>> {
        val text = normalizedContext(history)
        if (text.isEmpty()) return emptyList()
        if (!prepare(context.applicationContext)) return quick(history)
        return scoring.withLock {
            withContext(Dispatchers.Default) {
                currentCoroutineContext().ensureActive()
                val result = try {
                    forecast(text)
                } catch (_: LinkageError) {
                    loaded = false
                    null
                }
                currentCoroutineContext().ensureActive()
                val neural = parse(result)
                conversational?.blend(history, neural) ?: neural
            }
        }
    }

    internal fun normalizedContext(history: List<String>): String =
        history.takeLast(8).map { Normalizer.normalize(it.trim().take(64), Normalizer.Form.NFC) }
            .filter { word -> word.isNotEmpty() && word.none(Char::isWhitespace) }.joinToString(" ")

    internal fun parse(response: String?): List<Pair<String, Double>> =
        response.orEmpty().lineSequence().mapNotNull { line ->
            val word = line.substringBefore('\t')
            val probability = line.substringAfter('\t', "").toDoubleOrNull() ?: return@mapNotNull null
            if (probability !in 0.0..1.0 || word.length !in 1..64 || word.none(Char::isLetter) ||
                word.any { !it.isLetter() && it !in "'’-" }
            ) return@mapNotNull null
            word to probability
        }.distinctBy { it.first.lowercase() }.take(8).toList()
}
