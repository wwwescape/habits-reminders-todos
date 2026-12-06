package com.wwwescape.habitsreminderstodos.data.parse

import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.db.Priority
import com.wwwescape.habitsreminderstodos.data.schedule.Recurrence
import com.wwwescape.habitsreminderstodos.data.schedule.RepeatKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** What quick add understood from one line of text. Anything it didn't understand stays in [title]. */
data class ParsedTask(
    val title: String,
    val dueDate: LocalDate? = null,
    val dueMinute: Int? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    val priority: Priority? = null,
    val listName: String? = null,
    val nag: NagLevel? = null,
    /** Where in the text each understood word is, for highlighting it as it's typed. */
    val parts: List<ParsedPart> = emptyList(),
)

/** What an understood word set: when (date, time or repeat), the list, priority or nag level. */
enum class PartKind { WHEN, LIST, PRIORITY, NAG }

/** Characters [start] until [end] of the typed text were understood as [kind]. */
data class ParsedPart(val start: Int, val end: Int, val kind: PartKind)

/**
 * Reads "Call mum tomorrow 6pm #family !high @alarm" or "Gym every mon,wed,fri 7:00" into a task.
 * English only, and deliberately forgiving: a word it can't place is part of the title. Pure, so
 * it's unit-tested.
 */
object QuickAddParser {

    private val weekdayNames: Map<String, DayOfWeek> = buildMap {
        DayOfWeek.entries.forEach { day ->
            val full = day.name.lowercase()
            put(full, day)
            put(full.take(3), day)
        }
        put("tues", DayOfWeek.TUESDAY)
        put("wednes", DayOfWeek.WEDNESDAY)
        put("thur", DayOfWeek.THURSDAY)
        put("thurs", DayOfWeek.THURSDAY)
    }

    private val monthNames: Map<String, Month> = buildMap {
        Month.entries.forEach { month ->
            val full = month.name.lowercase()
            put(full, month)
            put(full.take(3), month)
        }
        put("sept", Month.SEPTEMBER)
    }

    private val timeRegex = Regex("""^(\d{1,2})(?::(\d{2}))?(am|pm|a|p|h)?$""")
    private val ordinalRegex = Regex("""^(\d{1,2})(st|nd|rd|th)?$""")

    fun parse(text: String, today: LocalDate): ParsedTask {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        val used = BooleanArray(tokens.size)
        var date: LocalDate? = null
        var minute: Int? = null
        var recurrence = Recurrence.NONE
        var priority: Priority? = null
        var listName: String? = null
        var nag: NagLevel? = null

        fun lower(i: Int) = tokens.getOrNull(i)?.lowercase()?.trimEnd(',', '.')
        fun use(vararg idx: Int) = idx.forEach { used[it] = true }
        // Everything understood is a date or time unless marked otherwise here.
        val kinds = arrayOfNulls<PartKind>(tokens.size)
        fun useAs(kind: PartKind, idx: Int) { used[idx] = true; kinds[idx] = kind }

        var i = 0
        while (i < tokens.size) {
            val raw = tokens[i]
            val w = lower(i)!!
            when {
                raw.startsWith("#") && raw.length > 1 -> { listName = raw.drop(1).replace('_', ' '); useAs(PartKind.LIST, i) }
                raw == "!!" || w == "!high" || w == "!!!" -> { priority = Priority.HIGH; useAs(PartKind.PRIORITY, i) }
                w == "!medium" || w == "!med" || raw == "!" -> { priority = Priority.MEDIUM; useAs(PartKind.PRIORITY, i) }
                w == "!low" -> { priority = Priority.LOW; useAs(PartKind.PRIORITY, i) }
                w.startsWith("@") && nagFor(w.drop(1)) != null -> { nag = nagFor(w.drop(1)); useAs(PartKind.NAG, i) }
                w == "today" || w == "tonight" -> {
                    date = today; use(i)
                    if (w == "tonight" && minute == null) minute = 20 * 60
                }
                w == "tomorrow" || w == "tmr" || w == "tmrw" -> { date = today.plusDays(1); use(i) }
                w == "every" || w == "daily" || w == "weekly" || w == "monthly" || w == "yearly" || w == "weekdays" -> {
                    val (rule, consumed) = repeatRule(tokens, i)
                    if (rule != null) {
                        recurrence = rule
                        for (k in i until i + consumed) used[k] = true
                        i += consumed
                        continue
                    }
                }
                w == "in" && lower(i + 1)?.toIntOrNull() != null && lower(i + 2) != null -> {
                    val n = lower(i + 1)!!.toInt().toLong()
                    val unit = lower(i + 2)!!
                    val d = when {
                        unit.startsWith("day") -> today.plusDays(n)
                        unit.startsWith("week") -> today.plusWeeks(n)
                        unit.startsWith("month") -> today.plusMonths(n)
                        else -> null
                    }
                    if (d != null) { date = d; use(i, i + 1, i + 2); i += 3; continue }
                }
                (w == "on" || w == "next" || w == "this") && lower(i + 1) != null && weekdayNames[lower(i + 1)] != null -> {
                    val day = weekdayNames[lower(i + 1)]!!
                    date = if (w == "next") today.with(TemporalAdjusters.next(day)) else today.with(TemporalAdjusters.nextOrSame(day))
                    use(i, i + 1); i += 2; continue
                }
                // Only full day names on their own: "sun cream" isn't a date.
                weekdayNames[w] != null && w.length >= 6 -> {
                    date = today.with(TemporalAdjusters.nextOrSame(weekdayNames[w]!!)); use(i)
                }
                (w == "at" || w == "@") && lower(i + 1)?.let { parseTime(it) } != null -> {
                    val t = lower(i + 1)!!
                    val parsed = parseTime(t)!!
                    // "at 5" means 5pm: a bare hour from 1 to 7 is the afternoon.
                    minute = if (t.toIntOrNull() in 1..7) parsed + 12 * 60 else parsed
                    use(i, i + 1); i += 2; continue
                }
                w == "noon" -> { minute = 12 * 60; use(i) }
                w == "midnight" -> { minute = 0; use(i) }
                w == "morning" && i > 0 && used[i - 1] -> { if (minute == null) minute = 9 * 60; use(i) }
                w == "evening" && i > 0 && used[i - 1] -> { if (minute == null) minute = 19 * 60; use(i) }
                looksLikeTime(w) -> { minute = parseTime(w); use(i) }
                else -> {
                    // "on 12 Dec", "12 Dec", "Dec 12", "12/12".
                    val start = if (w == "on" && lower(i + 1) != null) i + 1 else i
                    val found = dateAt(tokens, start, today)
                    if (found != null) {
                        date = found.first
                        for (k in i until start + found.second) used[k] = true
                        i = start + found.second
                        continue
                    }
                }
            }
            i++
        }

        if (recurrence.kind == RepeatKind.MONTHLY_DAY && recurrence.monthDay == ANY_DAY) {
            recurrence = recurrence.copy(monthDay = (date ?: today).dayOfMonth)
        }
        if (recurrence.repeats && date == null) date = recurrence.firstOnOrAfter(today)
        if (minute != null && date == null) date = today
        val title = tokens.filterIndexed { idx, _ -> !used[idx] }.joinToString(" ").trim().trimEnd(',')
        // The same words as [tokens], in the same order, with where they sit in [text].
        val parts = tokenRegex.findAll(text).mapIndexedNotNull { idx, match ->
            if (idx < used.size && used[idx]) ParsedPart(match.range.first, match.range.last + 1, kinds[idx] ?: PartKind.WHEN) else null
        }.toList()
        return ParsedTask(
            title = title.ifBlank { text.trim() },
            dueDate = date,
            dueMinute = minute,
            recurrence = recurrence,
            priority = priority,
            listName = listName,
            nag = nag,
            parts = parts,
        )
    }

    private val tokenRegex = Regex("""\S+""")

    private fun nagFor(word: String): NagLevel? = when (word) {
        "gentle" -> NagLevel.GENTLE
        "persistent", "nag" -> NagLevel.PERSISTENT
        "alarm" -> NagLevel.ALARM
        "relentless" -> NagLevel.RELENTLESS
        else -> null
    }

    /** A token that is clearly a time: has am/pm, a colon, or an "h". A bare number isn't. */
    private fun looksLikeTime(w: String): Boolean {
        val m = timeRegex.matchEntire(w) ?: return false
        return (m.groupValues[2].isNotEmpty() || m.groupValues[3].isNotEmpty()) && parseTime(w) != null
    }

    /** "9", "9am", "9:30pm", "18:00", "18h" as minutes of the day, or null. */
    fun parseTime(w: String): Int? {
        val m = timeRegex.matchEntire(w) ?: return null
        var hour = m.groupValues[1].toInt()
        val min = m.groupValues[2].takeIf { it.isNotEmpty() }?.toInt() ?: 0
        if (min > 59) return null
        when (m.groupValues[3]) {
            "am", "a" -> { if (hour !in 1..12) return null; if (hour == 12) hour = 0 }
            "pm", "p" -> { if (hour !in 1..12) return null; if (hour != 12) hour += 12 }
            else -> if (hour > 23) return null
        }
        return hour * 60 + min
    }

    /** A date starting at [i]: the date and how many tokens it took. */
    private fun dateAt(tokens: List<String>, i: Int, today: LocalDate): Pair<LocalDate, Int>? {
        fun lower(k: Int) = tokens.getOrNull(k)?.lowercase()?.trimEnd(',', '.')
        val a = lower(i) ?: return null
        val b = lower(i + 1)
        // 12/12 or 12/12/2027 (day first).
        Regex("""^(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?$""").matchEntire(a)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            val year = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            return build(day, month, year, today)?.let { it to 1 }
        }
        // 12 Dec / 12th December.
        val dayFirst = ordinalRegex.matchEntire(a)?.groupValues?.get(1)?.toInt()
        if (dayFirst != null && b != null && monthNames[b] != null) {
            return build(dayFirst, monthNames[b]!!.value, null, today)?.let { it to 2 }
        }
        // Dec 12 / December 12th.
        if (monthNames[a] != null && b != null) {
            val day = ordinalRegex.matchEntire(b)?.groupValues?.get(1)?.toInt()
            if (day != null) return build(day, monthNames[a]!!.value, null, today)?.let { it to 2 }
        }
        return null
    }

    /** That day this year, or next year if it has passed. */
    private fun build(day: Int, month: Int, year: Int?, today: LocalDate): LocalDate? {
        if (month !in 1..12) return null
        val y = year ?: today.year
        val date = runCatching { LocalDate.of(y, month, day) }.getOrNull() ?: return null
        return if (year == null && date < today) date.plusYears(1) else date
    }

    /** "every day", "every 3 days", "every week on mon,wed", "every weekday", "every month on the
     * 1st", "every year", "daily", "weekly", "every 2 weeks", "every friday". */
    private fun repeatRule(tokens: List<String>, i: Int): Pair<Recurrence?, Int> {
        fun lower(k: Int) = tokens.getOrNull(k)?.lowercase()?.trimEnd('.')
        when (lower(i)?.trimEnd(',')) {
            "daily" -> return Recurrence(RepeatKind.DAILY) to 1
            "weekly" -> return Recurrence(RepeatKind.WEEKLY, weekdays = 0) to 1
            "monthly" -> return Recurrence(RepeatKind.MONTHLY_DAY, monthDay = ANY_DAY) to 1
            "yearly" -> return Recurrence(RepeatKind.YEARLY) to 1
            "weekdays" -> return Recurrence(RepeatKind.WEEKLY, weekdays = WORKDAYS) to 1
        }
        var k = i + 1
        var interval = 1
        lower(k)?.toIntOrNull()?.let { interval = it.coerceIn(1, 365); k++ }
        if (lower(k) == "other") { interval = 2; k++ }
        val unit = lower(k) ?: return null to 0
        return when {
            unit.startsWith("day") -> Recurrence(RepeatKind.DAILY, interval = interval) to (k + 1 - i)
            unit == "weekday" || unit == "weekdays" -> Recurrence(RepeatKind.WEEKLY, weekdays = WORKDAYS) to (k + 1 - i)
            unit == "weekend" || unit == "weekends" ->
                Recurrence(RepeatKind.WEEKLY, weekdays = mask(listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))) to (k + 1 - i)
            unit.startsWith("week") -> {
                var end = k + 1
                if (lower(end) == "on") end++
                val (days, taken) = weekdayList(tokens, end)
                Recurrence(RepeatKind.WEEKLY, interval = interval, weekdays = mask(days)) to (if (taken > 0) end + taken - i else k + 1 - i)
            }
            unit.startsWith("month") -> {
                var end = k + 1
                if (lower(end) == "on") end++
                if (lower(end) == "the") end++
                val day = lower(end)?.let { ordinalRegex.matchEntire(it)?.groupValues?.get(1)?.toInt() }?.takeIf { it in 1..31 }
                if (day != null) Recurrence(RepeatKind.MONTHLY_DAY, interval = interval, monthDay = day) to (end + 1 - i)
                else Recurrence(RepeatKind.MONTHLY_DAY, interval = interval, monthDay = ANY_DAY) to (k + 1 - i)
            }
            unit.startsWith("year") -> Recurrence(RepeatKind.YEARLY, interval = interval) to (k + 1 - i)
            weekdayNames[unit.trimEnd(',')] != null -> {
                val (days, taken) = weekdayList(tokens, k)
                Recurrence(RepeatKind.WEEKLY, interval = interval, weekdays = mask(days)) to (k + taken - i)
            }
            else -> null to 0
        }
    }

    /** "mon,wed,fri", "mon wed", "monday and friday", from [start]: the days and tokens used. */
    private fun weekdayList(tokens: List<String>, start: Int): Pair<List<DayOfWeek>, Int> {
        val days = mutableListOf<DayOfWeek>()
        var k = start
        while (k < tokens.size) {
            val t = tokens[k].lowercase().trimEnd('.')
            if (t == "and" || t == "&") { k++; continue }
            val parts = t.split(',').filter { it.isNotEmpty() }
            val found = parts.mapNotNull { weekdayNames[it] }
            if (found.isEmpty() || found.size != parts.size) break
            days += found
            k++
        }
        // A trailing "and" isn't part of the list.
        while (k > start && tokens[k - 1].lowercase() in setOf("and", "&")) k--
        return days to (k - start)
    }

    /** "Every month" with no day given: the due date's day, filled in once that's known. */
    private const val ANY_DAY = -99

    private fun mask(days: Collection<DayOfWeek>) = Recurrence.weekdayMask(days)

    private val WORKDAYS = Recurrence.weekdayMask(
        listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    )
}
