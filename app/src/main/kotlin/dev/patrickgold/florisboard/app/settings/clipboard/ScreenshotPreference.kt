package dev.patrickgold.florisboard.app.settings.clipboard

import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.Preference
import dev.patrickgold.florisboard.clipboardManager

@Composable
internal fun ScreenshotPreference(historyEnabled: Boolean) {
    val context = LocalContext.current
    val history = context.clipboardManager().value.screenshots
    val tree by history.folder.collectAsState()
    val unavailable by history.unavailable.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                history.select(uri)
            } catch (_: SecurityException) {
                history.unavailable.value = true
            }
        }
    }
    val enabled = historyEnabled || tree != null
    Preference(
        modifier = Modifier.toggleable(tree != null, enabled = enabled, role = Role.Switch) {
            if (it) picker.launch(DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents", "primary:Pictures/Screenshots",
            )) else history.select(null)
        },
        title = stringResource(R.string.screenshot_history_title),
        summary = stringResource(when {
            !historyEnabled -> R.string.screenshot_history_disabled
            unavailable -> R.string.screenshot_history_error
            tree != null -> R.string.screenshot_history_active
            else -> R.string.screenshot_history_choose
        }),
        enabledIf = { enabled },
        trailing = {
            Switch(
                modifier = Modifier.size(LocalViewConfiguration.current.minimumTouchTargetSize),
                checked = tree != null,
                onCheckedChange = null,
                enabled = enabled,
            )
        },
    )
}
