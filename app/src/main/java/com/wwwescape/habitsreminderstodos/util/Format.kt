package com.wwwescape.habitsreminderstodos.util

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The UI locale, read so composables recompose when the user changes language. */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** "1", "0.5", "1.5" — whole numbers without a trailing ".0". */
fun formatAmount(amount: Double): String =
    if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toBigDecimal().stripTrailingZeros().toPlainString()

/** A minute of the day (0–1439) as the phone shows times: "09:30" or "9:30 AM". */
fun formatMinute(context: Context, minute: Int): String {
    val time = LocalTime.of(minute / 60, minute % 60)
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** "6 Dec" this year, "6 Dec 2027" otherwise. */
fun formatShortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == LocalDate.now().year) "d MMM" else "d MMM yyyy"))
