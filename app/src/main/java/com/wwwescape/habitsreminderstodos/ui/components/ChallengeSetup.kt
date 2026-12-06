package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge

/**
 * The challenge picker plus, for NFC and QR, registering the tag or code that will have to be
 * scanned: stick it on the thing itself (gym bag, washing machine).
 */
@Composable
fun ChallengeSetup(
    challenge: Challenge?,
    key: String,
    onChallenge: (Challenge?) -> Unit,
    onKey: (String) -> Unit,
    allowChecklist: Boolean,
) {
    var scanning by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChallengeChips(selected = challenge, onSelect = onChallenge, allowChecklist = allowChecklist)
        Text(
            stringResource(if (challenge == null) R.string.challenge_default_hint else R.string.challenge_chosen_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (challenge?.needsKey == true) {
            if (key.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(if (challenge == Challenge.NFC) R.string.challenge_tag_set else R.string.challenge_code_set))
                }
            }
            OutlinedButton(onClick = { scanning = true }) {
                Text(stringResource(if (challenge == Challenge.NFC) R.string.action_scan_tag else R.string.action_scan_code))
            }
        }
    }
    if (scanning && challenge != null) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { scanning = false },
            title = { Text(stringResource(if (challenge == Challenge.NFC) R.string.action_scan_tag else R.string.action_scan_code)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (challenge == Challenge.NFC) {
                        when (nfcState(context)) {
                            null -> Text(stringResource(R.string.nfc_missing))
                            false -> Text(stringResource(R.string.nfc_off))
                            true -> {
                                Text(stringResource(R.string.challenge_register_tag))
                                NfcReader { id ->
                                    onKey(id)
                                    scanning = false
                                }
                            }
                        }
                    } else {
                        Text(stringResource(R.string.challenge_register_code))
                        QrScanner(onCode = { code ->
                            onKey(code)
                            scanning = false
                        })
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { scanning = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
