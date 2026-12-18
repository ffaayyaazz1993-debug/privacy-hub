package com.privacyhub.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.pomodoro.FocusSessionManager
import com.privacyhub.app.service.FocusSessionService
import kotlinx.coroutines.launch
import com.privacyhub.app.ui.analytics.AnalyticsScreen
import com.privacyhub.app.ui.canvas.CanvasScreen
import com.privacyhub.app.ui.focus.FocusScreen
import com.privacyhub.app.ui.focus.FocusProfileScreen
import com.privacyhub.app.ui.focus.FocusSelectionMode
import com.privacyhub.app.ui.focus.FocusViewModel
import com.privacyhub.app.ui.picker.ProjectPickScreen
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.ui.home.HomeScreen
import com.privacyhub.app.ui.maps.MapsScreen
import com.privacyhub.app.ui.planner.PlannerScreen
import com.privacyhub.app.ui.search.SearchScreen
import com.privacyhub.app.ui.detox.DetoxProfileCreateScreen
import com.privacyhub.app.ui.detox.DetoxScreen
import com.privacyhub.app.ui.animation.IosScreenEnter
import com.privacyhub.app.ui.review.ReviewScreen
import com.privacyhub.app.ui.template.TemplateDashboardScreen
import com.privacyhub.app.ui.settings.SettingsScreen
import com.privacyhub.app.ui.timers.TimerSelectScreen
import com.privacyhub.app.ui.hasUsageAccess
import com.privacyhub.app.ui.UsageAccessOnboardingScreen
import com.privacyhub.app.ui.theme.FocusMapTheme
import com.privacyhub.app.detox.DetoxPollService

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun FocusMapApp() {
    val repo = repository()
    // Warm cache, not the cold Room flow: this collect sits at NavHost scope,
    // so a settings emission re-composed the whole nav tree through a fresh
    // SELECT. The process-level StateFlow replays the last row instantly.
    val settings by repo.observeSettingsWarm.collectAsStateWithLifecycle(initialValue = UserSettingsEntity())
    LaunchedEffect(Unit) { repo.ensureSettings(); repo.ensureSchedulerSettings() }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var onboardingDone by remember { mutableStateOf(false) }
    val nav = rememberNavController()
    var pickedNode by remember { mutableStateOf<NodeEntity?>(null) }
        var pickedProject by remember { mutableStateOf<ProjectEntity?>(null) }
        // Planner task-sheet profile picking: the picker navigates away from (and
        // disposes) the planner, so remember what the pick is for and re-open the
        // sheet on return.
        var taskSheetPick by remember { mutableStateOf(false) }
            var reopenTaskSheet by remember { mutableStateOf(false) }
            // Draft typed into the task sheet when its profile picker opened; the
            // sheet's own state dies with the navigation, so the pick returns it.
            var taskSheetDraftTitle by remember { mutableStateOf("") }
                var taskSheetDraftDetails by remember { mutableStateOf("") }
                // The project the task was being composed in; the planner's own state
                // dies with the navigation, so it rides with the draft.
                var taskSheetDraftProjectId by remember { mutableStateOf<Long?>(null) }
                // Focus-mode switch state rides with the draft the same way.
                var taskSheetDraftFocusMode by remember { mutableStateOf(false) }
    var pickReturnRoute by remember { mutableStateOf(Routes.FOCUS) }
    // Focus Profile "Select Task" journey: the Planner opens in task-pick mode
    // and returns the chosen task row to the profile screen.
    var pickingTaskForProfile by remember { mutableStateOf(false) }
    var pickedTaskForProfile by remember { mutableStateOf<com.privacyhub.app.data.db.TodoItemEntity?>(null) }
    val focusSelectionMode = when {
        // Inter wins when both are on: project selection + Detox is the richer mode.
        settings.focusInterEnabled -> FocusSelectionMode.PROJECT
        // Intra (Single or Multi) means self-contained: no node, no project,
        // no Detox — profiles carry their own typed names.
        settings.focusIntraEnabled -> FocusSelectionMode.NONE
        else -> FocusSelectionMode.NODE
    }
    LaunchedEffect(Unit) { if (repo.sessions.getActive() != null) FocusSessionService.start(context) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // "Start focus" never starts a timer directly: it opens the node-first picker.
    fun startFocus(node: NodeEntity) {
        nav.navigate(Routes.timerSelect(node.id))
    }

    // The detox guard is a foreground poller, no Accessibility service needed.
        // One "Usage access" grant (which survives reboots and reinstalls) is enough.
        // unsafeCheckOpNoThrow is a binder IPC to system_server, so it runs off the
        // main thread with the app's first composition.
        LaunchedEffect(Unit) {
            val granted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                hasUsageAccess(context)
            }
            onboardingDone = granted
            if (granted) DetoxPollService.start(context)
        }

        if (!onboardingDone) {
            UsageAccessOnboardingScreen(onGranted = {
                onboardingDone = true
                DetoxPollService.start(context)
            })
        } else {
            FocusMapTheme(themeMode = settings.theme) {
        val backStack by nav.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route
        // Fixed tab order: Menu, Planner, Mind Map, Focus, Detox. Settings is
                // no longer a bottom tab; the bar still shows on the Settings screen
                // so the user can navigate away from it (system back also works).
                val tabs = listOf(
                    Tab(Routes.HOME, "Menu", Icons.Rounded.Home),
                    Tab(Routes.PLANNER, "Planner", Icons.Rounded.DateRange),
                    Tab(Routes.MAPS, "Mind Map", Icons.Rounded.Hub),
                    Tab(Routes.FOCUS, "Focus", Icons.Rounded.Timer),
                    // Detox sits right after Focus: it is the focus-adjacent section
                    // (restrict apps while a Pomodoro runs).
                    Tab(Routes.DETOX, "Detox", Icons.Rounded.Block),
                )
        val showBar = tabs.any { it.route == currentRoute } ||
                    currentRoute == Routes.REVIEW || currentRoute == Routes.ANALYTICS ||
                    currentRoute == Routes.SETTINGS
        Scaffold(
            bottomBar = {
                if (showBar) NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = currentRoute == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(Routes.HOME)
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, maxLines = 1, fontSize = 8.sp, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(navController = nav, startDestination = Routes.HOME, modifier = Modifier.padding(padding).fillMaxSize()) {
                composable(Routes.HOME) { IosScreenEnter {
                    HomeScreen(
                                            onOpenProject = { nav.navigate(Routes.canvas(it)) },
                                            onGoMaps = { nav.navigate(Routes.MAPS) },
                                            onGoFocus = { nav.navigate(Routes.FOCUS) },
                                            onGoSearch = { nav.navigate(Routes.SEARCH) },
                                            onGoSettings = { nav.navigate(Routes.SETTINGS) },
                                        ) } }
                // Canvas screen excluded from enter animation: animating a fully rendered
                // map on this low-end device measurably increased janky frames.
                composable(Routes.MAPS) { MapsScreen(onOpenProject = { nav.navigate(Routes.canvas(it)) }) }
                composable(Routes.MAPS_PICK) { MapsScreen(onOpenProject = { nav.navigate(Routes.canvasPick(it)) }) }
                composable(Routes.MAPS_MOVE) { MapsScreen(onOpenProject = { nav.navigate(Routes.canvasPick(it)) }) }
                composable(Routes.FOCUS) { IosScreenEnter {
                    val focusVm: FocusViewModel = viewModel(factory = viewModelFactory { initializer { FocusViewModel(repo) } })
                    val direct = settings.focusSingleTimerEnabled && !settings.focusMultiTimerEnabled &&
                        (settings.focusIntraEnabled || settings.focusInterEnabled)
                    if (direct) {
                        // Single Timer + Intra/Inter: the dashboard is gone — the section
                        // opens straight into the profile (Dialer, Priority, Timer mode,
                        // Start). First real profile is reused; zero means a fresh one.
                        var firstId by remember { mutableStateOf<Long?>(null) }
                        LaunchedEffect(Unit) { firstId = focusVm.firstProfileId() }
                        val fid = firstId
                        if (fid != null) {
                            FocusProfileScreen(
                                initialProfileId = fid,
                                onBack = { nav.popBackStack() },
                                onStarted = { nav.popBackStack() },
                                onChooseNode = {},
                                pickedNode = null,
                                pickedProject = pickedProject,
                                                                onChooseProject = { pickedProject = null; nav.navigate(Routes.PROJECT_PICK) },
                                                                onChooseTask = {
                                                                    pickedTaskForProfile = null
                                                                    pickingTaskForProfile = true
                                                                    nav.navigate(Routes.PLANNER)
                                                                },
                                                                taskPicked = pickedTaskForProfile,
                                                                selectionMode = focusSelectionMode)
                                                        }
                                                    } else {
                    FocusScreen(onGoMaps = { nav.navigate(Routes.MAPS) },
                        onChooseNode = {
                            pickReturnRoute = Routes.FOCUS
                            nav.navigate(Routes.MAPS_PICK)
                        },
                        pickedNode = pickedNode,
                        // Each profile screen must open without a stale pick: pickedNode survives
                        // navigation by design (a pick pops back into the screen that
                        // asked for it), so clear it on entry. A node picked while this
                        // profile is open is set afterwards and still lands correctly.
                        onNewProfile = { pickedNode = null; nav.navigate(Routes.FOCUS_PROFILE) },
                        onOpenProfile = { id -> pickedNode = null; nav.navigate(Routes.focusProfileEdit(id)) },
                        // Dashboard running-session card: open the dial bound to that
                        // exact session (mind-map starts carry no profile id to edit).
                        onOpenSession = { sid ->
                            scope.launch {
                                pickedNode = repo.sessions.get(sid)?.let { repo.nodes.get(it.nodeId) }
                                nav.navigate(Routes.focusSessionDial(sid))
                            }
                        })
                    }
                } }
                composable(Routes.FOCUS_PROFILE) { IosScreenEnter {
                    FocusProfileScreen(
                        onBack = { nav.popBackStack() },
                        onStarted = { nav.popBackStack(Routes.FOCUS, false) },
                        onChooseNode = {
                            pickReturnRoute = Routes.FOCUS_PROFILE
                            nav.navigate(Routes.MAPS_MOVE)
                        },
                        pickedNode = pickedNode,
                        pickedProject = pickedProject,
                                                onChooseProject = { pickedProject = null; nav.navigate(Routes.PROJECT_PICK) },
                                                onChooseTask = {
                                                    pickedTaskForProfile = null
                                                    pickingTaskForProfile = true
                                                    nav.navigate(Routes.PLANNER)
                                                },
                                                taskPicked = pickedTaskForProfile,
                                                selectionMode = focusSelectionMode)
                                        } }
                composable(
                    route = Routes.FOCUS_PROFILE_EDIT,
                    arguments = listOf(navArgument("profileId") { type = NavType.LongType })
                ) { entry ->
                    val id = entry.arguments?.getLong("profileId") ?: 0L
                    IosScreenEnter {
                        FocusProfileScreen(
                            initialProfileId = id,
                            onBack = { nav.popBackStack() },
                            onStarted = { nav.popBackStack(Routes.FOCUS, false) },
                            onChooseNode = {
                                pickReturnRoute = Routes.focusProfileEdit(id)
                                nav.navigate(Routes.MAPS_MOVE)
                            },
                            pickedNode = pickedNode,
                            pickedProject = pickedProject,
                            onChooseProject = { pickedProject = null; nav.navigate(Routes.PROJECT_PICK) },
                            selectionMode = focusSelectionMode)
                    }
                }
                composable(
                    route = Routes.FOCUS_SESSION_DIAL,
                    arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                ) { entry ->
                    val sid = entry.arguments?.getLong("sessionId") ?: 0L
                    IosScreenEnter {
                        FocusProfileScreen(
                            boundSessionId = sid,
                            onBack = { nav.popBackStack() },
                            onStarted = { nav.popBackStack(Routes.FOCUS, false) },
                            onChooseNode = {
                                pickReturnRoute = Routes.focusSessionDial(sid)
                                nav.navigate(Routes.MAPS_MOVE)
                            },
                            pickedNode = pickedNode,
                            pickedProject = pickedProject,
                            onChooseProject = { pickedProject = null; nav.navigate(Routes.PROJECT_PICK) },
                            selectionMode = focusSelectionMode)
                    }
                }
                composable(Routes.PROJECT_PICK) { IosScreenEnter {
                                    ProjectPickScreen(
                                        // A pick made while a Planner task sheet was open asks the
                                        // planner to re-open that sheet with the profile on return:
                                        // navigating here disposes the planner composable, so its
                                        // own sheet state cannot survive the round trip.
                                        onPick = {
                                            pickedProject = it
                                            if (taskSheetPick) { taskSheetPick = false; reopenTaskSheet = true }
                                            nav.popBackStack()
                                        },
                                        onBack = { taskSheetPick = false; nav.popBackStack() })
                                } }
                composable(Routes.PLANNER) { IosScreenEnter {
                                    PlannerScreen(
                                                                            // The task sheet's "Mind Map profile" row opens the
                                                                                                                                                        // profile list (PROJECT_PICK); a pick pops back here with
                                                                                                                                                        // pickedProject set and re-opens the sheet.
                                                                                                                                                        pickedProfile = pickedProject,
                                                                                                                                                        reopenTaskSheet = reopenTaskSheet,
                                                                                                                                                        onConsumePickedProfile = {
                                                                                                                                                                                                                                        pickedProject = null
                                                                                                                                                                                                                                        reopenTaskSheet = false
                                                                                                                                                                                                                                    },
                                                                                                                                                                                                                                        taskSheetDraftTitle = taskSheetDraftTitle,
                                                                                                                                                                                                                                                                                                                        taskSheetDraftDetails = taskSheetDraftDetails,
                                                                                                                                                                                                                                                                                                                        taskSheetDraftProjectId = taskSheetDraftProjectId,
                                                                                                                                                                                                                                                                                                                                                                                                        taskSheetDraftFocusMode = taskSheetDraftFocusMode,
                                                                    taskPickMode = pickingTaskForProfile,
                                                                    onTaskPicked = { task ->
                                                                        pickedTaskForProfile = task
                                                                        pickingTaskForProfile = false
                                                                        nav.popBackStack()
                                                                    },
                                                                                                                                                                                                                                                                                                                                                                                                        onPickProfile = { t, d, pid, focus ->
                                                                                                                                                                                                                                                                                                                                                                                                            taskSheetDraftTitle = t
                                                                                                                                                                                                                                                                                                                                                                                                            taskSheetDraftDetails = d
                                                                                                                                                                                                                                                                                                                                                                                                            taskSheetDraftProjectId = pid
                                                                                                                                                                                                                                                                                                                                                                                                            taskSheetDraftFocusMode = focus
                                                                                                                                                                                                                                                                                                                                                                                                            taskSheetPick = true
                                                                                                                                                                                                                                                                                                                                                                                                            nav.navigate(Routes.PROJECT_PICK)
                                                                                                                                                                                                                                                                                                                                                                                                        },
                                                                                                                                                                                                                                        // Edit path: the edit sheet re-seeds from the stored row, so no
                                                                                                                                                                                                                                        // draft is carried and the sheet is not force re-opened.
                                                                                                                                                                                                                                        onEditPickProfile = { nav.navigate(Routes.PROJECT_PICK) })
                                } }
                composable(Routes.DETOX) { IosScreenEnter {
                                    DetoxScreen(onOpenProfile = { nav.navigate(Routes.detoxProfile(it)) },
                                        onNewProfile = { nav.navigate(Routes.DETOX_PROFILE_CREATE) })
                                } }
                                composable(Routes.DETOX_PROFILE_CREATE) {
                                    DetoxProfileCreateScreen(onBack = { nav.popBackStack() })
                                }
                composable(Routes.DETOX_PROFILE) { backStackEntry ->
                                    val profileId = backStackEntry.arguments?.getString("profileId")?.toLongOrNull() ?: 0L
                                    IosScreenEnter {
                                        DetoxProfileCreateScreen(profileId = profileId, onBack = { nav.popBackStack() })
                                    }
                                }
                composable(Routes.SEARCH) { SearchScreen(
                    onOpenProject = { nav.navigate(Routes.canvas(it)) },
                    onOpenNode = { pid, _ -> nav.navigate(Routes.canvas(pid)) },
                ) }
                composable(Routes.REVIEW) { ReviewScreen() }
                composable(
                    Routes.REVIEW_NODE,
                    arguments = listOf(navArgument("nodeId") { type = NavType.LongType }),
                ) { entry -> ReviewScreen(filterNodeId = entry.arguments?.getLong("nodeId")) }
                composable(
                    Routes.PROJECT_DASHBOARD,
                    arguments = listOf(navArgument("projectId") { type = NavType.LongType }),
                ) { entry ->
                    val pid = entry.arguments?.getLong("projectId") ?: 0L
                    TemplateDashboardScreen(
                        projectId = pid,
                        onBack = { nav.popBackStack() },
                        onOpenCanvas = { nav.navigate(Routes.canvas(pid)) },
                    )
                }
                composable(
                                    Routes.TIMER_SELECT,
                    arguments = listOf(navArgument("nodeId") { type = NavType.LongType }),
                ) { entry ->
                    val nodeId = entry.arguments?.getLong("nodeId") ?: 0L
                    TimerSelectScreen(nodeId = nodeId, onBack = { nav.popBackStack() })
                }
                composable(Routes.ANALYTICS) { AnalyticsScreen() }
                composable(Routes.SETTINGS) { IosScreenEnter { SettingsScreen() } }
                composable(
                    Routes.CANVAS,
                    arguments = listOf(navArgument("projectId") { type = NavType.LongType }),
                ) { entry ->
                    val pid = entry.arguments?.getLong("projectId") ?: 0L
                    CanvasScreen(projectId = pid, onBack = { nav.popBackStack() }, onStartFocus = { node -> startFocus(node) },
                        onRecall = { node -> nav.navigate(Routes.reviewNode(node.id)) },
                        onReviewNode = { node -> nav.navigate(Routes.reviewNode(node.id)) },
                        onOpenDashboard = { nav.navigate(Routes.projectDashboard(pid)) },
                                                onOpenPlanner = { nav.navigate(Routes.PLANNER) })
                }
                composable(
                    Routes.CANVAS_PICK,
                    arguments = listOf(navArgument("projectId") { type = NavType.LongType }),
                ) { entry ->
                    val pid = entry.arguments?.getLong("projectId") ?: 0L
                    CanvasScreen(projectId = pid,                        onBack = { nav.popBackStack(pickReturnRoute, false) },
                        onStartFocus = { node -> startFocus(node) },
                        onRecall = { node -> nav.navigate(Routes.reviewNode(node.id)) },
                        onReviewNode = { node -> nav.navigate(Routes.reviewNode(node.id)) },
                        onOpenDashboard = { nav.navigate(Routes.projectDashboard(pid)) },
                                                onOpenPlanner = { nav.navigate(Routes.PLANNER) },
                        zenPick = true,
                        onPickZenNode = { node ->
                                                    pickedNode = node
                                                    nav.popBackStack(pickReturnRoute, false)
                                                })
                                        }
                                    }
                                }
                            }
                        }
                        }
