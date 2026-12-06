package com.wwwescape.habitsreminderstodos.data.backup

import android.content.Context
import android.net.Uri
import com.wwwescape.habitsreminderstodos.data.db.AppDatabase
import com.wwwescape.habitsreminderstodos.data.reminders.Reminders
import com.wwwescape.habitsreminderstodos.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Saves everything to a file the user picks, and puts it all back from one. */
object Backup {

    fun suggestedFileName(today: LocalDate = LocalDate.now()): String =
        "habits-reminders-todos-${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}.json"

    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val dao = AppDatabase.get(context).backup()
        val data = BackupData(
            lists = dao.lists(),
            tasks = dao.tasks(),
            subtasks = dao.subtasks(),
            events = dao.events(),
            settings = SettingsRepository.allPreferences(context),
            habitGroups = dao.habitGroups(),
            habits = dao.habits(),
            habitEntries = dao.habitEntries(),
            habitPauses = dao.habitPauses(),
            places = dao.places(),
            triggers = dao.triggers(),
            commitments = dao.commitments(),
        )
        val text = BackupFormat.encode(data, appVersion(context), System.currentTimeMillis())
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupException("Can't write the file")
        stream.bufferedWriter().use { it.write(text) }
    }

    /** Replaces everything with the backup at [uri], then sets up its reminders from now on. */
    suspend fun restore(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri) ?: throw BackupException("Can't read the file")
        val data = BackupFormat.decode(stream.bufferedReader().use { it.readText() })
        val now = System.currentTimeMillis()
        // Reminders from before the restore stay quiet: only what's still ahead rings.
        val restored = data.copy(
            tasks = data.tasks.map { it.copy(remindFrom = now) },
            habits = data.habits.map { it.copy(remindFrom = now) },
        )
        AppDatabase.get(context).backup().replaceAll(restored)
        if (data.settings.isNotEmpty()) SettingsRepository.restorePreferences(context, data.settings)
        Reminders.sync(context)
    }

    private fun appVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
}
