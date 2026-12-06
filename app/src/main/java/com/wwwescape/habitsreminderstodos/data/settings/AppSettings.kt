package com.wwwescape.habitsreminderstodos.data.settings

import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.schedule.QuietHours
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** [seedHue] is a 0-359 HSV hue driving [com.wwwescape.habitsreminderstodos.ui.theme.generateColorScheme].
 * DEFAULT (null) keeps the app's own hand-authored static palette (see Color.kt) instead of a
 * generated one. Ignored entirely when dynamic color is on, which takes precedence. */
enum class ColorTheme(val seedHue: Float?) {
    DEFAULT(null),
    OCEAN(205f),
    FOREST(140f),
    SUNSET(25f),
    GRAPE(280f),
    ROSE(340f),
    SLATE(220f),
    GOLD(45f),
    TEAL(175f),
    PLUM(300f),
    MOSS(95f),
    CORAL(12f),
    INDIGO(245f),
    MUSTARD(55f),
    CRIMSON(355f),
    MINT(160f),
    PERIWINKLE(230f),
}

/** Only affects (or only makes sense for) dark theme. */
enum class ThemeContrast { STANDARD, MEDIUM, HIGH }

/** How long "Snooze" waits before reminding again. */
enum class SnoozeLength(val minutes: Int) { FIVE(5), TEN(10), FIFTEEN(15), THIRTY(30), SIXTY(60) }

/** If a reminder goes unanswered, ring it again after this long, for as long as it stays
 * unanswered. [minutes] is null for OFF. */
enum class FollowUp(val minutes: Int?) { OFF(null), FIVE(5), TEN(10), FIFTEEN(15), THIRTY(30) }

data class ReminderSettings(
    val snooze: SnoozeLength = SnoozeLength.TEN,
    val followUp: FollowUp = FollowUp.TEN,
    /** Open the full-screen reminder (over the lock screen) rather than only a notification. */
    val fullScreen: Boolean = true,
    /** The nag level for tasks committed for today, in lists that don't say. */
    val defaultNag: NagLevel = NagLevel.ALARM,
    /** The nag level for tasks that aren't among today's commitments and don't pick their own:
     * quiet by default, so the few rings that matter stand out. */
    val uncommittedNag: NagLevel = NagLevel.GENTLE,
    /** When a task due "any time" on a day reminds, as minutes of the day. */
    val defaultReminderMinute: Int = 9 * 60,
    val quietHours: QuietHours = QuietHours(),
    /** The nag level for habits that don't say. */
    val habitNag: NagLevel = NagLevel.PERSISTENT,
    /** Snoozes a relentless reminder gets per ring, each half as long as the last. */
    val snoozeBudget: Int = 3,
    /** Rings before an unanswered reminder stops nagging and waits on Today (0: no limit).
     * Relentless reminders don't stop. */
    val maxRings: Int = DEFAULT_MAX_RINGS,
    /** Ignored reminders come back sooner, and persistent ones turn into alarms. */
    val escalate: Boolean = true,
    /** The challenge relentless reminders ask for when the item doesn't pick one. */
    val defaultChallenge: Challenge = Challenge.HOLD,
    /** "Start": the short first focus session a ring offers. */
    val startMinutes: Int = 2,
    /** "Keep going": how much a focus session is extended by. */
    val focusMinutes: Int = 10,
) {
    companion object {
        const val DEFAULT_MAX_RINGS = 3
        /** 0 is no limit. */
        val MAX_RINGS_CHOICES = listOf(1, 2, 3, 5, 10, 0)
    }
}

/** The morning plan (pick today's few) and the evening review. */
data class DailyRoutine(
    val planEnabled: Boolean = true,
    val planMinute: Int = 8 * 60,
    val reviewEnabled: Boolean = true,
    val reviewMinute: Int = 21 * 60,
    /** How many tasks the morning plan lets you commit to. */
    val dailyCommitments: Int = DEFAULT_COMMITMENTS,
) {
    companion object {
        const val DEFAULT_COMMITMENTS = 3
        val COMMITMENT_CHOICES = 1..5
    }
}

/** The first day of the week on the Today screen's date row and in weekday pickers. */
enum class WeekStart(val day: DayOfWeek) {
    SUNDAY(DayOfWeek.SUNDAY),
    MONDAY(DayOfWeek.MONDAY);

    companion object {
        /** What the phone's region uses, until the user picks: Sunday in the US, Monday in most
         * of Europe, and so on. */
        fun forLocale(locale: Locale = Locale.getDefault()): WeekStart =
            if (WeekFields.of(locale).firstDayOfWeek == DayOfWeek.SUNDAY) SUNDAY else MONDAY
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val colorTheme: ColorTheme = ColorTheme.DEFAULT,
    val themeContrast: ThemeContrast = ThemeContrast.STANDARD,
    val pureDark: Boolean = false,
    val absoluteDark: Boolean = false,
    val reminders: ReminderSettings = ReminderSettings(),
    val weekStart: WeekStart = WeekStart.forLocale(),
    val routine: DailyRoutine = DailyRoutine(),
    val feel: FunSettings = FunSettings(),
)

/** What makes finishing feel good. */
data class FunSettings(
    /** Confetti on finishing, the "plan done" moment and streak milestones. Also off when the
     * phone's animations are off. */
    val celebrations: Boolean = true,
    /** A soft tick on finishing, when the phone isn't on silent or vibrate. */
    val completionSound: Boolean = true,
    /** The Habits tab shows each habit's last few months as a grid, not just its week. */
    val habitGrid: Boolean = true,
    /** The epoch day the weekly recap was put away on, so it stays away that week. */
    val recapDismissedOn: Long = 0,
)
