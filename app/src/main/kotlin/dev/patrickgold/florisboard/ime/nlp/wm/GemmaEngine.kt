package dev.patrickgold.florisboard.ime.nlp.wm

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One mmap and one KV cache for the installed next-word model, independent of UI lifetime. */
internal object GemmaEngine {
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Mutex()
    private val editor = GemmaEditorEpoch()
    private val available by lazy {
        try {
            System.loadLibrary("sfgemma")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    private var handle = 0L
    private var attempted = false
    private var confirmed = false

    private external fun open(path: String): Long
    private external fun next(handle: Long, prefix: ByteArray, scores: DoubleArray): ByteArray?
    private external fun reset(handle: Long)
    private external fun close(handle: Long)

    fun isAvailable(): Boolean = available

    private fun load(context: Context): Long {
        if (attempted) return handle
        val file = File(context.noBackupFilesDir, "prediction/gemma.gguf")
        if (!file.isFile || !available) return 0L
        attempted = true
        handle = open(file.absolutePath)
        return handle
    }

    fun preload(context: Context) {
        val app = context.applicationContext
        worker.launch { gate.withLock { load(app) } }
    }

    /** Invalidate requests immediately. Only the worker ever waits for a running decode. */
    fun resetContext() {
        editor.invalidate()
        worker.launch { gate.withLock { clearStaleContextLocked() } }
    }

    private fun clearStaleContextLocked() {
        editor.applyPendingReset {
            if (handle != 0L) reset(handle)
        }
    }

    suspend fun predict(context: Context, history: List<String>): List<Pair<String, Double>> {
        val epoch = editor.current
        val prefix = prompt(history) ?: return emptyList()
        return withContext(Dispatchers.IO) {
            gate.withLock {
                if (epoch != editor.current) return@withLock emptyList()
                val model = load(context)
                if (model == 0L) return@withLock emptyList()
                currentCoroutineContext().ensureActive()
                // A new field's request may beat the queued cleanup to the lock.
                clearStaleContextLocked()
                if (epoch != editor.current) return@withLock emptyList()
                val scores = DoubleArray(6)
                val input = prefix.encodeToByteArray()
                val bytes = try {
                    next(model, input, scores)
                } finally {
                    input.fill(0)
                    clearStaleContextLocked()
                }
                if (epoch != editor.current) return@withLock emptyList()
                currentCoroutineContext().ensureActive()
                parse(bytes, scores).also { words ->
                    if (!confirmed && words.isNotEmpty()) {
                        confirmed = true
                        Log.i("GemmaEngine", "Whole-word predictions ready")
                    }
                }
            }
        }
    }

    /** Called on a verified staging file before atomically replacing the installed model. */
    suspend fun canRead(file: File): Boolean = withContext(Dispatchers.IO) {
        gate.withLock {
            if (!file.isFile || !available) return@withLock false
            closeLocked()
            val probe = open(file.absolutePath)
            if (probe == 0L) return@withLock false
            close(probe)
            true
        }
    }

    private fun closeLocked() {
        if (handle != 0L) close(handle)
        handle = 0L
        attempted = false
    }

    suspend fun releaseAndWait() = withContext(Dispatchers.IO) { gate.withLock { closeLocked() } }

    fun release() {
        worker.launch { releaseAndWait() }
    }

    internal fun prompt(history: List<String>): String? {
        val words = history.takeLast(8)
        if (words.isEmpty() || words.any { it.isBlank() || it.length > 64 }) return null
        return words.joinToString(" ")
    }

    internal fun parse(bytes: ByteArray?, scores: DoubleArray): List<Pair<String, Double>> {
        val words = bytes?.decodeToString()?.split('\n') ?: return emptyList()
        return words.zip(scores.asList()).filter { (word, score) ->
            word.isNotEmpty() && word.all { it in 'a'..'z' || it == '\'' } && word.any { it in 'a'..'z' } &&
                score > 0.0 && score <= 1.0
        }.sortedByDescending { it.second }.distinctBy { it.first }
    }
}

/** Invalidations are concurrent. Calls to applyPendingReset are serialized by the native gate. */
internal class GemmaEditorEpoch {
    private val generation = AtomicLong()
    private var applied = 0L
    val current: Long get() = generation.get()

    fun invalidate() {
        generation.incrementAndGet()
    }

    fun applyPendingReset(clear: () -> Unit) {
        val target = current
        if (target == applied) return
        clear()
        applied = target
    }
}
