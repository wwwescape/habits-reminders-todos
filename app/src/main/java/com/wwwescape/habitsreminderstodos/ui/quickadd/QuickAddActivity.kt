package com.wwwescape.habitsreminderstodos.ui.quickadd

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.wwwescape.habitsreminderstodos.MainActivity
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.parse.ParsedTask
import com.wwwescape.habitsreminderstodos.data.parse.PartKind
import com.wwwescape.habitsreminderstodos.data.parse.QuickAddParser
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.data.settings.ThemeMode
import com.wwwescape.habitsreminderstodos.ui.navigation.Destination
import com.wwwescape.habitsreminderstodos.ui.theme.AppTheme
import com.wwwescape.habitsreminderstodos.util.dayText
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.recurrenceText
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Add a task in one line, from anywhere: the launcher shortcut, the Quick Settings tile, the
 * widget, or text shared from another app. "Call mum tomorrow 6pm #family !high" is understood
 * as it's typed; More opens the full editor with it filled in.
 */
class QuickAddActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shared = sharedText(intent)

        setContent {
            val settings by remember { SettingsRepository.settingsFlow(applicationContext) }.collectAsState(initial = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            AppTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.useDynamicColor,
                colorTheme = settings.colorTheme,
                themeContrast = settings.themeContrast,
                pureDark = settings.pureDark,
                absoluteDark = settings.absoluteDark,
            ) {
                QuickAddContent(
                    initial = shared,
                    onAdd = { text -> add(text) },
                    onMore = { text ->
                        startActivity(MainActivity.routeIntent(this, Destination.taskEditor(text = text)))
                        finish()
                    },
                    onDismiss = ::finish,
                )
            }
        }
    }

    private fun add(text: String) {
        val app = applicationContext
        lifecycleScope.launch {
            val parsed = QuickAddParser.parse(text, LocalDate.now())
            val db = AppDatabase.get(app)
            val list = parsed.listName?.let { name -> db.lists().getAll().find { it.name.equals(name, ignoreCase = true) } }
            val title = if (parsed.listName != null && list == null) "${parsed.title} #${parsed.listName}" else parsed.title
            TaskRepository.saveTask(
                app,
                Task(
                    listId = list?.id ?: AppDatabase.INBOX_ID,
                    title = title,
                    priority = parsed.priority ?: Priority.NONE,
                    dueDate = parsed.dueDate,
                    dueMinute = parsed.dueMinute,
                    reminderOffsets = if (parsed.dueMinute != null) listOf(0) else emptyList(),
                    recurrence = parsed.recurrence,
                    nagLevel = parsed.nag,
                ),
                emptyList(),
            )
            android.widget.Toast.makeText(app, app.getString(R.string.quick_add_added, title), android.widget.Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, QuickAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private fun sharedText(intent: Intent?): String {
            if (intent?.action != Intent.ACTION_SEND) return ""
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
            return listOf(subject, text).filter { it.isNotBlank() }.distinct().joinToString(" ").replace('\n', ' ').trim().take(500)
        }
    }
}

@androidx.compose.runtime.Composable
private fun QuickAddContent(initial: String, onAdd: (String) -> Unit, onMore: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val parsed = remember(text) { if (text.isBlank()) null else QuickAddParser.parse(text, LocalDate.now()) }
    val colors = MaterialTheme.colorScheme
    // The words quick add understood, tinted as you type: when, #list, !priority, @nag.
    val highlight = remember(parsed, colors) {
        VisualTransformation { field ->
            val parts = parsed?.parts.orEmpty()
            val styled = buildAnnotatedString {
                append(field.text)
                parts.forEach { part ->
                    if (part.end > field.text.length) return@forEach
                    val color = when (part.kind) {
                        PartKind.WHEN -> colors.primary
                        PartKind.LIST -> colors.tertiary
                        PartKind.PRIORITY -> colors.error
                        PartKind.NAG -> colors.secondary
                    }
                    addStyle(SpanStyle(color = color, background = color.copy(alpha = 0.12f), fontWeight = FontWeight.Medium), part.start, part.end)
                }
            }
            TransformedText(styled, OffsetMapping.Identity)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.quick_add_title), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.quick_add_placeholder)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onAdd(text) }),
                    visualTransformation = highlight,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                parsed?.let { ParsedSummary(it) }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { onMore(text) }) { Text(stringResource(R.string.action_more)) }
                    Button(enabled = text.isNotBlank(), onClick = { onAdd(text) }, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(R.string.action_add))
                    }
                }
            }
        }
    }
}

/** What will be saved, so a misread date is caught before Add. */
@androidx.compose.runtime.Composable
private fun ParsedSummary(parsed: ParsedTask) {
    val context = LocalContext.current
    val parts = listOfNotNull(
        parsed.dueDate?.let { dayText(context, it) },
        parsed.dueMinute?.let { formatMinute(context, it) },
        parsed.recurrence.takeIf { it.repeats }?.let { recurrenceText(context, it) },
        parsed.listName?.let { "#$it" },
        parsed.priority?.let { "!" + it.name.lowercase() },
        parsed.nag?.let { "@" + it.name.lowercase() },
    )
    if (parts.isEmpty()) return
    Text(
        "${parsed.title} · ${parts.joinToString(" · ")}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
