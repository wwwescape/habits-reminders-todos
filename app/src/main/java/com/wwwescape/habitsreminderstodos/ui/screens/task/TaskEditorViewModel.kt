package com.wwwescape.habitsreminderstodos.ui.screens.task

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Attachment
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.data.parse.QuickAddParser
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import kotlinx.coroutines.launch
import java.time.LocalDate

/** A checklist step while editing: [key] tells rows apart before they have ids. */
data class StepDraft(val key: Long, val title: String, val done: Boolean = false)

/** Everything the task editor holds, saved in one go. */
data class TaskDraft(
    val id: Long = 0,
    val listId: Long = AppDatabase.INBOX_ID,
    val title: String = "",
    val notes: String = "",
    val priority: Priority = Priority.NONE,
    val dueDate: LocalDate? = null,
    val dueMinute: Int? = null,
    val reminderOffsets: List<Int> = emptyList(),
    val recurrence: Recurrence = Recurrence.NONE,
    val nagLevel: NagLevel? = null,
    val challenge: Challenge? = null,
    val challengeKey: String = "",
    val steps: List<StepDraft> = emptyList(),
    val triggers: List<ItemTrigger> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
) {
    val canSave: Boolean get() = title.isNotBlank()
}

class TaskEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private var loadedFor: List<Any>? = null
    private var originalAttachments: List<Attachment> = emptyList()
    private var original: Task? = null
    private var nextStepKey = 1L

    var draft by mutableStateOf(TaskDraft())
        private set
    var loaded by mutableStateOf(false)
        private set

    /** Loads task [taskId], or starts a new one in [listId] due on [dueEpochDay] (-1: no date),
     * filled in from quick-add [text] ("Call mum tomorrow 6pm #family"). */
    fun load(taskId: Long, listId: Long, dueEpochDay: Long, text: String = "") {
        val key = listOf(taskId, listId, dueEpochDay, text)
        if (loadedFor == key) return
        loadedFor = key
        viewModelScope.launch {
            val task = if (taskId != 0L) db.tasks().get(taskId) else null
            original = task
            draft = if (task != null) {
                TaskDraft(
                    id = task.id,
                    listId = task.listId,
                    title = task.title,
                    notes = task.notes,
                    priority = task.priority,
                    dueDate = task.dueDate,
                    dueMinute = task.dueMinute,
                    reminderOffsets = task.reminderOffsets,
                    recurrence = task.recurrence,
                    nagLevel = task.nagLevel,
                    challenge = task.challenge,
                    challengeKey = task.challengeKey,
                    steps = db.subtasks().getForTask(task.id).map { StepDraft(nextStepKey++, it.title, it.done) },
                    triggers = db.triggers().getFor(SourceType.TASK, task.id),
                    attachments = db.attachments().getFor(task.id).also { originalAttachments = it },
                )
            } else {
                val base = TaskDraft(
                    listId = listId.takeIf { it != 0L } ?: AppDatabase.INBOX_ID,
                    dueDate = dueEpochDay.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
                )
                if (text.isBlank()) base else fromText(base, text)
            }
            loaded = true
        }
    }

    /** What quick add understood; a #list that doesn't match one is left in the title. */
    private suspend fun fromText(base: TaskDraft, text: String): TaskDraft {
        val parsed = QuickAddParser.parse(text, LocalDate.now())
        val list = parsed.listName?.let { name -> db.lists().getAll().find { it.name.equals(name, ignoreCase = true) } }
        val title = if (parsed.listName != null && list == null) "${parsed.title} #${parsed.listName}" else parsed.title
        return base.copy(
            title = title,
            listId = list?.id ?: base.listId,
            dueDate = parsed.dueDate ?: base.dueDate,
            dueMinute = parsed.dueMinute,
            reminderOffsets = if (parsed.dueMinute != null) listOf(0) else emptyList(),
            recurrence = parsed.recurrence,
            priority = parsed.priority ?: base.priority,
            nagLevel = parsed.nag,
        )
    }

    fun update(change: (TaskDraft) -> TaskDraft) {
        draft = change(draft)
    }

    /** Sets the due time; the first time one is set, the task also reminds at it. */
    fun setDueMinute(minute: Int?) = update {
        val offsets = if (minute != null && it.dueMinute == null && it.reminderOffsets.isEmpty()) listOf(0) else it.reminderOffsets
        it.copy(dueMinute = minute, reminderOffsets = offsets, dueDate = it.dueDate ?: LocalDate.now().takeIf { minute != null })
    }

    /** Clearing the date clears what depends on it: time, reminders and repeat. */
    fun setDueDate(date: LocalDate?) = update {
        if (date == null) it.copy(dueDate = null, dueMinute = null, reminderOffsets = emptyList(), recurrence = Recurrence.NONE)
        else it.copy(dueDate = date)
    }

    fun toggleOffset(minutesBefore: Int) = update {
        val offsets = if (minutesBefore in it.reminderOffsets) it.reminderOffsets - minutesBefore else (it.reminderOffsets + minutesBefore).sorted()
        it.copy(reminderOffsets = offsets, dueDate = it.dueDate ?: LocalDate.now())
    }

    fun setRecurrence(recurrence: Recurrence) = update {
        it.copy(recurrence = recurrence, dueDate = it.dueDate ?: LocalDate.now().takeIf { recurrence.repeats })
    }

    fun addStep(title: String) {
        if (title.isBlank()) return
        update { it.copy(steps = it.steps + StepDraft(nextStepKey++, title.trim())) }
    }

    fun updateStep(key: Long, change: (StepDraft) -> StepDraft) = update { draft ->
        draft.copy(steps = draft.steps.map { if (it.key == key) change(it) else it })
    }

    fun removeStep(key: Long) = update { draft -> draft.copy(steps = draft.steps.filterNot { it.key == key }) }

    fun addAttachment(name: String, uri: String, mimeType: String) = update {
        it.copy(attachments = it.attachments + Attachment(taskId = it.id, name = name, uri = uri, mimeType = mimeType))
    }

    fun removeAttachment(attachment: Attachment) = update { draft -> draft.copy(attachments = draft.attachments - attachment) }

    fun save(onSaved: () -> Unit) {
        val d = draft
        if (!d.canSave) return
        viewModelScope.launch {
            val base = original ?: Task(listId = d.listId, title = d.title)
            val task = base.copy(
                listId = d.listId,
                title = d.title.trim(),
                notes = d.notes.trim(),
                priority = d.priority,
                dueDate = d.dueDate,
                dueMinute = d.dueMinute.takeIf { d.dueDate != null },
                reminderOffsets = if (d.dueDate != null) d.reminderOffsets else emptyList(),
                recurrence = if (d.dueDate != null) d.recurrence else Recurrence.NONE,
                nagLevel = d.nagLevel,
                challenge = d.challenge,
                challengeKey = d.challengeKey,
            )
            val steps = d.steps.map { Subtask(taskId = task.id, title = it.title, done = it.done) }
            val id = TaskRepository.saveTask(getApplication(), task, steps, d.triggers)
            val attachments = db.attachments()
            originalAttachments.filter { it !in d.attachments }.forEach { attachments.delete(it) }
            d.attachments.filter { it.id == 0L }.forEach { attachments.insert(it.copy(taskId = id)) }
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = draft.id
        viewModelScope.launch {
            if (id != 0L) TaskRepository.deleteTask(getApplication(), id)
            onDeleted()
        }
    }
}
