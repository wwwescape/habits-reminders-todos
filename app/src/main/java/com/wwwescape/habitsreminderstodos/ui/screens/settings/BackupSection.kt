package com.wwwescape.habitsreminderstodos.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.backup.Backup
import com.wwwescape.habitsreminderstodos.ui.components.FieldHint
import com.wwwescape.habitsreminderstodos.ui.components.NavigationRow
import com.wwwescape.habitsreminderstodos.ui.components.RowDivider

/** Save everything to a file, or put it all back from one. Restoring replaces what's here, so
 * it asks first. */
@Composable
fun ColumnScope.BackupSection(viewModel: SettingsViewModel) {
    var confirmRestore by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }
    val working = viewModel.backupState == BackupState.Working

    NavigationRow(
        icon = Icons.Rounded.Save,
        title = stringResource(R.string.setting_backup_export),
        subtitle = stringResource(R.string.setting_backup_export_subtitle),
        onClick = { if (!working) exportLauncher.launch(Backup.suggestedFileName()) },
    )
    RowDivider()
    NavigationRow(
        icon = Icons.Rounded.Restore,
        title = stringResource(R.string.setting_backup_restore),
        subtitle = stringResource(R.string.setting_backup_restore_subtitle),
        onClick = { if (!working) confirmRestore = true },
    )
    when (val state = viewModel.backupState) {
        BackupState.Working -> FieldHint(stringResource(R.string.backup_working))
        BackupState.Exported -> FieldHint(stringResource(R.string.backup_exported))
        BackupState.Restored -> FieldHint(stringResource(R.string.backup_restored))
        is BackupState.Failed -> Text(
            stringResource(R.string.backup_failed, state.message ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        BackupState.Idle -> Unit
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    viewModel.clearBackupState()
                    restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }) { Text(stringResource(R.string.action_choose_file)) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
