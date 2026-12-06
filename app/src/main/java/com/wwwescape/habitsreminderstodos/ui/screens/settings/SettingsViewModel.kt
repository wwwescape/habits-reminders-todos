package com.wwwescape.habitsreminderstodos.ui.screens.settings

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wwwescape.habitsreminderstodos.data.backup.Backup
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.settings.DailyRoutine
import com.wwwescape.habitsreminderstodos.data.reminders.ReminderChannel
import com.wwwescape.habitsreminderstodos.data.reminders.ReminderNotifier
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.schedule.QuietHours
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.habitsreminderstodos.data.settings.AppSettings
import com.wwwescape.habitsreminderstodos.data.settings.ColorTheme
import com.wwwescape.habitsreminderstodos.data.settings.FollowUp
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import com.wwwescape.habitsreminderstodos.data.settings.SnoozeLength
import com.wwwescape.habitsreminderstodos.data.settings.ThemeContrast
import com.wwwescape.habitsreminderstodos.data.settings.ThemeMode
import com.wwwescape.habitsreminderstodos.data.settings.WeekStart
import com.wwwescape.habitsreminderstodos.ui.alarm.AlarmActivity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Where a backup or restore stands, for the Backup section. */
sealed interface BackupState {
    data object Idle : BackupState
    data object Working : BackupState
    data object Exported : BackupState
    data object Restored : BackupState
    data class Failed(val message: String?) : BackupState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val settings: StateFlow<AppSettings> = SettingsRepository.settingsFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private fun save(block: suspend (Context) -> Unit) {
        viewModelScope.launch { block(getApplication()) }
    }

    fun setThemeMode(mode: ThemeMode) = save { SettingsRepository.setThemeMode(it, mode) }
    fun setDynamicColor(enabled: Boolean) = save { SettingsRepository.setDynamicColor(it, enabled) }
    fun setColorTheme(theme: ColorTheme) = save { SettingsRepository.setColorTheme(it, theme) }
    fun setThemeContrast(contrast: ThemeContrast) = save { SettingsRepository.setThemeContrast(it, contrast) }
    fun setPureDark(enabled: Boolean) = save { SettingsRepository.setPureDark(it, enabled) }
    fun setAbsoluteDark(enabled: Boolean) = save { SettingsRepository.setAbsoluteDark(it, enabled) }
    fun setSnooze(snooze: SnoozeLength) = save { SettingsRepository.setSnooze(it, snooze) }
    fun setFollowUp(followUp: FollowUp) = save { SettingsRepository.setFollowUp(it, followUp) }
    fun setFullScreen(enabled: Boolean) = save { SettingsRepository.setFullScreen(it, enabled) }
    fun setWeekStart(weekStart: WeekStart) = save { SettingsRepository.setWeekStart(it, weekStart) }
    fun setDefaultNag(nag: NagLevel) = save { SettingsRepository.setDefaultNag(it, nag) }
    fun setDefaultReminderMinute(minute: Int) = save {
        SettingsRepository.setDefaultReminderMinute(it, minute)
        Reminders.sync(it)
    }
    fun setQuietHours(quiet: QuietHours) = save {
        SettingsRepository.setQuietHours(it, quiet)
        Reminders.sync(it)
    }

    fun setHabitNag(nag: NagLevel) = save { SettingsRepository.setHabitNag(it, nag) }
    fun setSnoozeBudget(budget: Int) = save { SettingsRepository.setSnoozeBudget(it, budget) }
    fun setEscalate(enabled: Boolean) = save { SettingsRepository.setEscalate(it, enabled) }
    fun setMaxRings(rings: Int) = save { SettingsRepository.setMaxRings(it, rings) }
    fun setCelebrations(enabled: Boolean) = save { SettingsRepository.setCelebrations(it, enabled) }
    fun setCompletionSound(enabled: Boolean) = save { SettingsRepository.setCompletionSound(it, enabled) }
    fun setDefaultChallenge(challenge: Challenge) = save { SettingsRepository.setDefaultChallenge(it, challenge) }
    fun setFocusMinutes(minutes: Int) = save { SettingsRepository.setFocusMinutes(it, minutes) }
    fun setStartMinutes(minutes: Int) = save { SettingsRepository.setStartMinutes(it, minutes) }
    fun setUncommittedNag(nag: NagLevel) = save {
        SettingsRepository.setUncommittedNag(it, nag)
        Reminders.sync(it)
    }
    fun setRoutine(routine: DailyRoutine) = save {
        SettingsRepository.setRoutine(it, routine)
        Reminders.sync(it)
    }

    /** Rings the sample reminder now, or after [delaySeconds] through a real alarm. */
    fun testReminder(delaySeconds: Int) {
        val app = getApplication<Application>()
        if (delaySeconds > 0) {
            Reminders.scheduleTest(app, delaySeconds)
            return
        }
        val fullScreen = settings.value.reminders.fullScreen
        ReminderNotifier.showTest(app, fullScreen)
        // A full-screen intent only takes over a locked or sleeping phone; while the app is open
        // Android shows it as a heads-up instead. Open the alarm screen directly, as a real
        // reminder would look on a locked phone (Medicine Reminder's "Test now" does the same).
        if (fullScreen && ReminderChannel.canNotify(app)) app.startActivity(AlarmActivity.testIntent(app))
    }

    var backupState by mutableStateOf<BackupState>(BackupState.Idle)
        private set

    fun exportBackup(uri: Uri) = runBackup(BackupState.Exported) { Backup.export(it, uri) }
    fun restoreBackup(uri: Uri) = runBackup(BackupState.Restored) { Backup.restore(it, uri) }
    fun clearBackupState() {
        backupState = BackupState.Idle
    }

    private fun runBackup(done: BackupState, block: suspend (Context) -> Unit) {
        if (backupState == BackupState.Working) return
        backupState = BackupState.Working
        viewModelScope.launch {
            backupState = runCatching { block(getApplication()) }
                .fold(onSuccess = { done }, onFailure = { BackupState.Failed(it.message) })
        }
    }
}
