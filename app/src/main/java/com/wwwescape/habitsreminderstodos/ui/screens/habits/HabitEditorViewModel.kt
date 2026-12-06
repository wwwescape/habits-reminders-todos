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
import java.time.LocalDate

class HabitEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.get(application)
    private var loadedFor: Long? = null

    var habit by mutableStateOf(Habit(name = "", color = ListColors.first()))
        private set
    var triggers by mutableStateOf<List<ItemTrigger>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    /** The saved start date of the habit being edited; null for a new one. */
    var savedStart by mutableStateOf<LocalDate?>(null)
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
            savedStart = existing?.startDate
            targetText = com.wwwescape.habitsreminderstodos.util.formatAmount(habit.target)
            triggers = if (existing != null) db.triggers().getFor(SourceType.HABIT, existing.id) else emptyList()
            loaded = true
        }
    }

    /** The emoji was picked by hand, so the name no longer suggests one. */
    private var emojiPicked = false

    fun update(change: (Habit) -> Habit) {
        habit = change(habit)
    }

    /** Typing the name: a new habit's emoji follows it ("Drink water" → 💧) until one is picked. */
    fun setName(name: String) = update {
        val guessed = if (!emojiPicked && it.id == 0L) com.wwwescape.habitsreminderstodos.data.habits.HabitEmoji.guess(name) else it.emoji
        it.copy(name = name, emoji = guessed)
    }

    fun setEmoji(emoji: String) {
        emojiPicked = true
        update { it.copy(emoji = emoji) }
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

    /** The first time added reminds at that time, unless told otherwise. */
    fun addTime(minute: Int) = update {
        it.copy(
            reminderMinutes = (it.reminderMinutes + minute).distinct().sorted(),
            reminderOffsets = if (it.reminderMinutes.isEmpty() && it.reminderOffsets.isEmpty()) listOf(0) else it.reminderOffsets,
        )
    }

    fun removeTime(minute: Int) = update { it.copy(reminderMinutes = it.reminderMinutes - minute) }

    fun toggleOffset(minutesBefore: Int) = update {
        it.copy(
            reminderOffsets = if (minutesBefore in it.reminderOffsets) it.reminderOffsets - minutesBefore
            else (it.reminderOffsets + minutesBefore).sorted(),
        )
    }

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
