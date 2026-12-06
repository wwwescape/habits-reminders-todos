package com.wwwescape.habitsreminderstodos.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.habits.HabitEmoji

/** Picks a habit's emoji: none, one from a short palette, or any typed in. Emoji are text, so
 * they cost nothing in the APK and draw in the phone's own emoji font. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiChooser(selected: String, color: Color, onSelect: (String) -> Unit) {
    var custom by remember { mutableStateOf(selected.takeIf { it.isNotEmpty() && it !in HabitEmoji.palette }.orEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EmojiCell(selected = selected.isEmpty(), color = color, onClick = { onSelect("") }) {
                Icon(Icons.Rounded.Block, contentDescription = stringResource(R.string.emoji_none), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HabitEmoji.palette.forEach { emoji ->
                EmojiCell(selected = emoji == selected, color = color, onClick = { onSelect(emoji) }) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        OutlinedTextField(
            value = custom,
            onValueChange = { value ->
                // One emoji (a grapheme can be several code points), not a sentence.
                custom = value.take(8)
                if (custom.isNotBlank()) onSelect(custom.trim())
            },
            label = { Text(stringResource(R.string.emoji_custom)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EmojiCell(selected: Boolean, color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (selected) color.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (selected) Modifier.border(2.dp, color, CircleShape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick),
    ) { content() }
}
