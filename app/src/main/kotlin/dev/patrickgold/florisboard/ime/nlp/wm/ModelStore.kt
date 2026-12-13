package dev.patrickgold.florisboard.ime.nlp.wm

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Only pinned model bytes reach the native GGUF reader. */
internal object ModelStore {
    enum class Model(val url: String, val size: Long, val sha256: String) {
        GEMMA(
            "https://huggingface.co/ggml-org/gemma-3-270m-GGUF/resolve/360e988e4c99209d62d171ca1a46aceb4b224791/gemma-3-270m-Q8_0.gguf?download=true",
            291_543_744L,
            "e00cf79514204dfe2f4d6943f277ffea7fd8a4c8e955b4b7a869cfc157694881",
        ),
        HYPA(
            "https://huggingface.co/hypaai/Hypa-SmolLM-135M-Instruct-GGUF/resolve/f8af29440c388ac08d3377db1b428e1a11a62872/smollm-135m-instruct.Q4_K_M.gguf?download=true",
            105_454_208L,
            "2f47d814472b9dd3d8e671d17f8e5e3190e94307d850245685fc551f5a7c21c6",
        ),
    }

    private val changes = Mutex()

    class InvalidModel : IOException()
    class UnsupportedModel : IOException()

    private fun target(context: Context) = File(context.noBackupFilesDir, "prediction/gemma.gguf")

    // Only verified files are renamed into this private slot. The two byte lengths are unique.
    fun installed(context: Context): Model? {
        val size = target(context).length()
        return Model.entries.singleOrNull { it.size == size }
    }

    suspend fun install(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        changes.withLock {
            val model = target(context)
            val directory = requireNotNull(model.parentFile)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
            val staged = File(directory, "gemma.pending")
            try {
                val verified = context.contentResolver.openInputStream(uri)?.use { input ->
                    staged.outputStream().use { output ->
                        val size = copyVerified(input, output, Model.entries.associate { it.size to it.sha256 })
                        output.fd.sync()
                        Model.entries.single { it.size == size }
                    }
                } ?: throw IOException()
                if (!GemmaEngine.canRead(staged)) throw UnsupportedModel()
                currentCoroutineContext().ensureActive()
                // Rename on one filesystem. Never truncate a file the IME has mapped.
                Files.move(staged.toPath(), model.toPath(), ATOMIC_MOVE)
                GemmaEngine.releaseAndWait()
                verified
            } finally {
                staged.delete()
            }
        }
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        changes.withLock {
            Files.deleteIfExists(target(context).toPath())
            GemmaEngine.releaseAndWait()
        }
    }

    internal suspend fun copyVerified(
        input: InputStream,
        output: OutputStream,
        pinnedHashes: Map<Long, String>,
    ): Long {
        val maxSize = pinnedHashes.keys.maxOrNull() ?: throw InvalidModel()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxSize) throw InvalidModel()
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        if (pinnedHashes[total] != hex) throw InvalidModel()
        return total
    }
}
