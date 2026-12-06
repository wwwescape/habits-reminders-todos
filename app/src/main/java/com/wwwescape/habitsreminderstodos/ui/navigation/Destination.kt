package com.wwwescape.habitsreminderstodos.ui.navigation

import com.wwwescape.habitsreminderstodos.R

/** Every screen reachable from the app's own navigation. */
enum class Destination(val route: String, val titleRes: Int) {
    Today("today", R.string.app_name),
    Habits("habits", R.string.title_habits),
    Lists("lists", R.string.title_lists),
    Upcoming("upcoming", R.string.title_upcoming),
    ListDetail("list/{$ARG_LIST_ID}", R.string.title_lists),
    TaskEditor("task/{$ARG_TASK_ID}?$ARG_LIST_ID={$ARG_LIST_ID}&$ARG_DUE={$ARG_DUE}&$ARG_TEXT={$ARG_TEXT}", R.string.title_edit_task),
    HabitDetail("habit/{$ARG_HABIT_ID}", R.string.title_habits),
    HabitEditor("habit-edit/{$ARG_HABIT_ID}", R.string.title_edit_habit),
    Routine("routine/{$ARG_KIND}/{$ARG_OCCURRENCE}", R.string.plan_title),
    History("history", R.string.title_history),
    Stats("stats", R.string.title_stats),
    Places("places", R.string.title_places),
    Settings("settings", R.string.title_settings),
    Licenses("licenses", R.string.section_open_source_licenses);

    companion object {
        fun fromRoute(route: String?): Destination = entries.find { it.route == route } ?: Today

        fun listDetail(listId: Long) = "list/$listId"

        /** A task to edit, or a new one ([taskId] 0) in [listId], due on [dueEpochDay] (-1: no
         * date), with [text] to fill in from quick add or a share. */
        fun taskEditor(taskId: Long = 0, listId: Long = 0, dueEpochDay: Long = -1, text: String = "") =
            "task/$taskId?$ARG_LIST_ID=$listId&$ARG_DUE=$dueEpochDay&$ARG_TEXT=${android.net.Uri.encode(text)}"

        fun habitDetail(habitId: Long) = "habit/$habitId"

        /** A habit to edit, or a new one (0). */
        fun habitEditor(habitId: Long = 0) = "habit-edit/$habitId"

        /** The morning plan ([plan]) or evening review, answering ring [occurrenceId] (0: none). */
        fun routine(plan: Boolean, occurrenceId: Long = 0) = "routine/${if (plan) KIND_PLAN else KIND_REVIEW}/$occurrenceId"

        const val KIND_PLAN = "plan"
        const val KIND_REVIEW = "review"
    }
}

const val ARG_LIST_ID = "listId"
const val ARG_TASK_ID = "taskId"
const val ARG_DUE = "due"
const val ARG_TEXT = "text"
const val ARG_HABIT_ID = "habitId"
const val ARG_KIND = "kind"
const val ARG_OCCURRENCE = "occurrence"
