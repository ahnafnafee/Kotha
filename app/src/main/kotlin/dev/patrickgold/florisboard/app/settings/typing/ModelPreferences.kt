package dev.patrickgold.florisboard.app.settings.typing

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.settings.search.ListPreference
import dev.patrickgold.florisboard.app.settings.search.Preference
import dev.patrickgold.florisboard.ime.nlp.wm.BanglishEngine
import dev.patrickgold.florisboard.ime.nlp.wm.GemmaEngine
import dev.patrickgold.florisboard.ime.nlp.wm.ModelStore
import dev.patrickgold.florisboard.ime.nlp.wm.PredictionEngine
import dev.patrickgold.florisboard.ime.nlp.wm.TypingMode
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.ExperimentalJetPrefDatastoreUi
import dev.patrickgold.jetpref.datastore.ui.listPrefEntries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.stringRes

@OptIn(ExperimentalJetPrefDatastoreUi::class)
@Composable
internal fun ModelPreferences(prefs: FlorisPreferenceModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode by prefs.suggestion.typingMode.collectAsState()
    val engine = prefs.suggestion.predictionEngine
    var banglish by remember { mutableStateOf<Boolean?>(null) }
    var available by remember { mutableStateOf<Boolean?>(null) }
    var installed by remember { mutableStateOf<ModelStore.Model?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        banglish = withContext(Dispatchers.IO) { BanglishEngine.available(context) }
        installed = withContext(Dispatchers.IO) { ModelStore.installed(context) }
        available = withContext(Dispatchers.IO) { GemmaEngine.isAvailable() }
        // A preference backup can travel to a device without the local model.
        if ((installed == null || available == false) && engine.get() == PredictionEngine.GEMMA) {
            engine.set(PredictionEngine.ONNX)
        }
    }

    fun changeModel(uri: Uri?) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                if (uri != null) {
                    installed = ModelStore.install(context, uri)
                    engine.set(PredictionEngine.GEMMA)
                } else {
                    engine.set(PredictionEngine.ONNX)
                    ModelStore.remove(context)
                    installed = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ModelStore.InvalidModel) {
                error = R.string.typing_gemma_wrong_file
            } catch (_: LinkageError) {
                error = R.string.typing_gemma_load_error
            } catch (_: ModelStore.UnsupportedModel) {
                error = R.string.typing_gemma_load_error
            } catch (_: Exception) {
                error = if (uri == null) R.string.typing_gemma_remove_error else R.string.typing_gemma_import_error
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) changeModel(uri)
    }
    val unavailable = stringRes(R.string.typing_gemma_open_error)
    fun open(action: () -> Unit) {
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, unavailable, Toast.LENGTH_LONG).show()
        }
    }

    ListPreference(
        prefs.suggestion.typingMode,
        title = stringRes(R.string.typing_mode_label),
        entries = listPrefEntries {
            entry(
                key = TypingMode.ENGLISH,
                label = stringRes(R.string.typing_mode_english),
                description = stringRes(R.string.typing_mode_english_summary),
            )
            entry(
                key = TypingMode.BANGLISH,
                label = stringRes(R.string.typing_mode_banglish),
                description = stringRes(R.string.typing_mode_banglish_summary),
            )
            entry(
                key = TypingMode.PHONETIC,
                label = stringRes(R.string.typing_mode_phonetic),
                description = stringRes(R.string.typing_mode_phonetic_summary),
            )
            entry(
                key = TypingMode.MIXED,
                label = stringRes(R.string.typing_mode_mixed),
                description = stringRes(R.string.typing_mode_mixed_summary),
            )
        },
    )
    if (mode != TypingMode.ENGLISH && banglish != null) {
        Preference(
            title = stringRes(
                if (banglish == true) R.string.typing_banglish_ready else R.string.typing_banglish_unavailable,
            ),
        )
    }
    val hypa = installed == ModelStore.Model.HYPA
    val modelLabel = stringRes(if (hypa) R.string.typing_prediction_hypa else R.string.typing_prediction_gemma)
    ListPreference(
        engine,
        title = stringRes(R.string.typing_prediction_engine),
        entries = listPrefEntries {
            entry(key = PredictionEngine.ONNX, label = stringRes(R.string.typing_prediction_onnx))
            entry(key = PredictionEngine.GEMMA, label = modelLabel)
        },
        enabledIf = { available == true && installed != null && !busy },
    )
    for (model in ModelStore.Model.entries) {
        if (model == installed) continue
        val isHypa = model == ModelStore.Model.HYPA
        Preference(
            title = stringRes(if (isHypa) R.string.typing_hypa_download else R.string.typing_gemma_download),
            summary = stringRes(
                when {
                    available == false -> R.string.typing_gemma_unavailable
                    isHypa -> R.string.typing_hypa_download_summary
                    else -> R.string.typing_gemma_download_summary
                },
            ),
            enabledIf = { available == true && !busy },
            onClick = { open { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(model.url))) } },
        )
    }
    Preference(
        title = stringRes(R.string.typing_gemma_import),
        summary = stringRes(
            when {
                busy -> R.string.typing_gemma_importing
                error != null -> requireNotNull(error)
                installed != null -> R.string.typing_model_replace
                else -> R.string.typing_gemma_import_summary
            },
        ),
        enabledIf = { available == true && !busy },
        onClick = { open { picker.launch(arrayOf("*/*")) } },
    )
    if (installed != null) {
        Preference(
            title = stringRes(R.string.typing_gemma_remove),
            summary = stringRes(if (hypa) R.string.typing_hypa_verified else R.string.typing_gemma_verified),
            enabledIf = { !busy },
            onClick = { confirmRemove = true },
        )
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringRes(R.string.typing_gemma_remove)) },
            text = { Text(stringRes(R.string.typing_gemma_remove_question)) },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; changeModel(null) }) {
                    Text(stringRes(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text(stringRes(android.R.string.cancel)) }
            },
        )
    }
}
