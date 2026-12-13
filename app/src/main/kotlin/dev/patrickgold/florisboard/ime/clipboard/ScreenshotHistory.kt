package dev.patrickgold.florisboard.ime.clipboard

import android.app.KeyguardManager
import android.content.ClipData
import android.content.Context
import java.security.MessageDigest
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.security.AdvancedProtectionPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal data class ScreenshotFile(val id: String, val modified: Long, val mime: String) {
    // Document IDs can contain app names. Never persist them in the scan cursor.
    val fingerprint: String by lazy {
        MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

internal fun Sequence<ScreenshotFile>.pendingScreenshots(
    after: Long, seen: Set<String>, limit: Int,
): List<ScreenshotFile> = filter {
    it.mime.startsWith("image/") && (it.modified > after || it.modified == after && it.fingerprint !in seen)
}.distinctBy { it.id }.sortedBy { it.modified }.toList().takeLast(limit)

/** A read-only directory grant belongs to this installation, independently of portable settings. */
internal class ScreenshotHistory(private val context: Context) {
    private val prefs by FlorisPreferenceStore
    private val resolver = context.contentResolver
    private val settings by lazy { context.getSharedPreferences("screenshot_history", Context.MODE_PRIVATE) }
    private val tree by lazy { MutableStateFlow(settings.getString("tree", null)) }
    private val visible = MutableStateFlow<Boolean?>(null) // null when hidden, true for private input
    private val refresh = Channel<Unit>(Channel.CONFLATED)
    val unavailable = MutableStateFlow(false)
    val folder get() = tree

    fun select(uri: Uri?) {
        val old = tree.value
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (uri != null) resolver.takePersistableUriPermission(uri, read)
        settings.edit().clear().putString("tree", uri?.toString())
            .putLong("modified", System.currentTimeMillis()).apply()
        tree.value = uri?.toString()
        unavailable.value = false
        if (old != null && old != uri?.toString()) {
            runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), read) }
        }
    }

    fun input(privateField: Boolean?) {
        visible.value = privateField
    }

    fun requestRefresh() { refresh.trySend(Unit) }

    fun start(scope: CoroutineScope, save: suspend (ClipData, Long, () -> Boolean) -> Unit) {
        scope.launch {
            combine(tree, prefs.clipboard.historyEnabled.asFlow(), visible) { path, enabled, privateField ->
                Triple(path, enabled, privateField)
            }.collectLatest { (path, enabled, privateField) ->
                if (path == null) return@collectLatest
                // Never catch up across an opt-out, private editor or process death in private mode.
                if (!enabled || privateField == true) {
                    settings.edit().putBoolean("paused", true).apply()
                    return@collectLatest
                }
                if (settings.getBoolean("paused", false)) {
                    settings.edit().remove("paused").remove("ids")
                        .putLong("modified", System.currentTimeMillis()).apply()
                }
                if (privateField == null) return@collectLatest
                val uri = Uri.parse(path)
                val observer = object : ContentObserver(null) {
                    override fun onChange(selfChange: Boolean) { requestRefresh() }
                }
                try {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                        uri, DocumentsContract.getTreeDocumentId(uri),
                    )
                    resolver.registerContentObserver(children, true, observer)
                    requestRefresh()
                    for (event in refresh) {
                        delay(350) // collapse create/write notifications while Android finishes the file
                        try {
                            scan(path, children, save)
                            unavailable.value = false
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            unavailable.value = true
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    unavailable.value = true
                } finally {
                    resolver.unregisterContentObserver(observer)
                }
            }
        }
    }

    private suspend fun scan(path: String, children: Uri, save: suspend (ClipData, Long, () -> Boolean) -> Unit) {
        val lock = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        fun allowed() = tree.value == path && visible.value == false && prefs.clipboard.historyEnabled.get() &&
            !lock.isDeviceLocked && !AdvancedProtectionPolicy.decide(context).suspendsClipboardHistoryPersistence
        if (!allowed()) return
        var modified = settings.getLong("modified", System.currentTimeMillis())
        val ids = settings.getStringSet("ids", emptySet()).orEmpty().toMutableSet()
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        val limit = if (prefs.clipboard.historySizeLimitEnabled.get()) {
            prefs.clipboard.historySizeLimit.get().coerceIn(1, 100)
        } else 100
        val pending = checkNotNull(resolver.query(children, projection, null, null, null)).use { cursor ->
            sequence {
                while (cursor.moveToNext()) {
                    if (cursor.getLong(3) <= 0L || cursor.getLong(1) < modified || cursor.isNull(2)) continue
                    yield(ScreenshotFile(cursor.getString(0), cursor.getLong(1), cursor.getString(2)))
                }
            }.pendingScreenshots(modified, ids, limit)
        }
        for (file in pending) {
            currentCoroutineContext().ensureActive()
            if (!allowed()) return
            val source = DocumentsContract.buildDocumentUriUsingTree(children, file.id)
            val clip = ClipData("Screenshot", arrayOf(file.mime), ClipData.Item(source))
            save(clip, file.modified, ::allowed)
            if (tree.value != path) return
            if (file.modified > modified) ids.clear()
            ids.add(file.fingerprint)
            modified = file.modified
            settings.edit().putLong("modified", modified).putStringSet("ids", ids.toSet()).apply()
        }
    }
}
