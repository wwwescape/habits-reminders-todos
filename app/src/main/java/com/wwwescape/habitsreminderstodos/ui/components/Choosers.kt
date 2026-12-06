package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.util.challengeLabelRes
import com.wwwescape.habitsreminderstodos.util.nagDescriptionRes
import com.wwwescape.habitsreminderstodos.util.nagLabelRes

/** The challenges as chips; null is "the default" (none, or the relentless default). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChallengeChips(selected: Challenge?, onSelect: (Challenge?) -> Unit, allowChecklist: Boolean = true) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.challenge_default)) })
        Challenge.entries.filter { it != Challenge.NONE && (allowChecklist || it != Challenge.CHECKLIST) }.forEach { challenge ->
            FilterChip(selected = selected == challenge, onClick = { onSelect(challenge) }, label = { Text(stringResource(challengeLabelRes(challenge))) })
        }
    }
}

/**
 * Gentle · Persistent · Alarm · Relentless as chips, with a line on what the chosen one does. With
 * [allowDefault], a first "List default" chip stands for null.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NagLevelChips(
    selected: NagLevel?,
    onSelect: (NagLevel?) -> Unit,
    allowDefault: Boolean = false,
    defaultLabel: Int = R.string.nag_list_default,
    defaultDescription: Int = R.string.nag_list_default_description,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (allowDefault) {
                FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(defaultLabel)) })
            }
            NagLevel.entries.forEach { level ->
                FilterChip(selected = selected == level, onClick = { onSelect(level) }, label = { Text(stringResource(nagLabelRes(level))) })
            }
        }
        Text(
            stringResource(selected?.let(::nagDescriptionRes) ?: defaultDescription),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
