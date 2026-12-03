package com.pilerks1.hdrrecorder.ui.camera.settings

import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles
import com.pilerks1.hdrrecorder.ui.surfaceButtonColors

@Composable
fun StorageSettingsSection(
    storageUri: String?,
    onStorageUriSelected: (String) -> Unit
) {
    // Activity Result Launcher to open the Android Directory Picker
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { onStorageUriSelected(it.toString()) }
    }

    val displayPath = getReadablePath(storageUri)

    SectionTitle(stringResource(R.string.ui_storage))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = SettingsDimensions.sectionSpacing)) {
            Text(
                text = stringResource(R.string.ui_storage_location),
                fontSize = UiTextStyles.Settings.rowTitleSize
            )
            // Displays the full folder path nicely below the main text
            Text(
                text = displayPath,
                fontSize = UiTextStyles.Settings.descriptionSize,
                lineHeight = UiTextStyles.Settings.descriptionLineHeight,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Button(
            onClick = { launcher.launch(null) },
            colors = surfaceButtonColors()
        ) {
            Text(text = stringResource(R.string.ui_select))
        }
    }
}

/**
 * Shows the tree's document ID, which the provider already returns decoded
 * (e.g. content://.../tree/primary%3AMovies -> primary:Movies).
 */
@Composable
private fun getReadablePath(uriString: String?): String {
    if (uriString.isNullOrEmpty()) return stringResource(R.string.ui_storage_default)
    val documentId = try {
        DocumentsContract.getTreeDocumentId(uriString.toUri())
    } catch (e: IllegalArgumentException) {
        null
    }
    return documentId ?: stringResource(R.string.ui_storage_custom_directory)
}
