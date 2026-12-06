package com.wwwescape.habitsreminderstodos.ui.screens.settings

import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.res.pluralStringResource
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.ui.navigation.Destination
import com.wwwescape.habitsreminderstodos.util.challengeLabelRes
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.settings.DailyRoutine
import com.wwwescape.habitsreminderstodos.data.db.NagLevel
import com.wwwescape.habitsreminderstodos.data.reminders.ReminderChannel
import com.wwwescape.habitsreminderstodos.data.settings.FollowUp
import com.wwwescape.habitsreminderstodos.data.settings.ReminderSettings
import com.wwwescape.habitsreminderstodos.data.settings.SnoozeLength
import com.wwwescape.habitsreminderstodos.data.settings.ThemeContrast
import com.wwwescape.habitsreminderstodos.data.settings.ThemeMode
import com.wwwescape.habitsreminderstodos.data.settings.WeekStart
import com.wwwescape.habitsreminderstodos.ui.components.NavigationRow
import com.wwwescape.habitsreminderstodos.ui.components.ReadableWidth
import com.wwwescape.habitsreminderstodos.ui.components.RowDivider
import com.wwwescape.habitsreminderstodos.ui.components.SectionLabel
import com.wwwescape.habitsreminderstodos.ui.components.SettingsGroupCard
import com.wwwescape.habitsreminderstodos.ui.components.TimeDialog
import com.wwwescape.habitsreminderstodos.ui.components.ToggleRow
import com.wwwescape.habitsreminderstodos.ui.components.exactAlarmSettingsIntent
import com.wwwescape.habitsreminderstodos.ui.components.fullScreenSettingsIntent
import com.wwwescape.habitsreminderstodos.ui.components.notificationSettingsIntent
import com.wwwescape.habitsreminderstodos.ui.components.rememberReminderAccess
import com.wwwescape.habitsreminderstodos.util.formatMinute
import com.wwwescape.habitsreminderstodos.util.nagDescriptionRes
import com.wwwescape.habitsreminderstodos.util.nagLabelRes
import com.wwwescape.habitsreminderstodos.util.openUrl

private const val PRIVACY_POLICY_URL = "https://www.ericppereira.co.in/apps/habits-reminders-todos/privacy-policy.html"

private enum class SettingsDialog { THEME, COLOR_THEME, CONTRAST, SNOOZE, FOLLOW_UP, WEEK_START, DEFAULT_NAG, DEFAULT_TIME, QUIET_START, QUIET_END, HABIT_NAG, SNOOZE_BUDGET, MAX_RINGS, CHALLENGE, FOCUS, PLAN_TIME, REVIEW_TIME, UNCOMMITTED_NAG, START, COMMITMENTS }

@Composable
fun SettingsScreen(
    onNavigateToLicenses: () -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "—"
    }
    val isDarkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val access = rememberReminderAccess()
    val reminders = settings.reminders

    ReadableWidth(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionLabel(stringResource(R.string.section_reminders))
            SettingsGroupCard {
                NavigationRow(
                    icon = Icons.Rounded.Campaign,
                    title = stringResource(R.string.setting_default_nag),
                    subtitle = stringResource(nagLabelRes(reminders.defaultNag)) + " · " + stringResource(nagDescriptionRes(reminders.defaultNag)),
                    onClick = { dialog = SettingsDialog.DEFAULT_NAG },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Notifications,
                    title = stringResource(R.string.setting_uncommitted_nag),
                    subtitle = stringResource(nagLabelRes(reminders.uncommittedNag)) + " · " + stringResource(nagDescriptionRes(reminders.uncommittedNag)),
                    onClick = { dialog = SettingsDialog.UNCOMMITTED_NAG },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.setting_default_time),
                    subtitle = stringResource(R.string.setting_default_time_subtitle, formatMinute(context, reminders.defaultReminderMinute)),
                    onClick = { dialog = SettingsDialog.DEFAULT_TIME },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Snooze,
                    title = stringResource(R.string.setting_snooze),
                    subtitle = reminders.snooze.label(),
                    onClick = { dialog = SettingsDialog.SNOOZE },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Replay,
                    title = stringResource(R.string.setting_follow_up),
                    subtitle = reminders.followUp.label(),
                    onClick = { dialog = SettingsDialog.FOLLOW_UP },
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Rounded.Fullscreen,
                    title = stringResource(R.string.setting_full_screen),
                    subtitle = stringResource(R.string.setting_full_screen_subtitle),
                    checked = reminders.fullScreen,
                    onCheckedChange = viewModel::setFullScreen,
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.setting_sound),
                    subtitle = stringResource(R.string.setting_sound_subtitle),
                    trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = {
                        ReminderChannel.ensureChannel(context)
                        context.startActivity(notificationSettingsIntent(context))
                    },
                )
                RowDivider()
                SoundCredit()
            }

            SectionLabel(stringResource(R.string.section_make_you_do_it))
            SettingsGroupCard {
                NavigationRow(
                    icon = Icons.Rounded.Repeat,
                    title = stringResource(R.string.setting_habit_nag),
                    subtitle = stringResource(nagLabelRes(reminders.habitNag)) + " · " + stringResource(nagDescriptionRes(reminders.habitNag)),
                    onClick = { dialog = SettingsDialog.HABIT_NAG },
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    title = stringResource(R.string.setting_escalate),
                    subtitle = stringResource(R.string.setting_escalate_subtitle),
                    checked = reminders.escalate,
                    onCheckedChange = viewModel::setEscalate,
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.NotificationsPaused,
                    title = stringResource(R.string.setting_max_rings),
                    subtitle = maxRingsLabel(reminders.maxRings),
                    onClick = { dialog = SettingsDialog.MAX_RINGS },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Snooze,
                    title = stringResource(R.string.setting_snooze_budget),
                    subtitle = pluralStringResource(R.plurals.setting_snooze_budget_subtitle, reminders.snoozeBudget, reminders.snoozeBudget),
                    onClick = { dialog = SettingsDialog.SNOOZE_BUDGET },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.setting_default_challenge),
                    subtitle = stringResource(challengeLabelRes(reminders.defaultChallenge)),
                    onClick = { dialog = SettingsDialog.CHALLENGE },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.setting_start_minutes),
                    subtitle = pluralStringResource(R.plurals.minutes, reminders.startMinutes, reminders.startMinutes),
                    onClick = { dialog = SettingsDialog.START },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.setting_focus),
                    subtitle = pluralStringResource(R.plurals.minutes, reminders.focusMinutes, reminders.focusMinutes),
                    onClick = { dialog = SettingsDialog.FOCUS },
                )
            }

            SectionLabel(stringResource(R.string.section_daily_routine))
            SettingsGroupCard {
                val routine = settings.routine
                ToggleRow(
                    icon = Icons.Rounded.WbSunny,
                    title = stringResource(R.string.setting_plan),
                    subtitle = stringResource(R.string.setting_plan_subtitle),
                    checked = routine.planEnabled,
                    onCheckedChange = { viewModel.setRoutine(routine.copy(planEnabled = it)) },
                )
                if (routine.planEnabled) {
                    NavigationRow(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(R.string.setting_plan_time),
                        subtitle = formatMinute(context, routine.planMinute),
                        onClick = { dialog = SettingsDialog.PLAN_TIME },
                    )
                }
                NavigationRow(
                    icon = Icons.Rounded.AlarmOn,
                    title = stringResource(R.string.setting_commitments),
                    subtitle = stringResource(R.string.setting_commitments_subtitle) + " · " + routine.dailyCommitments,
                    onClick = { dialog = SettingsDialog.COMMITMENTS },
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Rounded.NightsStay,
                    title = stringResource(R.string.setting_review),
                    subtitle = stringResource(R.string.setting_review_subtitle),
                    checked = routine.reviewEnabled,
                    onCheckedChange = { viewModel.setRoutine(routine.copy(reviewEnabled = it)) },
                )
                if (routine.reviewEnabled) {
                    NavigationRow(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(R.string.setting_review_time),
                        subtitle = formatMinute(context, routine.reviewMinute),
                        onClick = { dialog = SettingsDialog.REVIEW_TIME },
                    )
                }
            }

            SectionLabel(stringResource(R.string.section_feel))
            SettingsGroupCard {
                val feel = settings.feel
                ToggleRow(
                    icon = Icons.Rounded.Celebration,
                    title = stringResource(R.string.setting_celebrations),
                    subtitle = stringResource(R.string.setting_celebrations_subtitle),
                    checked = feel.celebrations,
                    onCheckedChange = viewModel::setCelebrations,
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.setting_completion_sound),
                    subtitle = stringResource(R.string.setting_completion_sound_subtitle),
                    checked = feel.completionSound,
                    onCheckedChange = viewModel::setCompletionSound,
                )
            }

            SectionLabel(stringResource(R.string.section_more))
            SettingsGroupCard {
                NavigationRow(
                    icon = Icons.Rounded.Place,
                    title = stringResource(R.string.title_places),
                    subtitle = stringResource(R.string.setting_places_subtitle),
                    onClick = { onNavigate(Destination.Places.route) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.title_history),
                    subtitle = stringResource(R.string.setting_history_subtitle),
                    onClick = { onNavigate(Destination.History.route) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.BarChart,
                    title = stringResource(R.string.title_stats),
                    subtitle = stringResource(R.string.setting_stats_subtitle),
                    onClick = { onNavigate(Destination.Stats.route) },
                )
            }

            SectionLabel(stringResource(R.string.section_quiet_hours))
            SettingsGroupCard {
                val quiet = reminders.quietHours
                ToggleRow(
                    icon = Icons.Rounded.Bedtime,
                    title = stringResource(R.string.setting_quiet_hours),
                    subtitle = stringResource(R.string.setting_quiet_hours_subtitle),
                    checked = quiet.enabled,
                    onCheckedChange = { viewModel.setQuietHours(quiet.copy(enabled = it)) },
                )
                if (quiet.enabled) {
                    RowDivider()
                    NavigationRow(
                        icon = Icons.Rounded.Bedtime,
                        title = stringResource(R.string.setting_quiet_start),
                        subtitle = formatMinute(context, quiet.start),
                        onClick = { dialog = SettingsDialog.QUIET_START },
                    )
                    RowDivider()
                    NavigationRow(
                        icon = Icons.Rounded.WbSunny,
                        title = stringResource(R.string.setting_quiet_end),
                        subtitle = formatMinute(context, quiet.end),
                        onClick = { dialog = SettingsDialog.QUIET_END },
                    )
                    RowDivider()
                    ToggleRow(
                        icon = Icons.Rounded.AlarmOn,
                        title = stringResource(R.string.setting_quiet_alarms),
                        subtitle = stringResource(R.string.setting_quiet_alarms_subtitle),
                        checked = quiet.alarmsBreakThrough,
                        onCheckedChange = { viewModel.setQuietHours(quiet.copy(alarmsBreakThrough = it)) },
                    )
                }
            }

            SectionLabel(stringResource(R.string.section_test))
            SettingsGroupCard {
                NavigationRow(
                    icon = Icons.Rounded.Notifications,
                    title = stringResource(R.string.setting_test_now),
                    subtitle = stringResource(R.string.setting_test_now_subtitle),
                    onClick = { viewModel.testReminder(0) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.setting_test_later),
                    subtitle = stringResource(R.string.setting_test_later_subtitle),
                    onClick = { viewModel.testReminder(10) },
                )
            }

            SectionLabel(stringResource(R.string.section_access))
            SettingsGroupCard {
                NavigationRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.setting_access_notifications),
                    subtitle = stringResource(if (access.notifications) R.string.access_granted else R.string.access_required),
                    trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = { context.startActivity(notificationSettingsIntent(context)) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Alarm,
                    title = stringResource(R.string.setting_access_exact),
                    subtitle = stringResource(if (access.exactAlarms) R.string.access_granted else R.string.access_required),
                    trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = { context.startActivity(exactAlarmSettingsIntent(context)) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Fullscreen,
                    title = stringResource(R.string.setting_access_full_screen),
                    subtitle = stringResource(if (access.fullScreen) R.string.access_granted else R.string.access_required),
                    trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = { context.startActivity(fullScreenSettingsIntent(context)) },
                )
            }

            SectionLabel(stringResource(R.string.section_backup))
            SettingsGroupCard { BackupSection(viewModel) }

            SectionLabel(stringResource(R.string.section_appearance))
            SettingsGroupCard {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.setting_dynamic_color),
                        subtitle = stringResource(R.string.setting_dynamic_color_subtitle),
                        checked = settings.useDynamicColor,
                        onCheckedChange = viewModel::setDynamicColor,
                    )
                    RowDivider()
                }
                NavigationRow(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.setting_color_theme),
                    subtitle = settings.colorTheme.label(),
                    onClick = { dialog = SettingsDialog.COLOR_THEME },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.DarkMode,
                    title = stringResource(R.string.setting_theme),
                    subtitle = settings.themeMode.label(),
                    onClick = { dialog = SettingsDialog.THEME },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = stringResource(R.string.setting_week_start),
                    subtitle = settings.weekStart.label(),
                    onClick = { dialog = SettingsDialog.WEEK_START },
                )
                // Contrast/pure dark/absolute dark only affect dark theme — hidden entirely when the
                // effective theme (accounting for "System default" resolving to light) is light.
                if (isDarkTheme) {
                    RowDivider()
                    NavigationRow(
                        icon = Icons.Rounded.Contrast,
                        title = stringResource(R.string.setting_theme_contrast),
                        subtitle = settings.themeContrast.label(),
                        onClick = { dialog = SettingsDialog.CONTRAST },
                    )
                    RowDivider()
                    ToggleRow(
                        icon = Icons.Rounded.Brightness6,
                        title = stringResource(R.string.setting_pure_dark),
                        subtitle = stringResource(R.string.setting_pure_dark_subtitle),
                        checked = settings.pureDark,
                        onCheckedChange = viewModel::setPureDark,
                    )
                    RowDivider()
                    ToggleRow(
                        icon = Icons.Rounded.NightsStay,
                        title = stringResource(R.string.setting_absolute_dark),
                        subtitle = stringResource(R.string.setting_absolute_dark_subtitle),
                        checked = settings.absoluteDark,
                        onCheckedChange = viewModel::setAbsoluteDark,
                    )
                }
            }

            SectionLabel(stringResource(R.string.section_about))
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_app_icon),
                        contentDescription = null,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = stringResource(R.string.about_version, versionName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RowDivider()
                Text(
                    text = stringResource(R.string.privacy_statement_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.section_privacy_policy),
                    subtitle = null,
                    trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = { openUrl(context, PRIVACY_POLICY_URL) },
                )
                RowDivider()
                NavigationRow(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.section_open_source_licenses),
                    subtitle = stringResource(R.string.settings_row_licenses_subtitle),
                    onClick = onNavigateToLicenses,
                )
            }
        }
    }

    val dismiss = { dialog = null }
    when (dialog) {
        SettingsDialog.THEME -> SettingsPickerDialog(
            title = stringResource(R.string.setting_theme),
            options = ThemeMode.entries,
            selected = settings.themeMode,
            label = { it.label() },
            onSelect = viewModel::setThemeMode,
            onDismiss = dismiss,
        )
        SettingsDialog.COLOR_THEME -> ThemePickerDialog(
            selected = settings.colorTheme,
            onSelect = viewModel::setColorTheme,
            onDismiss = dismiss,
        )
        SettingsDialog.CONTRAST -> SettingsPickerDialog(
            title = stringResource(R.string.setting_theme_contrast),
            options = ThemeContrast.entries,
            selected = settings.themeContrast,
            label = { it.label() },
            onSelect = viewModel::setThemeContrast,
            onDismiss = dismiss,
        )
        SettingsDialog.SNOOZE -> SettingsPickerDialog(
            title = stringResource(R.string.setting_snooze),
            options = SnoozeLength.entries,
            selected = reminders.snooze,
            label = { it.label() },
            onSelect = viewModel::setSnooze,
            onDismiss = dismiss,
        )
        SettingsDialog.WEEK_START -> SettingsPickerDialog(
            title = stringResource(R.string.setting_week_start),
            options = WeekStart.entries,
            selected = settings.weekStart,
            label = { it.label() },
            onSelect = viewModel::setWeekStart,
            onDismiss = dismiss,
        )
        SettingsDialog.FOLLOW_UP -> SettingsPickerDialog(
            title = stringResource(R.string.setting_follow_up),
            options = FollowUp.entries,
            selected = reminders.followUp,
            label = { it.label() },
            onSelect = viewModel::setFollowUp,
            onDismiss = dismiss,
        )
        SettingsDialog.DEFAULT_NAG -> SettingsPickerDialog(
            title = stringResource(R.string.setting_default_nag),
            options = NagLevel.entries,
            selected = reminders.defaultNag,
            label = { stringResource(nagLabelRes(it)) },
            onSelect = viewModel::setDefaultNag,
            onDismiss = dismiss,
        )
        SettingsDialog.DEFAULT_TIME -> TimeDialog(
            initialMinute = reminders.defaultReminderMinute,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setDefaultReminderMinute(it)
            },
        )
        SettingsDialog.QUIET_START -> TimeDialog(
            initialMinute = reminders.quietHours.start,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setQuietHours(reminders.quietHours.copy(start = it))
            },
        )
        SettingsDialog.QUIET_END -> TimeDialog(
            initialMinute = reminders.quietHours.end,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setQuietHours(reminders.quietHours.copy(end = it))
            },
        )
        SettingsDialog.HABIT_NAG -> SettingsPickerDialog(
            title = stringResource(R.string.setting_habit_nag),
            options = NagLevel.entries,
            selected = reminders.habitNag,
            label = { stringResource(nagLabelRes(it)) },
            onSelect = viewModel::setHabitNag,
            onDismiss = dismiss,
        )
        SettingsDialog.SNOOZE_BUDGET -> SettingsPickerDialog(
            title = stringResource(R.string.setting_snooze_budget),
            options = listOf(1, 2, 3, 5),
            selected = reminders.snoozeBudget,
            label = { pluralStringResource(R.plurals.setting_snooze_budget_subtitle, it, it) },
            onSelect = viewModel::setSnoozeBudget,
            onDismiss = dismiss,
        )
        SettingsDialog.MAX_RINGS -> SettingsPickerDialog(
            title = stringResource(R.string.setting_max_rings),
            options = ReminderSettings.MAX_RINGS_CHOICES,
            selected = reminders.maxRings,
            label = { maxRingsLabel(it) },
            onSelect = viewModel::setMaxRings,
            onDismiss = dismiss,
        )
        SettingsDialog.CHALLENGE -> SettingsPickerDialog(
            title = stringResource(R.string.setting_default_challenge),
            options = listOf(Challenge.NONE, Challenge.HOLD, Challenge.TYPE, Challenge.MATH, Challenge.PHOTO),
            selected = reminders.defaultChallenge,
            label = { stringResource(challengeLabelRes(it)) },
            onSelect = viewModel::setDefaultChallenge,
            onDismiss = dismiss,
        )
        SettingsDialog.UNCOMMITTED_NAG -> SettingsPickerDialog(
            title = stringResource(R.string.setting_uncommitted_nag),
            options = NagLevel.entries,
            selected = reminders.uncommittedNag,
            label = { stringResource(nagLabelRes(it)) },
            onSelect = viewModel::setUncommittedNag,
            onDismiss = dismiss,
        )
        SettingsDialog.START -> SettingsPickerDialog(
            title = stringResource(R.string.setting_start_minutes),
            options = listOf(1, 2, 5, 10),
            selected = reminders.startMinutes,
            label = { pluralStringResource(R.plurals.minutes, it, it) },
            onSelect = viewModel::setStartMinutes,
            onDismiss = dismiss,
        )
        SettingsDialog.COMMITMENTS -> SettingsPickerDialog(
            title = stringResource(R.string.setting_commitments),
            options = DailyRoutine.COMMITMENT_CHOICES.toList(),
            selected = settings.routine.dailyCommitments,
            label = { it.toString() },
            onSelect = { viewModel.setRoutine(settings.routine.copy(dailyCommitments = it)) },
            onDismiss = dismiss,
        )
        SettingsDialog.FOCUS -> SettingsPickerDialog(
            title = stringResource(R.string.setting_focus),
            options = listOf(5, 10, 15, 25, 45, 60),
            selected = reminders.focusMinutes,
            label = { pluralStringResource(R.plurals.minutes, it, it) },
            onSelect = viewModel::setFocusMinutes,
            onDismiss = dismiss,
        )
        SettingsDialog.PLAN_TIME -> TimeDialog(
            initialMinute = settings.routine.planMinute,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setRoutine(settings.routine.copy(planMinute = it))
            },
        )
        SettingsDialog.REVIEW_TIME -> TimeDialog(
            initialMinute = settings.routine.reviewMinute,
            onDismiss = dismiss,
            onConfirm = {
                dialog = null
                viewModel.setRoutine(settings.routine.copy(reviewMinute = it))
            },
        )
        null -> Unit
    }
}

/** Credit for the bundled reminder sound, with Mixkit as a link. Sits under the sound it
 * credits. */
@Composable
private fun SoundCredit() {
    val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val name = ReminderChannel.SOUND_CREDIT_SOURCE
    val sentence = stringResource(R.string.sound_credit, name)
    val text = buildAnnotatedString {
        append(sentence)
        val at = sentence.indexOf(name)
        if (at >= 0) addLink(LinkAnnotation.Url(ReminderChannel.SOUND_CREDIT_SOURCE_URL, linkStyle), at, at + name.length)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    )
}

/** "After 3 rings", or "Keep ringing" for no limit. */
@Composable
private fun maxRingsLabel(rings: Int): String =
    if (rings <= 0) stringResource(R.string.setting_max_rings_none) else pluralStringResource(R.plurals.setting_max_rings_subtitle, rings, rings)
