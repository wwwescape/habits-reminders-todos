package com.wwwescape.habitsreminderstodos.ui.alarm

import android.content.Context
import com.wwwescape.habitsreminderstodos.data.TaskRepository
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.reminders.RingingItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * The answers, sent to the alarm engine. [onBreakDown] and [onOpenRoutine] leave the reminder
 * for another screen; how depends on where it's shown.
 */
class EngineActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onBreakDown: (RingingItem) -> Unit,
    private val onOpenRoutine: (RingingItem) -> Unit,
    /** Called once a focus session has started, e.g. to open the focus screen. */
    private val onFocused: (() -> Unit)? = null,
) : RingingActions {

    private fun act(block: suspend (Context) -> Unit) {
        val app = context.applicationContext
        scope.launch { block(app) }
    }

    override fun done(item: RingingItem, proof: String?) = act { Reminders.done(it, item.id, proof) }
    override fun checkIn(item: RingingItem, amount: Double) = act { Reminders.checkIn(it, item.id, amount) }
    override fun drop(item: RingingItem) = act { Reminders.drop(it, item.id) }
    override fun slip(item: RingingItem) = act { Reminders.slip(it, item.id) }
    override fun acknowledge(item: RingingItem) = act { Reminders.acknowledge(it, item.id) }
    override fun reschedule(item: RingingItem, at: LocalDateTime) = act { Reminders.reschedule(it, item.id, at) }
    override fun focus(item: RingingItem, minutes: Int) = act {
        Reminders.focus(it, item.id, minutes)
        onFocused?.invoke()
    }
    override fun stopFocus(item: RingingItem) = act { Reminders.stopFocus(it, item.id) }
    override fun shrink(item: RingingItem, step: String, minutes: Int) = act {
        item.task?.let { task -> TaskRepository.shrink(it, task.id, step) }
        Reminders.focus(it, item.id, minutes)
        onFocused?.invoke()
    }
    override fun toggleSubtask(subtask: Subtask, done: Boolean) = act { TaskRepository.setSubtaskDone(it, subtask.id, done) }
    override fun breakDown(item: RingingItem) = onBreakDown(item)
    override fun openRoutine(item: RingingItem) = onOpenRoutine(item)
}
