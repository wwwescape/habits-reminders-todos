package com.wwwescape.habitsreminderstodos.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.schedule.QuietHours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Mirrors [ThemeMode] outside DataStore, which is Flow-only/async. [MainActivity] reads this
 * synchronously in `attachBaseContext`, before any Compose or DataStore code can run, so the
 * window's initial (pre-Compose) theme resolution honors the user's choice instead of always
 * following the raw system day/night setting. */
const val THEME_PREFS_NAME = "theme_prefs_sync"
const val THEME_MODE_PREF_KEY = "theme_mode"

object SettingsRepository {

    private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
    private val DYNAMIC_COLOR_KEY = booleanPreferencesKey("dynamic_color")
    private val COLOR_THEME_KEY = stringPreferencesKey("color_theme")
    private val THEME_CONTRAST_KEY = stringPreferencesKey("theme_contrast")
    private val PURE_DARK_KEY = booleanPreferencesKey("pure_dark")
    private val ABSOLUTE_DARK_KEY = booleanPreferencesKey("absolute_dark")
    private val SNOOZE_KEY = stringPreferencesKey("snooze")
    private val FOLLOW_UP_KEY = stringPreferencesKey("follow_up")
    private val FULL_SCREEN_KEY = booleanPreferencesKey("full_screen")
    private val WEEK_START_KEY = stringPreferencesKey("week_start")
    private val DEFAULT_NAG_KEY = stringPreferencesKey("default_nag")
    private val DEFAULT_REMINDER_MINUTE_KEY = intPreferencesKey("default_reminder_minute")
    private val QUIET_ENABLED_KEY = booleanPreferencesKey("quiet_enabled")
    private val QUIET_START_KEY = intPreferencesKey("quiet_start")
    private val QUIET_END_KEY = intPreferencesKey("quiet_end")
    private val QUIET_ALARMS_KEY = booleanPreferencesKey("quiet_alarms_break_through")
    private val HABIT_NAG_KEY = stringPreferencesKey("habit_nag")
    private val SNOOZE_BUDGET_KEY = intPreferencesKey("snooze_budget")
    private val ESCALATE_KEY = booleanPreferencesKey("escalate")
    private val DEFAULT_CHALLENGE_KEY = stringPreferencesKey("default_challenge")
    private val FOCUS_MINUTES_KEY = intPreferencesKey("focus_minutes")
    // New keys with the redesign, so the plan and review start out on for everyone.
    private val PLAN_ENABLED_KEY = booleanPreferencesKey("morning_plan_enabled")
    private val PLAN_MINUTE_KEY = intPreferencesKey("plan_minute")
    private val REVIEW_ENABLED_KEY = booleanPreferencesKey("evening_review_enabled")
    private val COMMITMENTS_KEY = intPreferencesKey("daily_commitments")
    private val UNCOMMITTED_NAG_KEY = stringPreferencesKey("uncommitted_nag")
    private val START_MINUTES_KEY = intPreferencesKey("start_minutes")
    private val REVIEW_MINUTE_KEY = intPreferencesKey("review_minute")
    private val MAX_RINGS_KEY = intPreferencesKey("max_rings")
    private val CELEBRATIONS_KEY = booleanPreferencesKey("celebrations")
    private val COMPLETION_SOUND_KEY = booleanPreferencesKey("completion_sound")
    private val HABIT_GRID_KEY = booleanPreferencesKey("habit_grid")
    private val RECAP_DISMISSED_KEY = longPreferencesKey("recap_dismissed_on")

    fun settingsFlow(context: Context): Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[THEME_MODE_KEY].toEnumOrDefault(ThemeMode.SYSTEM),
            useDynamicColor = prefs[DYNAMIC_COLOR_KEY] ?: true,
            colorTheme = prefs[COLOR_THEME_KEY].toEnumOrDefault(ColorTheme.DEFAULT),
            themeContrast = prefs[THEME_CONTRAST_KEY].toEnumOrDefault(ThemeContrast.STANDARD),
            pureDark = prefs[PURE_DARK_KEY] ?: false,
            absoluteDark = prefs[ABSOLUTE_DARK_KEY] ?: false,
            reminders = ReminderSettings(
                snooze = prefs[SNOOZE_KEY].toEnumOrDefault(SnoozeLength.TEN),
                followUp = prefs[FOLLOW_UP_KEY].toEnumOrDefault(FollowUp.TEN),
                fullScreen = prefs[FULL_SCREEN_KEY] ?: true,
                defaultNag = prefs[DEFAULT_NAG_KEY].toEnumOrDefault(NagLevel.ALARM),
                uncommittedNag = prefs[UNCOMMITTED_NAG_KEY].toEnumOrDefault(NagLevel.GENTLE),
                startMinutes = prefs[START_MINUTES_KEY] ?: 2,
                defaultReminderMinute = prefs[DEFAULT_REMINDER_MINUTE_KEY] ?: (9 * 60),
                quietHours = QuietHours(
                    enabled = prefs[QUIET_ENABLED_KEY] ?: false,
                    start = prefs[QUIET_START_KEY] ?: (22 * 60),
                    end = prefs[QUIET_END_KEY] ?: (7 * 60),
                    alarmsBreakThrough = prefs[QUIET_ALARMS_KEY] ?: true,
                ),
                habitNag = prefs[HABIT_NAG_KEY].toEnumOrDefault(NagLevel.PERSISTENT),
                snoozeBudget = prefs[SNOOZE_BUDGET_KEY] ?: 3,
                maxRings = prefs[MAX_RINGS_KEY] ?: ReminderSettings.DEFAULT_MAX_RINGS,
                escalate = prefs[ESCALATE_KEY] ?: true,
                defaultChallenge = prefs[DEFAULT_CHALLENGE_KEY].toEnumOrDefault(Challenge.HOLD),
                focusMinutes = prefs[FOCUS_MINUTES_KEY] ?: 10,
            ),
            routine = DailyRoutine(
                planEnabled = prefs[PLAN_ENABLED_KEY] ?: true,
                planMinute = prefs[PLAN_MINUTE_KEY] ?: (8 * 60),
                reviewEnabled = prefs[REVIEW_ENABLED_KEY] ?: true,
                reviewMinute = prefs[REVIEW_MINUTE_KEY] ?: (21 * 60),
                dailyCommitments = prefs[COMMITMENTS_KEY] ?: DailyRoutine.DEFAULT_COMMITMENTS,
            ),
            weekStart = prefs[WEEK_START_KEY].toEnumOrDefault(WeekStart.forLocale()),
            feel = FunSettings(
                celebrations = prefs[CELEBRATIONS_KEY] ?: true,
                completionSound = prefs[COMPLETION_SOUND_KEY] ?: true,
                habitGrid = prefs[HABIT_GRID_KEY] ?: true,
                recapDismissedOn = prefs[RECAP_DISMISSED_KEY] ?: 0L,
            ),
        )
    }

    suspend fun current(context: Context): AppSettings = settingsFlow(context).first()

    suspend fun setThemeMode(context: Context, mode: ThemeMode) {
        context.settingsDataStore.edit { it[THEME_MODE_KEY] = mode.name }
        context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(THEME_MODE_PREF_KEY, mode.name).apply()
    }

    suspend fun setDynamicColor(context: Context, enabled: Boolean) = put(context, DYNAMIC_COLOR_KEY, enabled)
    suspend fun setColorTheme(context: Context, theme: ColorTheme) = put(context, COLOR_THEME_KEY, theme.name)
    suspend fun setThemeContrast(context: Context, contrast: ThemeContrast) = put(context, THEME_CONTRAST_KEY, contrast.name)
    suspend fun setPureDark(context: Context, enabled: Boolean) = put(context, PURE_DARK_KEY, enabled)
    suspend fun setAbsoluteDark(context: Context, enabled: Boolean) = put(context, ABSOLUTE_DARK_KEY, enabled)
    suspend fun setSnooze(context: Context, snooze: SnoozeLength) = put(context, SNOOZE_KEY, snooze.name)
    suspend fun setFollowUp(context: Context, followUp: FollowUp) = put(context, FOLLOW_UP_KEY, followUp.name)
    suspend fun setFullScreen(context: Context, enabled: Boolean) = put(context, FULL_SCREEN_KEY, enabled)
    suspend fun setWeekStart(context: Context, weekStart: WeekStart) = put(context, WEEK_START_KEY, weekStart.name)
    suspend fun setDefaultNag(context: Context, nag: NagLevel) = put(context, DEFAULT_NAG_KEY, nag.name)
    suspend fun setDefaultReminderMinute(context: Context, minute: Int) = put(context, DEFAULT_REMINDER_MINUTE_KEY, minute)
    suspend fun setHabitNag(context: Context, nag: NagLevel) = put(context, HABIT_NAG_KEY, nag.name)
    suspend fun setSnoozeBudget(context: Context, budget: Int) = put(context, SNOOZE_BUDGET_KEY, budget)
    suspend fun setEscalate(context: Context, enabled: Boolean) = put(context, ESCALATE_KEY, enabled)
    suspend fun setMaxRings(context: Context, rings: Int) = put(context, MAX_RINGS_KEY, rings)
    suspend fun setCelebrations(context: Context, enabled: Boolean) = put(context, CELEBRATIONS_KEY, enabled)
    suspend fun setCompletionSound(context: Context, enabled: Boolean) = put(context, COMPLETION_SOUND_KEY, enabled)
    suspend fun setHabitGrid(context: Context, enabled: Boolean) = put(context, HABIT_GRID_KEY, enabled)
    suspend fun dismissRecap(context: Context, epochDay: Long) = put(context, RECAP_DISMISSED_KEY, epochDay)
    suspend fun setDefaultChallenge(context: Context, challenge: Challenge) = put(context, DEFAULT_CHALLENGE_KEY, challenge.name)
    suspend fun setFocusMinutes(context: Context, minutes: Int) = put(context, FOCUS_MINUTES_KEY, minutes)
    suspend fun setStartMinutes(context: Context, minutes: Int) = put(context, START_MINUTES_KEY, minutes)
    suspend fun setUncommittedNag(context: Context, nag: NagLevel) = put(context, UNCOMMITTED_NAG_KEY, nag.name)
    suspend fun setRoutine(context: Context, routine: DailyRoutine) {
        context.settingsDataStore.edit {
            it[PLAN_ENABLED_KEY] = routine.planEnabled
            it[PLAN_MINUTE_KEY] = routine.planMinute
            it[REVIEW_ENABLED_KEY] = routine.reviewEnabled
            it[REVIEW_MINUTE_KEY] = routine.reviewMinute
            it[COMMITMENTS_KEY] = routine.dailyCommitments
        }
    }
    suspend fun setQuietHours(context: Context, quiet: QuietHours) {
        context.settingsDataStore.edit {
            it[QUIET_ENABLED_KEY] = quiet.enabled
            it[QUIET_START_KEY] = quiet.start
            it[QUIET_END_KEY] = quiet.end
            it[QUIET_ALARMS_KEY] = quiet.alarmsBreakThrough
        }
    }

    /** Every stored setting by key, for a backup. */
    suspend fun allPreferences(context: Context): Map<String, Any> =
        context.settingsDataStore.data.first().asMap().mapKeys { it.key.name }

    /** Replaces every setting with [values] from a backup, keeping each value's own type. */
    suspend fun restorePreferences(context: Context, values: Map<String, Any>) {
        context.settingsDataStore.edit { prefs ->
            prefs.clear()
            values.forEach { (name, value) ->
                @Suppress("UNCHECKED_CAST")
                when (value) {
                    is Boolean -> prefs[booleanPreferencesKey(name)] = value
                    is Int -> prefs[intPreferencesKey(name)] = value
                    is Long -> prefs[longPreferencesKey(name)] = value
                    is Float -> prefs[floatPreferencesKey(name)] = value
                    is String -> prefs[stringPreferencesKey(name)] = value
                    is Set<*> -> prefs[stringSetPreferencesKey(name)] = value as Set<String>
                }
            }
        }
        // Keep the synchronous theme mirror that MainActivity reads before DataStore is ready.
        setThemeMode(context, settingsFlow(context).first().themeMode)
    }

    private suspend fun <T> put(context: Context, key: Preferences.Key<T>, value: T) {
        context.settingsDataStore.edit { it[key] = value }
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T =
        this?.let { name -> runCatching { enumValueOf<T>(name) }.getOrNull() } ?: default
}
