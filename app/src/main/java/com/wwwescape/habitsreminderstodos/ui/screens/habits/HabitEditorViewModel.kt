package com.wwwescape.habitsreminderstodos.ui.screens.habits

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.habitsreminderstodos.data.HabitRepository
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.db.ItemTrigger
import com.wwwescape.habitsreminderstodos.data.db.SourceType
import com.wwwescape.habitsreminderstodos.ui.components.ListColors
import kotlinx.coroutines.launch

class HabitEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private var loadedFor: Long? = null

    var habit by mutableStateOf(Habit(name = "", color = ListColors.first()))
        private set
    var triggers by mutableStateOf<List<ItemTrigger>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    /** The target as typed, so "2." can be on its way to "2.5". */
    var targetText by mutableStateOf("1")
        private set

    fun load(habitId: Long) {
        if (loadedFor == habitId) return
        loadedFor = habitId
        viewModelScope.launch {
            val existing = if (habitId != 0L) db.habits().get(habitId) else null
            habit = existing ?: Habit(name = "", color = ListColors[db.habits().getAll().size % ListColors.size])
            targetText = com.wwwescape.habitsreminderstodos.util.formatAmount(habit.target)
            triggers = if (existing != null) db.triggers().getFor(SourceType.HABIT, existing.id) else emptyList()
            loaded = true
        }
    }

    fun update(change: (Habit) -> Habit) {
        habit = change(habit)
    }

    fun setType(type: HabitType) = update {
        it.copy(type = type, target = if (type == HabitType.MEASURABLE) it.target.coerceAtLeast(1.0) else 1.0)
    }

    fun setTarget(text: String) {
        targetText = text.filter { it.isDigit() || it == '.' }.take(7)
        targetText.toDoubleOrNull()?.takeIf { it > 0 }?.let { value -> update { it.copy(target = value) } }
    }

    fun updateTriggers(value: List<ItemTrigger>) {
        triggers = value
    }

    fun addReminder(minute: Int) = update { it.copy(reminderMinutes = (it.reminderMinutes + minute).distinct().sorted()) }
    fun removeReminder(minute: Int) = update { it.copy(reminderMinutes = it.reminderMinutes - minute) }

    val canSave: Boolean get() = habit.name.isNotBlank() && habit.target > 0

    fun save(onSaved: () -> Unit) {
        if (!canSave) return
        val h = habit.copy(name = habit.name.trim(), notes = habit.notes.trim(), unit = habit.unit.trim())
        viewModelScope.launch {
            HabitRepository.saveHabit(getApplication(), h, triggers)
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = habit.id
        viewModelScope.launch {
            if (id != 0L) HabitRepository.deleteHabit(getApplication(), id)
            onDeleted()
        }
    }
}
