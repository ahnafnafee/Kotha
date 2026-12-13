package dev.patrickgold.florisboard.app.settings.advanced

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*

@Composable
internal fun LearningFolderPanel(context: Context) {
    val p = remember { LearningFolder.prefs(context) }
    val scope = rememberCoroutineScope()
    var values by remember { mutableStateOf(p.all) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var askPassword by rememberSaveable { mutableStateOf(false) }
    val folder = values["folder"] as? String
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    DisposableEffect(p) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ -> values = prefs.all }
        p.registerOnSharedPreferenceChangeListener(listener)
        onDispose { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun perform(block: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Check folder access, passphrase, archive and internal dictionary."
            } finally {
                values = p.all
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        if (it != null) {
            askPassword = false
            pending = it.toString()
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform { LearningFolder.restore(context, uri) }
    }
    fun release(tree: String?) {
        if (tree != null && tree != ScheduledBackupStore.load(context).treeUri) {
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(tree), flags) }
        }
    }
    OutlinedCard(Modifier.fillMaxWidth().padding(8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Learning and dictionary", style = MaterialTheme.typography.titleMedium)
            Text("Back up the internal word list, shortcuts, pending words and learned prediction model together. Sync merges copies in the same format. Deleted words may return from another copy.",
                style = MaterialTheme.typography.bodyMedium)
            if (folder != null) {
                Text(Uri.parse(folder).lastPathSegment ?: folder, color = MaterialTheme.colorScheme.primary)
                Text(if (values["plain"] == true) "Unencrypted · anyone with folder access can read this data" else "Encrypted")
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Sync about every 15 minutes", Modifier.weight(1f))
                    Switch(values["auto"] == true, { LearningFolder.schedule(context, it) }, enabled = !busy)
                }
                Button({ perform { LearningFolder.runSync(context) } }, enabled = !busy) { Text("Sync now") }
                TextButton({ restore.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Restore a .sflearn copy") }
                TextButton({ perform { LearningFolder.disconnect(context); release(folder) } }, enabled = !busy) {
                    Text(if (values["plain"] == true) "Disconnect" else "Disconnect and forget passphrase")
                }
            }
            OutlinedButton({ picker.launch(folder?.let(Uri::parse)) }, enabled = !busy) {
                Text(if (folder == null) "Choose learning folder" else "Change folder or encryption")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            else values["status"]?.let { status ->
                Text("$status · ${DateFormat.getDateTimeInstance().format(Date(values["time"] as Long))}")
            }
        }
    }
    pending?.let { tree ->
        fun connect(pass: CharArray?) {
            pending = null
            perform {
                try {
                    context.contentResolver.takePersistableUriPermission(Uri.parse(tree), flags)
                    try {
                        LearningFolder.configure(context, tree, pass)
                    } catch (e: Exception) {
                        if (tree != folder) release(tree)
                        throw e
                    }
                    if (tree != folder) release(folder)
                    LearningFolder.runSync(context)
                } finally {
                    pass?.fill('\u0000')
                }
            }
        }
        if (!askPassword) {
            AlertDialog(
                onDismissRequest = { pending = null },
                title = { Text("Protect your learning backup") },
                text = {
                    Text("Connecting merges existing copies and saves your word list and model. Without encryption anyone with folder access can read or change them. Changing formats leaves earlier copies in place.")
                },
                confirmButton = { Button({ askPassword = true }) { Text("Encrypt") } },
                dismissButton = { TextButton({ connect(null) }) { Text("Use without encryption") } },
            )
        } else {
            BackupPassphraseDialog(
                title = "Learning backup passphrase",
                message = "Save this passphrase for recovery. This device remembers it using Android Keystore. The folder keeps three versions per device and format.",
                confirmLabel = "Connect and sync",
                requireConfirmation = true,
                onDismiss = { pending = null },
                onConfirm = ::connect,
            )
        }
    }
}

/** Recovery must also work on a new installation without folder access or a stored key. */
@Composable
internal fun LearningRestorePanel(context: Context) {
    val scope = rememberCoroutineScope()
    var archive by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun restore(bytes: ByteArray, password: CharArray?) {
        busy = true
        error = null
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) { LearningFolder.restoreCopy(context, bytes, password) }
                archive = null
                status = "Restore complete · $count entries merged"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Restore failed. Check the file, passphrase and internal dictionary."
            } finally {
                password?.fill('\u0000')
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = null
        error = null
        busy = true
        scope.launch {
            try {
                archive = withContext(Dispatchers.IO) {
                    LearningArchive.read(checkNotNull(context.contentResolver.openInputStream(uri))).also {
                        LearningArchive.isEncrypted(it)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Could not read this learning backup. Choose a .sflearn file."
            } finally {
                busy = false
            }
        }
    }
    OutlinedCard(Modifier.fillMaxWidth().padding(8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Learning and dictionary", style = MaterialTheme.typography.titleMedium)
            Text("Merge a saved word list and prediction model without connecting a folder or replacing local words.")
            OutlinedButton({ picker.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Choose .sflearn file") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            status?.let { Text(it) }
            if (archive == null) error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
    archive?.let { bytes ->
        if (!busy) {
            if (LearningArchive.isEncrypted(bytes)) {
                BackupPassphraseDialog(
                    title = "Restore learning backup",
                    message = "Enter the original backup passphrase to merge these entries.",
                    confirmLabel = "Restore",
                    requireConfirmation = false,
                    errorMessage = error,
                    onDismiss = { archive = null },
                    onConfirm = { restore(bytes, it) },
                )
            } else {
                AlertDialog(
                    onDismissRequest = { archive = null },
                    title = { Text("Restore unencrypted backup?") },
                    text = { Text(error ?: "Only merge files you trust. This copy can be edited by anyone with access.") },
                    confirmButton = { Button({ restore(bytes, null) }) { Text("Restore") } },
                    dismissButton = { TextButton({ archive = null }) { Text("Cancel") } },
                )
            }
        }
    }
}
