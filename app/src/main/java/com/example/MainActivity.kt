package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.performSignOut
import com.example.data.firestore.HubRepository
import com.example.data.model.CalendarEvent
import com.example.data.model.DateUtils
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.UiState
import com.example.data.nutrition.NutritionRepository
import com.example.data.weather.WeatherRepository
import com.example.ui.MainHubViewModel
import com.example.ui.components.AiCoachSheet
import com.example.ui.components.CitySearchDialog
import com.example.ui.components.ClassSlotEditorSheet
import com.example.ui.components.EventEditorSheet
import com.example.ui.components.FeedTab
import com.example.ui.components.GradeEditorSheet
import com.example.ui.components.LiveFeedsSheet
import com.example.ui.components.NutritionDetailSheet
import com.example.ui.components.QuickAddPickerSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.SubjectEditorSheet
import com.example.ui.components.TaskEditorSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.GradesScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.DaygridTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class HubTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    TODAY("today", R.string.nav_today, Icons.Rounded.WbSunny, Icons.Outlined.WbSunny),
    CALENDAR("calendar", R.string.nav_calendar, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    TASKS("tasks", R.string.nav_tasks, Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    GRADES("grades", R.string.nav_grades, Icons.Rounded.School, Icons.Outlined.School),
}

private sealed interface ActiveModal {
    data object QuickAddPicker : ActiveModal
    data class TaskEditor(
        val task: TaskItem? = null,
        val prefilledSubjectId: String? = null,
        val prefilledTitle: String? = null,
    ) : ActiveModal
    data class EventEditor(val event: CalendarEvent? = null, val defaultDay: Long = DateUtils.todayEpochDay()) : ActiveModal
    data class SubjectEditor(val subject: Subject? = null) : ActiveModal
    data class GradeEditor(val subjectId: String? = null) : ActiveModal
    data object ClassSlotEditor : ActiveModal
    data object Settings : ActiveModal
    data object CitySearch : ActiveModal
    data object AiCoach : ActiveModal
    data object CalorieTracker : ActiveModal
    data class LiveFeeds(val initialTab: FeedTab = FeedTab.NEWS) : ActiveModal
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        DaygridTheme {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        val user = currentUser!!
        val uid = user.uid
        val context = LocalContext.current.applicationContext
        key(uid) {
            val vm: MainHubViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        MainHubViewModel(
                            repository = HubRepository(context),
                            weatherRepository = WeatherRepository(context),
                            nutritionRepository = NutritionRepository(context, uid),
                        )
                    }
                },
            )
            val userSettings by vm.settings.collectAsStateWithLifecycle()
            DaygridTheme(
                themeMode = userSettings.themeEnum,
                dynamicColor = userSettings.useDynamicColor,
            ) {
                AuthenticatedHubShell(
                    viewModel = vm,
                    userDisplayName = user.displayName,
                    userEmail = user.email,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedHubShell(
    viewModel: MainHubViewModel,
    userDisplayName: String?,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val hubState by viewModel.hubState.collectAsStateWithLifecycle()
    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()
    val cityResults by viewModel.cityResults.collectAsStateWithLifecycle()
    val isSearchingCity by viewModel.isSearchingCity.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    val feedsState by viewModel.feedsState.collectAsStateWithLifecycle()
    val isLoadingFeeds by viewModel.isLoadingFeeds.collectAsStateWithLifecycle()
    val nutritionState by viewModel.nutritionState.collectAsStateWithLifecycle()
    val isParsingSmartSchedule by viewModel.isParsingSmartSchedule.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HubTab.TODAY) }
    var activeModal by remember { mutableStateOf<ActiveModal?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (currentTab != HubTab.TODAY) {
        BackHandler { currentTab = HubTab.TODAY }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbar.collect { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg.text,
                actionLabel = msg.actionLabel,
                duration = if (msg.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                msg.onAction?.invoke()
            }
        }
    }

    val firstName = remember(userDisplayName) {
        userDisplayName?.trim()?.substringBefore(" ")?.takeIf { it.isNotBlank() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (hubState is UiState.Success && !useNavRail) {
                    FloatingActionButton(
                        onClick = { activeModal = ActiveModal.QuickAddPicker },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("quick_add_fab"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_quick_add),
                        )
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        HubTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        header = {
                            if (hubState is UiState.Success) {
                                FloatingActionButton(
                                    onClick = { activeModal = ActiveModal.QuickAddPicker },
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(top = 8.dp).testTag("quick_add_fab"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_quick_add))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        HubTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.fillMaxSize().widthIn(max = 860.dp)) {
                        when (val state = hubState) {
                            is UiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.size(12.dp))
                                    Text(
                                        text = "Syncing your Daygrid…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = MaterialTheme.shapes.large,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "Sync issue",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                            Text(
                                                text = state.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                    }
                                }
                            }
                            is UiState.Success -> {
                                val snap = state.data
                                when (currentTab) {
                                    HubTab.TODAY -> TodayScreen(
                                        snapshot = snap,
                                        userFirstName = firstName,
                                        weatherState = weatherState,
                                        feedsState = feedsState,
                                        isLoadingFeeds = isLoadingFeeds,
                                        liveConsumedCalories = nutritionState.totals.caloriesKcal.toInt().let { roomVal ->
                                            if (nutritionState.todayMeals.isNotEmpty()) roomVal
                                            else snap.settings.consumedCaloriesFor(DateUtils.todayEpochDay())
                                        },
                                        liveCalorieGoal = nutritionState.goals.caloriesKcal.toInt().coerceIn(500, 15000),
                                        isParsingSmartSchedule = isParsingSmartSchedule,
                                        onSmartScheduleSentence = viewModel::smartScheduleFromSentence,
                                        onOpenSettings = { activeModal = ActiveModal.Settings },
                                        onOpenAiCoach = { activeModal = ActiveModal.AiCoach },
                                        onOpenCalories = { activeModal = ActiveModal.CalorieTracker },
                                        onOpenFeeds = { tab -> activeModal = ActiveModal.LiveFeeds(tab) },
                                        onRefreshFeeds = viewModel::refreshFeeds,
                                        onRefreshWeather = viewModel::refreshWeather,
                                        onOpenCityPicker = { activeModal = ActiveModal.CitySearch },
                                        onUseLocation = viewModel::useApproximateLocation,
                                        onToggleTask = viewModel::toggleTaskCompleted,
                                        onOpenCalendar = { currentTab = HubTab.CALENDAR },
                                        onOpenTasks = { currentTab = HubTab.TASKS },
                                        onOpenGrades = { currentTab = HubTab.GRADES },
                                        onScheduleStudyForSubject = { subj ->
                                            activeModal = ActiveModal.TaskEditor(
                                                prefilledSubjectId = subj.id,
                                                prefilledTitle = "Study ${subj.name}",
                                            )
                                        },
                                        onQuickAddTask = { activeModal = ActiveModal.TaskEditor() },
                                    )
                                    HubTab.CALENDAR -> CalendarScreen(
                                        snapshot = snap,
                                        onReoptimize = viewModel::reoptimizeSchedule,
                                        onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                                        onToggleTaskPinned = viewModel::toggleTaskPinned,
                                        onEditTask = { activeModal = ActiveModal.TaskEditor(task = it) },
                                        onEditEvent = { activeModal = ActiveModal.EventEditor(event = it) },
                                        onQuickAddForDay = { day -> activeModal = ActiveModal.EventEditor(defaultDay = day) },
                                    )
                                    HubTab.TASKS -> TasksScreen(
                                        snapshot = snap,
                                        onToggleCompleted = viewModel::toggleTaskCompleted,
                                        onTogglePinned = viewModel::toggleTaskPinned,
                                        onEditTask = { activeModal = ActiveModal.TaskEditor(task = it) },
                                        onDeleteTask = viewModel::deleteTask,
                                        onReoptimize = viewModel::reoptimizeSchedule,
                                        onAddTask = { activeModal = ActiveModal.TaskEditor() },
                                    )
                                    HubTab.GRADES -> GradesScreen(
                                        snapshot = snap,
                                        onAddSubject = { activeModal = ActiveModal.SubjectEditor() },
                                        onEditSubject = { activeModal = ActiveModal.SubjectEditor(it) },
                                        onDeleteSubject = viewModel::deleteSubject,
                                        onAddGradeForSubject = { activeModal = ActiveModal.GradeEditor(it.id) },
                                        onDeleteGrade = viewModel::deleteGrade,
                                        onScheduleStudyForSubject = { subj ->
                                            activeModal = ActiveModal.TaskEditor(
                                                prefilledSubjectId = subj.id,
                                                prefilledTitle = "Study ${subj.name}",
                                            )
                                        },
                                        onAddClassSlot = { activeModal = ActiveModal.ClassSlotEditor },
                                        onDeleteClassSlot = viewModel::deleteClassSlot,
                                        onToggleWeekParity = {
                                            val next = if (snap.settings.weekParityMode == "A") "B" else "A"
                                            viewModel.saveSettings(snap.settings.copy(weekParityMode = next))
                                        },
                                    )
                                }

                                // Active bottom sheets & dialogs
                                when (val modal = activeModal) {
                                    null -> Unit
                                    ActiveModal.QuickAddPicker -> QuickAddPickerSheet(
                                        hasSubjects = snap.subjects.isNotEmpty(),
                                        onDismiss = { activeModal = null },
                                        onPickTask = { activeModal = ActiveModal.TaskEditor() },
                                        onPickEvent = { activeModal = ActiveModal.EventEditor() },
                                        onPickGrade = { activeModal = ActiveModal.GradeEditor() },
                                        onPickSubject = { activeModal = ActiveModal.SubjectEditor() },
                                        onPickCalories = { activeModal = ActiveModal.CalorieTracker },
                                        onPickAiCoach = { activeModal = ActiveModal.AiCoach },
                                    )
                                    is ActiveModal.TaskEditor -> TaskEditorSheet(
                                        initialTask = modal.task,
                                        prefilledSubjectId = modal.prefilledSubjectId,
                                        prefilledTitle = modal.prefilledTitle,
                                        subjects = snap.subjects,
                                        previewSlot = viewModel::previewAutoSlot,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::saveTask,
                                        onDelete = viewModel::deleteTask,
                                    )
                                    is ActiveModal.EventEditor -> EventEditorSheet(
                                        initialEvent = modal.event,
                                        defaultDay = modal.defaultDay,
                                        subjects = snap.subjects,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::saveEvent,
                                        onDelete = viewModel::deleteEvent,
                                    )
                                    is ActiveModal.SubjectEditor -> SubjectEditorSheet(
                                        initialSubject = modal.subject,
                                        defaultSemester = snap.settings.activeSemester,
                                        scale = snap.settings.scaleEnum,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::saveSubject,
                                    )
                                    is ActiveModal.GradeEditor -> GradeEditorSheet(
                                        subjects = snap.subjects,
                                        initialSubjectId = modal.subjectId,
                                        scale = snap.settings.scaleEnum,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::addGrade,
                                    )
                                    ActiveModal.ClassSlotEditor -> ClassSlotEditorSheet(
                                        subjects = snap.subjects,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::addClassSlot,
                                    )
                                    ActiveModal.Settings -> SettingsSheet(
                                        settings = snap.settings,
                                        userEmail = userEmail,
                                        onDismiss = { activeModal = null },
                                        onSave = viewModel::saveSettings,
                                        onSignOut = {
                                            performSignOut(credentialManager, scope)
                                        },
                                    )
                                    ActiveModal.CitySearch -> CitySearchDialog(
                                        results = cityResults,
                                        isSearching = isSearchingCity,
                                        onSearch = viewModel::searchCities,
                                        onSelect = viewModel::selectWeatherCity,
                                        onDismiss = { activeModal = null },
                                    )
                                    ActiveModal.AiCoach -> AiCoachSheet(
                                        state = aiCoachState,
                                        onSendPrompt = viewModel::sendCoachPrompt,
                                        onGeneratePlan = viewModel::generateTaskPlan,
                                        onAcceptTask = viewModel::acceptSuggestedTask,
                                        onAcceptAllTasks = viewModel::acceptAllSuggestedTasks,
                                        onClear = viewModel::clearCoachSession,
                                        onDismiss = { activeModal = null },
                                    )
                                    ActiveModal.CalorieTracker -> NutritionDetailSheet(
                                        state = nutritionState,
                                        onLookupBarcode = viewModel::lookupBarcode,
                                        onSearchFood = viewModel::searchFood,
                                        onSelectProduct = viewModel::selectOffProduct,
                                        onLogProduct = viewModel::logOffProduct,
                                        onLogManualMeal = viewModel::logManualMeal,
                                        onLogPreset = viewModel::logPresetMeal,
                                        onSaveMealAsBreakfast = viewModel::saveMealAsDefaultBreakfast,
                                        onDeleteMeal = viewModel::deleteMeal,
                                        onDeletePreset = viewModel::deletePreset,
                                        onCalculateGoalsWithGemini = viewModel::calculateNutritionGoalsWithGemini,
                                        onDismiss = { activeModal = null },
                                    )
                                    is ActiveModal.LiveFeeds -> LiveFeedsSheet(
                                        initialTab = modal.initialTab,
                                        feeds = feedsState,
                                        isLoading = isLoadingFeeds,
                                        onRefresh = viewModel::refreshFeeds,
                                        onDismiss = { activeModal = null },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
