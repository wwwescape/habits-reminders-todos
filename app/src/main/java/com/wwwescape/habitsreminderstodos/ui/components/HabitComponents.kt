package com.wwwescape.habitsreminderstodos.ui.components

import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.util.currentLocale
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Habit
import com.wwwescape.habitsreminderstodos.data.db.HabitType
import com.wwwescape.habitsreminderstodos.data.habits.DayState
import com.wwwescape.habitsreminderstodos.data.habits.HabitHistory
import com.wwwescape.habitsreminderstodos.util.formatAmount
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.habitProgressText
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

/** The label read out for a day's state. */
fun dayStateLabelRes(state: DayState): Int = when (state) {
    DayState.DONE -> R.string.day_done
    DayState.CLEAN -> R.string.day_clean
    DayState.PARTIAL -> R.string.day_partial
    DayState.SKIPPED -> R.string.day_skipped
    DayState.SLIP -> R.string.day_slip
    DayState.MISSED -> R.string.day_missed
    DayState.PENDING -> R.string.day_pending
    DayState.PAUSED -> R.string.day_paused
    DayState.FUTURE, DayState.NOT_DUE, DayState.OPTIONAL -> R.string.day_not_due
}

/** A day as a small square: filled when done, outlined when due, faint when not. */
@Composable
fun DayCell(state: DayState, color: Color, size: Dp = 14.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size / 4)
    val faint = MaterialTheme.colorScheme.surfaceVariant
    val base = modifier.size(size)
    val label = stringResource(dayStateLabelRes(state))
    val cell = when (state) {
        DayState.DONE, DayState.CLEAN -> base.background(color, shape)
        DayState.PARTIAL -> base.background(color.copy(alpha = 0.45f), shape)
        DayState.SKIPPED, DayState.PAUSED -> base.background(faint, shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)
        DayState.SLIP, DayState.MISSED -> base.background(MaterialTheme.colorScheme.errorContainer, shape)
        DayState.PENDING, DayState.FUTURE -> base.border(1.5.dp, color.copy(alpha = 0.7f), shape)
        DayState.NOT_DUE, DayState.OPTIONAL -> base.background(faint.copy(alpha = 0.5f), shape)
    }
    Box(modifier = cell.semantics { contentDescription = label })
}

/** The habit's check button: a tick for yes/no and avoid habits, +1 with a progress ring for
 * measurable ones. */
@Composable
fun HabitCheckButton(habit: Habit, history: HabitHistory?, date: LocalDate, onTap: () -> Unit) {
    val state = history?.dayState(date, date) ?: DayState.PENDING
    val done = state == DayState.DONE || state == DayState.CLEAN && history?.entries?.get(date) != null
    val color = Color(habit.color)
    val description = stringResource(R.string.cd_check_in, habit.name)
    if (habit.type == HabitType.MEASURABLE) {
        val progress = ((history?.value(date) ?: 0.0) / habit.target.coerceAtLeast(0.0001)).toFloat().coerceIn(0f, 1f)
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { progress }, color = color, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
            OutlinedIconButton(onClick = onTap, modifier = Modifier.semantics { contentDescription = description }) {
                Icon(if (progress >= 1f) Icons.Rounded.Check else Icons.Rounded.Add, contentDescription = null)
            }
        }
    } else if (done || state == DayState.SKIPPED) {
        FilledIconButton(
            onClick = onTap,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White),
            modifier = Modifier.semantics { contentDescription = description },
        ) { Icon(if (state == DayState.SKIPPED) Icons.Rounded.Pause else Icons.Rounded.Check, contentDescription = null) }
    } else {
        OutlinedIconButton(onClick = onTap, modifier = Modifier.semantics { contentDescription = description }) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = color)
        }
    }
}

/** A habit on the Habits tab: name, how it's going, the last seven days, and its check button. */
@Composable
fun HabitRow(
    habit: Habit,
    history: HabitHistory?,
    today: LocalDate,
    weekStart: DayOfWeek,
    onTap: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** Tapping the card logs today (a second tap clears it); the chevron or a long press opens
     * the habit. Off for archived habits, which only open. */
    tapToLog: Boolean = true,
    /** The last few months as a tile grid under the name, instead of the last seven days. */
    grid: Boolean = false,
) {
    val context = LocalContext.current
    val color = Color(habit.color)
    val canLog = tapToLog && today >= habit.startDate
    // The celebration host gives the haptic, with the burst.
    val log = onTap
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClickLabel = stringResource(if (canLog) R.string.cd_check_in else R.string.action_open_habit, habit.name),
                onClick = if (canLog) log else onOpen,
                onLongClickLabel = stringResource(R.string.action_open_habit, habit.name),
                onLongClick = onOpen,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (habit.emoji.isBlank()) ListDot(color) else Text(habit.emoji, style = MaterialTheme.typography.titleMedium)
                    Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (history != null) {
                    Text(
                        listOfNotNull(
                            habit.reminderMinutes.takeIf { it.isNotEmpty() }?.joinToString { formatMinute(context, it) },
                            habitProgressText(context, habit, history, today),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!grid) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                        (6 downTo 0).map { today.minusDays(it.toLong()) }.forEach { day ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, currentLocale()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                DayCell(history.dayState(day, today), color)
                            }
                        }
                    }
                }
            }
            // Nothing to check in before it starts.
            if (today >= habit.startDate) HabitCheckButton(habit, history, today, if (tapToLog) log else onTap)
            if (tapToLog) {
                IconButton(onClick = onOpen) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.action_open_habit, habit.name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (grid && history != null) {
            HabitGrid(history, today, weekStart, color, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
        }
    }
}

/**
 * The habit's last few months as tiles, one column a week with this week on the right, filled
 * in its color on the days it was done. A missed day is just an empty tile. Sized to the width,
 * worked out only when the data changes, and drawn in one pass.
 */
@Composable
fun HabitGrid(history: HabitHistory, today: LocalDate, weekStart: DayOfWeek, color: Color, modifier: Modifier = Modifier) {
    val cell = 12.dp
    val gap = 3.dp
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val slip = MaterialTheme.colorScheme.error
    val label = stringResource(R.string.cd_habit_grid, history.habit.name)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().semantics { contentDescription = label }) {
        val weeks = ((maxWidth + gap) / (cell + gap)).toInt().coerceIn(4, 53)
        val first = remember(today, weeks, weekStart) { today.with(TemporalAdjusters.previousOrSame(weekStart)).minusWeeks(weeks - 1L) }
        val states = remember(history, today, first, weeks) {
            Array(weeks * 7) { i ->
                val day = first.plusDays(i.toLong())
                if (day > today) null else history.dayState(day, today)
            }
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(cell * 7 + gap * 6)) {
            val step = (cell + gap).toPx()
            val side = cell.toPx()
            val radius = CornerRadius(side / 4, side / 4)
            // Right-aligned, so this week sits at the edge whatever the leftover width.
            val left = size.width - (weeks * step - gap.toPx())
            states.forEachIndexed { i, state ->
                if (state == null) return@forEachIndexed
                val tile = when (state) {
                    DayState.DONE, DayState.CLEAN -> color
                    DayState.PARTIAL -> color.copy(alpha = 0.45f)
                    DayState.SLIP -> slip.copy(alpha = 0.55f)
                    DayState.PENDING -> color.copy(alpha = 0.18f)
                    DayState.NOT_DUE -> empty.copy(alpha = 0.4f)
                    else -> empty
                }
                drawRoundRect(tile, topLeft = Offset(left + (i / 7) * step, (i % 7) * step), size = Size(side, side), cornerRadius = radius)
            }
        }
    }
}

/** Today's habits as a strip of chips: tap one to check in. */
@Composable
fun HabitStrip(
    habits: List<Habit>,
    histories: Map<Long, HabitHistory>,
    date: LocalDate,
    onTap: (Habit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        habits.forEach { habit ->
            val history = histories[habit.id]
            val state = history?.dayState(date, LocalDate.now())
            val done = state == DayState.DONE || state == DayState.SKIPPED
            val label = if (habit.type == HabitType.MEASURABLE && history != null) {
                "${habit.label} ${formatAmount(history.value(date))}/${formatAmount(habit.target)}"
            } else {
                habit.label
            }
            FilterChip(
                selected = done,
                onClick = { onTap(habit) },
                leadingIcon = {
                    if (done) Icon(Icons.Rounded.Check, contentDescription = null) else ListDot(Color(habit.color))
                },
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

/**
 * The calendar heatmap: one column per week, [weeks] weeks back to [today]. Tapping a day
 * opens it, to fill it in or correct it.
 */
@Composable
fun HabitHeatmap(
    history: HabitHistory,
    today: LocalDate,
    weekStart: DayOfWeek,
    color: Color,
    onDayClick: (LocalDate) -> Unit,
    weeks: Int = 18,
    modifier: Modifier = Modifier,
) {
    val firstColumn = today.with(TemporalAdjusters.previousOrSame(weekStart)).minusWeeks((weeks - 1).toLong())
    Row(modifier = modifier.horizontalScroll(rememberScrollState(Int.MAX_VALUE)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            (0 until 7).forEach { i ->
                val day = weekStart.plus(i.toLong())
                Box(modifier = Modifier.size(width = 14.dp, height = 16.dp), contentAlignment = Alignment.Center) {
                    if (i % 2 == 0) {
                        Text(day.getDisplayName(TextStyle.NARROW, currentLocale()), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.width(2.dp))
        (0 until weeks).forEach { w ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                (0 until 7).forEach { d ->
                    val date = firstColumn.plusWeeks(w.toLong()).plusDays(d.toLong())
                    if (date > today) {
                        Spacer(Modifier.size(16.dp))
                    } else {
                        DayCell(
                            history.dayState(date, today),
                            color,
                            size = 16.dp,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { onDayClick(date) },
                        )
                    }
                }
            }
        }
    }
}

/** A dot with a ring, for the habit color pickers. */
@Composable
fun ColorSwatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .clickable(onClick = onClick),
    )
}
