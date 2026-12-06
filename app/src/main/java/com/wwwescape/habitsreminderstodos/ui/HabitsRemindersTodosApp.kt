package com.wwwescape.habitsreminderstodos.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wwwescape.habitsreminderstodos.data.db.label
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.ui.components.CelebrationHost
import com.wwwescape.habitsreminderstodos.ui.components.CenteredCollapsingTopBar
import com.wwwescape.habitsreminderstodos.ui.navigation.Destination
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_DUE
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_HABIT_ID
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_KIND
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_LIST_ID
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_OCCURRENCE
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_TASK_ID
import com.wwwescape.habitsreminderstodos.ui.navigation.ARG_TEXT
import com.wwwescape.habitsreminderstodos.ui.screens.habits.HabitDetailScreen
import com.wwwescape.habitsreminderstodos.ui.screens.habits.HabitEditorScreen
import com.wwwescape.habitsreminderstodos.ui.screens.habits.HabitsScreen
import com.wwwescape.habitsreminderstodos.ui.screens.insights.HistoryScreen
import com.wwwescape.habitsreminderstodos.ui.screens.insights.StatsScreen
import com.wwwescape.habitsreminderstodos.ui.screens.places.PlacesScreen
import com.wwwescape.habitsreminderstodos.ui.screens.routine.RoutineScreen
import com.wwwescape.habitsreminderstodos.ui.screens.lists.ListDetailScreen
import com.wwwescape.habitsreminderstodos.ui.screens.lists.ListsScreen
import com.wwwescape.habitsreminderstodos.ui.screens.task.TaskEditorScreen
import com.wwwescape.habitsreminderstodos.ui.screens.today.TodayScreen
import com.wwwescape.habitsreminderstodos.ui.screens.upcoming.UpcomingScreen
import com.wwwescape.habitsreminderstodos.ui.screens.settings.LicensesScreen
import com.wwwescape.habitsreminderstodos.ui.screens.settings.SettingsScreen

private val TopLevel = listOf(
    Triple(Destination.Today, Icons.Rounded.Today, R.string.title_today),
    Triple(Destination.Habits, Icons.Rounded.Repeat, R.string.title_habits),
    Triple(Destination.Lists, Icons.Rounded.Checklist, R.string.title_lists),
    Triple(Destination.Upcoming, Icons.Rounded.CalendarMonth, R.string.title_upcoming),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsRemindersTodosApp(
    pendingRoute: String? = null,
    onRouteHandled: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
    tasksViewModel: TasksViewModel = viewModel(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val lists by tasksViewModel.lists.collectAsStateWithLifecycle()
    val habits by tasksViewModel.habits.collectAsStateWithLifecycle()
    val currentRoute = backStackEntry?.destination?.route
    val currentDestination = Destination.fromRoute(currentRoute)
    val isTopLevel = currentRoute == null || TopLevel.any { it.first == currentDestination }
    val isSettingsFamily = currentDestination == Destination.Settings || currentDestination == Destination.Licenses

    val title = when (currentDestination) {
        Destination.ListDetail -> {
            val listId = backStackEntry?.arguments?.getLong(ARG_LIST_ID)
            lists?.find { it.id == listId }?.name ?: stringResource(R.string.title_lists)
        }
        Destination.TaskEditor -> stringResource(
            if (backStackEntry?.arguments?.getLong(ARG_TASK_ID) == 0L) R.string.title_new_task else R.string.title_edit_task,
        )
        Destination.HabitDetail -> {
            val habitId = backStackEntry?.arguments?.getLong(ARG_HABIT_ID)
            habits?.find { it.id == habitId }?.label ?: stringResource(R.string.title_habits)
        }
        Destination.HabitEditor -> stringResource(
            if (backStackEntry?.arguments?.getLong(ARG_HABIT_ID) == 0L) R.string.title_new_habit else R.string.title_edit_habit,
        )
        Destination.Routine -> stringResource(
            if (backStackEntry?.arguments?.getString(ARG_KIND) == Destination.KIND_REVIEW) R.string.review_title else R.string.plan_title,
        )
        else -> stringResource(currentDestination.titleRes)
    }
    val openTask: (Long) -> Unit = { navController.navigate(Destination.taskEditor(taskId = it)) }
    val newTaskToday = { navController.navigate(Destination.taskEditor(dueEpochDay = LocalDate.now().toEpochDay())) }
    val openPlaces = { navController.navigate(Destination.Places.route) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun navigateTopLevel(destination: Destination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // A screen asked for from outside (widget, shortcut, alarm, quick add's More).
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        val topLevel = TopLevel.map { it.first }.find { it.route == route }
        if (topLevel != null) navigateTopLevel(topLevel) else navController.navigate(route)
        onRouteHandled()
    }

    // Undo instead of "are you sure?": ticks, let-gos and habit check-ins can be taken back.
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(tasksViewModel) {
        tasksViewModel.undo.collectLatest { event ->
            val result = snackbar.showSnackbar(event.message, actionLabel = undoLabel, withDismissAction = false, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) event.undo()
        }
    }

    val appSettings by tasksViewModel.settings.collectAsStateWithLifecycle()
    CelebrationHost(events = tasksViewModel.celebrations, settings = appSettings.feel) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                CenteredCollapsingTopBar(
                    title = title,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        if (isTopLevel) {
                            Image(
                                painter = painterResource(R.drawable.ic_logo_mark),
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .size(32.dp),
                            )
                        } else {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                )
                            }
                        }
                    },
                    actions = {
                        if (!isSettingsFamily) {
                            IconButton(onClick = { navController.navigate(Destination.Settings.route) }) {
                                Icon(imageVector = Icons.Rounded.Settings, contentDescription = stringResource(R.string.title_settings))
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (isTopLevel) {
                    NavigationBar {
                        TopLevel.forEach { (destination, icon, label) ->
                            NavigationBarItem(
                                selected = currentDestination == destination,
                                onClick = { navigateTopLevel(destination) },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Destination.Today.route,
                modifier = Modifier.padding(innerPadding),
                enterTransition = { slideInHorizontally(tween(320)) { it / 6 } + fadeIn(tween(320)) },
                exitTransition = { fadeOut(tween(200)) },
                popEnterTransition = { fadeIn(tween(320)) },
                popExitTransition = { slideOutHorizontally(tween(260)) { it / 6 } + fadeOut(tween(260)) },
            ) {
                composable(Destination.Today.route) {
                    TodayScreen(
                        viewModel = tasksViewModel,
                        onOpenTask = openTask,
                        onNewTask = { date -> navController.navigate(Destination.taskEditor(dueEpochDay = date.toEpochDay())) },
                        onOpenRoutine = { plan, occurrence -> navController.navigate(Destination.routine(plan, occurrence)) },
                    )
                }
                composable(Destination.Habits.route) {
                    HabitsScreen(
                        viewModel = tasksViewModel,
                        onOpenHabit = { navController.navigate(Destination.habitDetail(it)) },
                        onNewHabit = { navController.navigate(Destination.habitEditor()) },
                    )
                }
                composable(Destination.Lists.route) {
                    ListsScreen(viewModel = tasksViewModel, onOpenList = { navController.navigate(Destination.listDetail(it)) })
                }
                composable(Destination.Upcoming.route) {
                    UpcomingScreen(viewModel = tasksViewModel, onOpenTask = openTask, onNewTask = newTaskToday)
                }
                composable(
                    Destination.ListDetail.route,
                    arguments = listOf(navArgument(ARG_LIST_ID) { type = NavType.LongType }),
                ) { entry ->
                    val listId = entry.arguments?.getLong(ARG_LIST_ID) ?: 0L
                    ListDetailScreen(
                        listId = listId,
                        viewModel = tasksViewModel,
                        onOpenTask = openTask,
                        onNewTask = { navController.navigate(Destination.taskEditor(listId = listId)) },
                        onDeleted = { navController.popBackStack() },
                    )
                }
                composable(
                    Destination.TaskEditor.route,
                    arguments = listOf(
                        navArgument(ARG_TASK_ID) { type = NavType.LongType },
                        navArgument(ARG_LIST_ID) { type = NavType.LongType; defaultValue = 0L },
                        navArgument(ARG_DUE) { type = NavType.LongType; defaultValue = -1L },
                        navArgument(ARG_TEXT) { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val args = entry.arguments
                    TaskEditorScreen(
                        taskId = args?.getLong(ARG_TASK_ID) ?: 0L,
                        listId = args?.getLong(ARG_LIST_ID) ?: 0L,
                        dueEpochDay = args?.getLong(ARG_DUE) ?: -1L,
                        text = args?.getString(ARG_TEXT).orEmpty(),
                        tasksViewModel = tasksViewModel,
                        onDone = { navController.popBackStack() },
                        onManagePlaces = openPlaces,
                    )
                }
                composable(
                    Destination.HabitDetail.route,
                    arguments = listOf(navArgument(ARG_HABIT_ID) { type = NavType.LongType }),
                ) { entry ->
                    val habitId = entry.arguments?.getLong(ARG_HABIT_ID) ?: 0L
                    HabitDetailScreen(
                        habitId = habitId,
                        viewModel = tasksViewModel,
                        onEdit = { navController.navigate(Destination.habitEditor(habitId)) },
                    )
                }
                composable(
                    Destination.HabitEditor.route,
                    arguments = listOf(navArgument(ARG_HABIT_ID) { type = NavType.LongType }),
                ) { entry ->
                    val habitId = entry.arguments?.getLong(ARG_HABIT_ID) ?: 0L
                    HabitEditorScreen(
                        habitId = habitId,
                        tasksViewModel = tasksViewModel,
                        onDone = { navController.popBackStack() },
                        // A deleted habit has no detail screen to go back to.
                        onDeleted = {
                            if (!navController.popBackStack(Destination.Habits.route, inclusive = false)) navController.popBackStack()
                        },
                        onManagePlaces = openPlaces,
                    )
                }
                composable(
                    Destination.Routine.route,
                    arguments = listOf(
                        navArgument(ARG_KIND) { type = NavType.StringType },
                        navArgument(ARG_OCCURRENCE) { type = NavType.LongType },
                    ),
                ) { entry ->
                    RoutineScreen(
                        plan = entry.arguments?.getString(ARG_KIND) != Destination.KIND_REVIEW,
                        occurrenceId = entry.arguments?.getLong(ARG_OCCURRENCE) ?: 0L,
                        viewModel = tasksViewModel,
                        onOpenTask = openTask,
                        onFinished = { navController.popBackStack() },
                    )
                }
                composable(Destination.History.route) { HistoryScreen(viewModel = tasksViewModel) }
                composable(Destination.Stats.route) { StatsScreen(viewModel = tasksViewModel) }
                composable(Destination.Places.route) { PlacesScreen() }
                composable(Destination.Settings.route) {
                    SettingsScreen(
                        onNavigateToLicenses = { navController.navigate(Destination.Licenses.route) },
                        onNavigate = { navController.navigate(it) },
                    )
                }
                composable(Destination.Licenses.route) { LicensesScreen() }
            }
        }
    }
}
