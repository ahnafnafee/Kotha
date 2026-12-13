package dev.patrickgold.florisboard.app.settings.advanced

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.*
import dev.patrickgold.florisboard.ime.dictionary.LearningSnapshot
import dev.patrickgold.florisboard.ime.security.TinkStringPreferenceCrypto
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object LearningArchive {
    private val magic = "SFLearn1".toByteArray()
    private const val HEADER = 8 + 16 + 12
    private const val LIMIT = LearningSnapshot.MAX_BYTES + HEADER + 16

    fun read(stream: InputStream): ByteArray = stream.use {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = it.read(buffer)
            if (n < 0) break
            require(output.size() + n <= LIMIT)
            output.write(buffer, 0, n)
        }
        output.toByteArray()
    }

    private fun cipher(header: ByteArray, password: CharArray, mode: Int): Cipher {
        require(password.isNotEmpty() && header.copyOfRange(0, 8).contentEquals(magic))
        val spec = PBEKeySpec(password, header.copyOfRange(8, 24), 210000, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header, 24, 12))
                updateAAD(header)
            }
        } finally {
            key.fill(0)
        }
    }

    // A null password is an explicit format choice. Never fall back on a failed key read.
    private val plainMagic = "SFPlain1".toByteArray()

    fun seal(bytes: ByteArray, password: CharArray?): ByteArray {
        require(bytes.size <= LearningSnapshot.MAX_BYTES)
        if (password == null) {
            val checksum = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            return plainMagic + checksum + bytes
        }
        val header = ByteArray(HEADER).also { SecureRandom().nextBytes(it) }
        magic.copyInto(header)
        return header + cipher(header, password, Cipher.ENCRYPT_MODE).doFinal(bytes)
    }

    fun isEncrypted(bytes: ByteArray): Boolean {
        require(bytes.size >= 8)
        val signature = bytes.copyOfRange(0, 8)
        require(signature.contentEquals(magic) || signature.contentEquals(plainMagic))
        return signature.contentEquals(magic)
    }

    fun open(bytes: ByteArray, password: CharArray?): ByteArray {
        if (password == null) {
            require(bytes.size in 40..LearningSnapshot.MAX_BYTES + 40)
            require(bytes.copyOfRange(0, 8).contentEquals(plainMagic))
            val payload = bytes.copyOfRange(40, bytes.size)
            val checksum = java.security.MessageDigest.getInstance("SHA-256").digest(payload)
            require(checksum.contentEquals(bytes.copyOfRange(8, 40)))
            return payload
        }
        require(bytes.size in HEADER + 16..LIMIT)
        return cipher(bytes.copyOf(HEADER), password, Cipher.DECRYPT_MODE)
            .doFinal(bytes, HEADER, bytes.size - HEADER)
    }
}

internal object LearningFolder {
    private const val FILE = "swiftfloris_learning_folder"
    private const val ALIAS = "swiftfloris_learning_key_v1"
    private val lock = Mutex()
    private fun prefix(plain: Boolean) = if (plain) "SwiftFlorisPlain" else "SwiftFloris"
    private fun pattern(plain: Boolean) = Regex("""${prefix(plain)}-([a-f0-9]{32})-([0-9]{13,16})\.sflearn""")
    fun prefs(context: Context) = TinkStringPreferenceCrypto.sharedPreferences(context, FILE)

    suspend fun configure(context: Context, tree: String, password: CharArray?) = lock.withLock {
        val pattern = pattern(password == null)
        val p = prefs(context)
        // Validate all existing heads before switching away from a working configuration.
        val heads = ScheduledBackupSaf.listDocuments(context, Uri.parse(tree))
            .filter { pattern.matches(it.name) }.groupBy { it.name.substringBeforeLast('-') }
        for (copies in heads.values) {
            val newest = copies.maxBy { it.name.substringAfterLast('-').substringBefore('.').toLong() }
            val archive = LearningArchive.read(checkNotNull(context.contentResolver.openInputStream(newest.uri)))
            LearningArchive.open(archive, password).fill(0)
        }
        val settings = p.edit().putString("folder", tree).remove("status").putBoolean("plain", password == null)
        if (password == null) {
            check(settings.remove("secret").commit())
            return@withLock
        }
        val bytes = password.concatToString().toByteArray()
        try {
            check(TinkStringPreferenceCrypto.writeBytes(p, FILE, "secret", ALIAS, bytes))
            check(settings.commit())
        } finally {
            bytes.fill(0)
        }
    }

    fun schedule(context: Context, enabled: Boolean) {
        val manager = WorkManager.getInstance(context)
        prefs(context).edit().putBoolean("auto", enabled).apply()
        if (enabled) {
            manager.enqueueUniquePeriodicWork(FILE, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<LearningFolderWorker>(15, TimeUnit.MINUTES).build())
        } else manager.cancelUniqueWork(FILE)
    }

    suspend fun disconnect(context: Context) = lock.withLock {
        schedule(context, false)
        prefs(context).edit().clear().commit()
    }

    private fun password(p: android.content.SharedPreferences): CharArray? {
        if (p.getBoolean("plain", false)) return null
        val secret = checkNotNull(TinkStringPreferenceCrypto.readBytes(p, FILE, "secret", ALIAS))
        return try {
            secret.toString(Charsets.UTF_8).toCharArray()
        } finally {
            secret.fill(0)
        }
    }

    suspend fun runSync(context: Context, automatic: Boolean = false) = withContext(Dispatchers.IO) {
        lock.withLock {
            val p = prefs(context)
            if (automatic && !p.getBoolean("auto", false)) return@withLock
            val tree = Uri.parse(checkNotNull(p.getString("folder", null)))
            val pass = password(p)
            try {
                val id = p.getString("id", null) ?: UUID.randomUUID().toString().replace("-", "").also {
                    check(p.edit().putString("id", it).commit())
                }
                val count = exchange(context, tree, id, pass)
                p.edit().putString("status", "Synced · $count entries merged").putLong("time", System.currentTimeMillis()).apply()
            } finally {
                pass?.fill('\u0000')
            }
        }
    }

    suspend fun restoreCopy(context: Context, archive: ByteArray, pass: CharArray?): Int = lock.withLock {
        val payload = LearningArchive.open(archive, pass)
        try {
            LearningSnapshot.merge(context, payload)
        } finally {
            payload.fill(0)
        }
    }

    suspend fun restore(context: Context, uri: Uri) = lock.withLock {
        val p = prefs(context)
        val pass = password(p)
        try {
            val archive = LearningArchive.read(checkNotNull(context.contentResolver.openInputStream(uri)))
            val count = LearningSnapshot.merge(context, LearningArchive.open(archive, pass))
            p.edit().putString("status", "Restored · $count entries merged").putLong("time", System.currentTimeMillis()).apply()
        } finally {
            pass?.fill('\u0000')
        }
    }

    fun failure(context: Context) {
        prefs(context).edit().putString("status",
            "Sync failed. Check folder access, passphrase, archive and internal dictionary.")
            .putLong("time", System.currentTimeMillis()).apply()
    }

    // Each installation owns its own generations. Concurrent writers cannot overwrite one another.
    private suspend fun exchange(context: Context, tree: Uri, id: String, pass: CharArray?): Int {
        val pattern = pattern(pass == null)
        val resolver = context.contentResolver
        val groups = ScheduledBackupSaf.listDocuments(context, tree)
            .filter { pattern.matches(it.name) }
            .groupBy { pattern.matchEntire(it.name)!!.groupValues[1] }
            .mapValues { (_, files) -> files.sortedByDescending { it.name.substringAfterLast('-').substringBefore('.').toLong() } }
        fun read(uri: Uri) = LearningArchive.read(checkNotNull(resolver.openInputStream(uri)))
        var changes = 0
        var mine: ByteArray? = null
        for ((writer, files) in groups) {
            ensureActiveSync()
            val payload = LearningArchive.open(read(files.first().uri), pass)
            if (writer == id) mine = payload else changes += LearningSnapshot.merge(context, payload)
        }
        val local = LearningSnapshot.capture(context)
        if (local.contentEquals(mine)) return changes
        val previous = groups[id].orEmpty()
        val last = previous.firstOrNull()?.name?.substringAfterLast('-')?.substringBefore('.')?.toLong() ?: 0L
        val name = "${prefix(pass == null)}-$id-${maxOf(System.currentTimeMillis(), last + 1)}.sflearn"
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val sealed = LearningArchive.seal(local, pass)
        ensureActiveSync()
        val doc = checkNotNull(DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name))
        try {
            checkNotNull(resolver.openOutputStream(doc, "w")).use { it.write(sealed) }
            check(read(doc).contentEquals(sealed))
            check(ScheduledBackupSaf.listDocuments(context, tree).any { it.name == name && it.uri == doc })
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw e
        }
        // Keep two prior versions and only prune authenticated files from this installation.
        for (old in previous.drop(2)) {
            ensureActiveSync()
            runCatching {
                LearningArchive.open(read(old.uri), pass)
                DocumentsContract.deleteDocument(resolver, old.uri)
            }
        }
        return changes
    }

    private suspend fun ensureActiveSync() = currentCoroutineContext().ensureActive()
}

internal class LearningFolderWorker(context: Context, args: WorkerParameters) : CoroutineWorker(context, args) {
    override suspend fun doWork(): Result = try {
        LearningFolder.runSync(applicationContext, automatic = true)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        LearningFolder.failure(applicationContext)
        Result.retry()
    }
}
