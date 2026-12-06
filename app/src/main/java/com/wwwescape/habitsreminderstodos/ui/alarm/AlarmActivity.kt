package com.wwwescape.habitsreminderstodos.ui.alarm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.wwwescape.habitsreminderstodos.MainActivity
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.ui.navigation.Destination
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Occurrence
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.reminders.ReminderNotifier
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.data.settings.ThemeMode
import com.wwwescape.habitsreminderstodos.ui.components.rememberNow
import com.wwwescape.habitsreminderstodos.ui.theme.AppTheme
import com.wwwescape.habitsreminderstodos.util.formatMinute
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The full-screen reminder, shown over the lock screen: everything ringing, each led by Start.
 * Once a focus session is running it shows the focus screen instead. Snooze and Close put the
 * rings off without an answer. It closes itself once nothing is ringing or focusing.
 */
class AlarmActivity : ComponentActivity() {

    /** Opened by Settings → Test the reminder: a sample task, and nothing is stored. */
    private var isTest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        enableEdgeToEdge()
        isTest = intent.getBooleanExtra(EXTRA_TEST, false)
        handleStart(intent)

        setContent {
            val loaded by remember { SettingsRepository.settingsFlow(applicationContext) }.collectAsState(initial = null)
            // Nothing is drawn until then, rather than drawing it twice in different themes.
            val settings = loaded ?: return@setContent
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
                if (isTest) {
                    val sample = remember { sampleItem() }
                    AlarmContent(
                        items = listOf(sample),
                        subtasks = emptyMap(),
                        settings = settings,
                        actions = testActions,
                        onSnooze = ::stopTest,
                        onClose = ::stopTest,
                    )
                } else {
                    val db = remember { AppDatabase.get(applicationContext) }
                    val items by remember { TaskRepository.observeRinging(applicationContext) }.collectAsState(initial = null)
                    // Every running session, even one whose time just ran out and is about to ring.
                    val focusing by remember { db.occurrences().observeFocusing(0) }.collectAsState(initial = null)
                    val subtasks by remember { db.subtasks().observeAll() }.collectAsState(initial = emptyList())
                    val tasks by remember { db.tasks().observeAll() }.collectAsState(initial = emptyList())
                    LaunchedEffect(items, focusing) {
                        if (items?.isEmpty() == true && focusing?.isEmpty() == true) finish()
                    }
                    val ringingNow = items.orEmpty()
                    val session = focusing.orEmpty().firstOrNull()
                    when {
                        ringingNow.isNotEmpty() -> AlarmContent(
                            items = ringingNow,
                            subtasks = subtasks.groupBy { it.taskId },
                            settings = settings,
                            actions = liveActions,
                            onSnooze = { act { Reminders.snooze(it, ringingNow.filter { item -> item.canSnooze }.map { item -> item.id }) } },
                            onClose = { act { Reminders.close(it, ringingNow.map { item -> item.occurrence.id }); finish() } },
                        )
                        session != null -> {
                            val task = tasks.firstOrNull { it.id == session.sourceId }
                            FocusContent(
                                occurrence = session,
                                title = task?.title.orEmpty(),
                                subtasks = subtasks.filter { it.taskId == session.sourceId }.sortedBy { it.sortOrder },
                                keepGoingMinutes = settings.reminders.focusMinutes,
                                onDone = { act { Reminders.done(it, session.id) } },
                                onKeepGoing = { act { Reminders.focus(it, session.id, settings.reminders.focusMinutes) } },
                                onStop = { act { Reminders.stopFocus(it, session.id); finish() } },
                                onToggleSubtask = { subtask, done -> act { TaskRepository.setSubtaskDone(it, subtask.id, done) } },
                                onMinimize = ::finish,
                            )
                        }
                        else -> Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {}
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isTest = intent.getBooleanExtra(EXTRA_TEST, false)
        handleStart(intent)
    }

    /** Opened from a notification's Start: begin the focus session, then show it. */
    private fun handleStart(intent: Intent) {
        val id = intent.getLongExtra(EXTRA_START, -1)
        if (id < 0) return
        val minutes = intent.getIntExtra(EXTRA_START_MINUTES, 2)
        intent.removeExtra(EXTRA_START)
        act { Reminders.focus(it, id, minutes) }
    }

    private fun act(block: suspend (Context) -> Unit) {
        val app = applicationContext
        lifecycleScope.launch { block(app) }
    }

    /** Leaves the alarm for the app: the reminder is closed (it waits on Today) meanwhile. */
    private fun openInApp(item: RingingItem, route: String) {
        act { Reminders.close(it, listOf(item.id)) }
        startActivity(MainActivity.routeIntent(this, route))
        finish()
    }

    private val liveActions by lazy {
        EngineActions(
            context = this,
            scope = lifecycleScope,
            onBreakDown = { item -> item.task?.let { openInApp(item, Destination.taskEditor(taskId = it.id)) } },
            onOpenRoutine = { item -> openInApp(item, Destination.routine(item.type == SourceType.PLAN, item.id)) },
        )
    }

    /** Every answer ends a test the same way: stop the sound and close. */
    private val testActions = object : RingingActions {
        override fun done(item: RingingItem, proof: String?) = stopTest()
        override fun checkIn(item: RingingItem, amount: Double) = stopTest()
        override fun drop(item: RingingItem) = stopTest()
        override fun slip(item: RingingItem) = stopTest()
        override fun acknowledge(item: RingingItem) = stopTest()
        override fun reschedule(item: RingingItem, at: LocalDateTime) = stopTest()
        override fun focus(item: RingingItem, minutes: Int) = stopTest()
        override fun stopFocus(item: RingingItem) = stopTest()
        override fun shrink(item: RingingItem, step: String, minutes: Int) = stopTest()
        override fun toggleSubtask(subtask: Subtask, done: Boolean) = Unit
        override fun breakDown(item: RingingItem) = stopTest()
        override fun openRoutine(item: RingingItem) = stopTest()
    }

    private fun stopTest() {
        ReminderNotifier.cancelTest(this)
        finish()
    }

    private fun sampleItem(): RingingItem {
        val now = LocalDateTime.now()
        val task = Task(
            id = -1,
            listId = AppDatabase.INBOX_ID,
            title = getString(R.string.test_task_title),
            notes = getString(R.string.test_task_body),
            dueDate = LocalDate.now(),
            dueMinute = now.hour * 60 + now.minute,
        )
        val occurrence = Occurrence(id = -1, sourceType = SourceType.TASK, sourceId = -1, dueAt = null, remindAt = 0, nextRingAt = null)
        return RingingItem(occurrence, nag = NagLevel.ALARM, challenge = Challenge.NONE, snoozesLeft = null, task = task)
    }

    companion object {
        private const val EXTRA_TEST = "test"
        private const val EXTRA_START = "start"
        private const val EXTRA_START_MINUTES = "start_minutes"

        fun intent(context: Context): Intent =
            Intent(context, AlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        fun testIntent(context: Context): Intent = intent(context).putExtra(EXTRA_TEST, true)

        /** Starts a focus session of [minutes] on ring [occurrenceId] and shows it. */
        fun startIntent(context: Context, occurrenceId: Long, minutes: Int): Intent =
            intent(context)
                .setData(android.net.Uri.parse("hrt://start/$occurrenceId"))
                .putExtra(EXTRA_START, occurrenceId)
                .putExtra(EXTRA_START_MINUTES, minutes)
    }
}

@Composable
private fun AlarmContent(
    items: List<RingingItem>,
    subtasks: Map<Long, List<Subtask>>,
    settings: AppSettings,
    actions: RingingActions,
    onSnooze: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val now = rememberNow()
    val compact = LocalConfiguration.current.screenHeightDp < 640
    val single = items.size == 1

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
        ) {
            Text(
                formatMinute(context, now.hour * 60 + now.minute),
                style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = if (compact) 0.dp else 24.dp),
            )
            Text(
                if (single) stringResource(R.string.alarm_title_one)
                else context.resources.getQuantityString(R.plurals.alarm_title_many, items.size, items.size),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 560.dp)
                    .padding(vertical = 24.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                items.forEach { item ->
                    RingingCard(
                        item = item,
                        subtasks = item.task?.let { subtasks[it.id] }.orEmpty(),
                        morningMinute = settings.reminders.defaultReminderMinute,
                        startMinutes = settings.reminders.startMinutes,
                        focusMinutes = settings.reminders.focusMinutes,
                        actions = actions,
                        large = single,
                    )
                }
            }
            // Putting everything off is possible, but quiet: the cards lead with Start.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            ) {
                if (items.any { it.canSnooze }) {
                    val budget = items.mapNotNull { it.snoozesLeft }.minOrNull()
                    TextButton(onClick = onSnooze, modifier = Modifier.weight(1f).height(if (compact) 48.dp else 56.dp)) {
                        BottomLabel(
                            Icons.Rounded.Snooze,
                            stringResource(R.string.action_snooze),
                            if (budget != null) {
                                context.resources.getQuantityString(R.plurals.snoozes_left, budget, budget)
                            } else {
                                context.resources.getQuantityString(R.plurals.minutes, settings.reminders.snooze.minutes, settings.reminders.snooze.minutes)
                            },
                        )
                    }
                }
                TextButton(onClick = onClose, modifier = Modifier.weight(1f).height(if (compact) 48.dp else 56.dp)) {
                    BottomLabel(Icons.Rounded.Close, stringResource(R.string.action_close))
                }
            }
        }
    }
}

/** A bottom button's icon and label, with an optional smaller second line. */
@Composable
private fun BottomLabel(icon: ImageVector, text: String, detail: String? = null) {
    Icon(icon, contentDescription = null)
    Column(modifier = Modifier.padding(start = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
