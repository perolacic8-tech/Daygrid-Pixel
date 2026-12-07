package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CoachChatMessage
import com.example.ai.DaygridAiCoach
import com.example.ai.NutritionProfileInput
import com.example.ai.SuggestedTaskPlan
import com.example.data.feeds.LiveFeedRepository
import com.example.data.feeds.LiveFeedsSnapshot
import com.example.data.firestore.HubRepository
import com.example.data.nutrition.DailyNutrientTotals
import com.example.data.nutrition.MealLogEntity
import com.example.data.nutrition.MealPresetEntity
import com.example.data.nutrition.NutritionGoalsEntity
import com.example.data.nutrition.NutritionRepository
import com.example.data.nutrition.OffFoodProduct
import com.example.data.nutrition.OpenFoodFactsClient
import com.example.ui.components.NutritionUiState
import com.example.data.model.CalendarEvent
import com.example.data.model.ClassSlot
import com.example.data.model.DateUtils
import com.example.data.model.GradeEntry
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TimelineBlock
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.weather.GeocodedCity
import com.example.data.weather.WeatherRepository
import com.example.data.weather.WeatherSnapshot
import com.example.domain.AutoSchedulerEngine
import com.example.domain.GradeCalculator
import com.example.domain.ScheduledSlot
import com.example.domain.SubjectSummary
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SnackbarMessage(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

data class AiCoachUiState(
    val messages: List<CoachChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val planSummary: String? = null,
    val suggestedTasks: List<SuggestedTaskPlan> = emptyList(),
    val isPlanning: Boolean = false,
)

data class HubSnapshot(
    val settings: UserSettings = UserSettings(),
    val events: List<CalendarEvent> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val subjects: List<Subject> = emptyList(),
    val grades: List<GradeEntry> = emptyList(),
    val classSlots: List<ClassSlot> = emptyList(),
    val subjectSummaries: List<SubjectSummary> = emptyList(),
    val overallAverage: Double? = null,
) {
    fun subjectById(id: String?): Subject? =
        if (id.isNullOrBlank()) null else subjects.firstOrNull { it.id == id }

    fun timelineForDay(epochDay: Long): List<TimelineBlock> {
        val classes = AutoSchedulerEngine.classSlotsForDay(
            epochDay = epochDay,
            classSlots = classSlots,
            activeWeekParity = settings.activeParityEnum,
        ).map { slot -> TimelineBlock.ClassBlock(slot, subjectById(slot.subjectId)) }

        val dayEvents = events
            .filter { it.dateEpochDay == epochDay }
            .map { e -> TimelineBlock.EventBlock(e, subjectById(e.subjectId)) }

        val dayTasks = tasks
            .filter { it.scheduledDateEpochDay == epochDay && it.scheduledStartMin != null }
            .map { t -> TimelineBlock.TaskBlock(t, subjectById(t.subjectId)) }

        return (classes + dayEvents + dayTasks).sortedWith(
            compareBy<TimelineBlock>({ it.startMin }, { it.endMin }),
        )
    }
}

class MainHubViewModel(
    private val repository: HubRepository,
    private val weatherRepository: WeatherRepository,
    private val nutritionRepository: NutritionRepository,
    private val offClient: OpenFoodFactsClient = OpenFoodFactsClient(),
    private val liveFeedRepository: LiveFeedRepository = LiveFeedRepository(),
    private val aiCoach: DaygridAiCoach = DaygridAiCoach(),
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(
        fallbackMessage: String,
    ): StateFlow<UiState<T>> = this
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: fallbackMessage))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private val settingsState = repository.observeSettings().toSafeUiState("Unable to load settings.")
    private val eventsState = repository.observeEvents().toSafeUiState("Unable to load calendar events.")
    private val tasksState = repository.observeTasks().toSafeUiState("Unable to load tasks.")
    private val subjectsState = repository.observeSubjects().toSafeUiState("Unable to load subjects.")
    private val gradesState = repository.observeGrades().toSafeUiState("Unable to load grades.")
    private val classSlotsState = repository.observeClassSlots().toSafeUiState("Unable to load timetable.")

    val settings: StateFlow<UserSettings> = settingsState
        .map { (it as? UiState.Success)?.data ?: UserSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings())

    val hubState: StateFlow<UiState<HubSnapshot>> = combine(
        combine(settingsState, eventsState, tasksState) { s, e, t -> Triple(s, e, t) },
        combine(subjectsState, gradesState, classSlotsState) { su, g, c -> Triple(su, g, c) },
    ) { (s, e, t), (su, g, c) ->
        val firstError = listOf(s, e, t, su, g, c).filterIsInstance<UiState.Error>().firstOrNull()
        if (firstError != null) {
            firstError
        } else if (listOf(s, e, t, su, g, c).any { it is UiState.Loading }) {
            UiState.Loading
        } else {
            val loadedSettings = (s as UiState.Success).data
            val loadedEvents = (e as UiState.Success).data
            val loadedTasks = (t as UiState.Success).data
            val loadedSubjects = (su as UiState.Success).data.sortedBy { it.name.lowercase() }
            val loadedGrades = (g as UiState.Success).data.sortedByDescending { it.dateEpochDay }
            val loadedSlots = (c as UiState.Success).data.sortedWith(
                compareBy<ClassSlot>({ it.dayOfWeek }, { it.startMin }),
            )
            val summaries = loadedSubjects.map { subject ->
                GradeCalculator.summarizeSubject(subject, loadedGrades, loadedSettings.scaleEnum)
            }
            val overall = GradeCalculator.overallAverage(summaries)
            UiState.Success(
                HubSnapshot(
                    settings = loadedSettings,
                    events = loadedEvents,
                    tasks = loadedTasks,
                    subjects = loadedSubjects,
                    grades = loadedGrades,
                    classSlots = loadedSlots,
                    subjectSummaries = summaries,
                    overallAverage = overall,
                ),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _weatherState = MutableStateFlow<UiState<WeatherSnapshot>>(UiState.Loading)
    val weatherState: StateFlow<UiState<WeatherSnapshot>> = _weatherState.asStateFlow()

    private val _cityResults = MutableStateFlow<List<GeocodedCity>>(emptyList())
    val cityResults: StateFlow<List<GeocodedCity>> = _cityResults.asStateFlow()

    private val _isSearchingCity = MutableStateFlow(false)
    val isSearchingCity: StateFlow<Boolean> = _isSearchingCity.asStateFlow()

    private val _snackbar = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<SnackbarMessage> = _snackbar.asSharedFlow()

    private val _feedsState = MutableStateFlow(LiveFeedsSnapshot())
    val feedsState: StateFlow<LiveFeedsSnapshot> = _feedsState.asStateFlow()

    private val _isLoadingFeeds = MutableStateFlow(false)
    val isLoadingFeeds: StateFlow<Boolean> = _isLoadingFeeds.asStateFlow()

    private val _isParsingSmartSchedule = MutableStateFlow(false)
    val isParsingSmartSchedule: StateFlow<Boolean> = _isParsingSmartSchedule.asStateFlow()

    private data class NutritionTransientState(
        val scannedProduct: OffFoodProduct? = null,
        val searchResults: List<OffFoodProduct> = emptyList(),
        val isLookingUpFood: Boolean = false,
        val foodError: String? = null,
        val isCalculatingGoals: Boolean = false,
        val goalError: String? = null,
    )

    private val _nutritionTransient = MutableStateFlow(NutritionTransientState())
    private val todayDayForNutrition = DateUtils.todayEpochDay()

    val nutritionState: StateFlow<NutritionUiState> = combine(
        nutritionRepository.observeMealsForDay(todayDayForNutrition),
        nutritionRepository.observePresets(),
        nutritionRepository.observeGoals(),
        _nutritionTransient,
    ) { meals, presets, goals, transient ->
        val effectiveGoals = goals ?: NutritionGoalsEntity(
            userId = "",
            caloriesKcal = settings.value.dailyCaloriesGoal.toDouble().coerceIn(500.0, 15000.0),
        )
        NutritionUiState(
            todayMeals = meals,
            presets = presets,
            goals = effectiveGoals,
            totals = DailyNutrientTotals.fromMeals(meals),
            scannedProduct = transient.scannedProduct,
            searchResults = transient.searchResults,
            isLookingUpFood = transient.isLookingUpFood,
            foodError = transient.foodError,
            isCalculatingGoals = transient.isCalculatingGoals,
            goalError = transient.goalError,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NutritionUiState())

    private val _aiCoachState = MutableStateFlow(AiCoachUiState())
    val aiCoachState: StateFlow<AiCoachUiState> = _aiCoachState.asStateFlow()
    private val aiChatHistory = mutableListOf<Content>()
    private var nextMessageSeq = 0

    init {
        viewModelScope.launch {
            settings
                .map { Triple(it.weatherCity, it.weatherLat, it.weatherLon) }
                .distinctUntilChanged()
                .collect { (city, lat, lon) ->
                    loadWeather(city, lat, lon)
                }
        }
        refreshFeeds()
    }

    private fun currentSnapshot(): HubSnapshot =
        (hubState.value as? UiState.Success)?.data ?: HubSnapshot(settings = settings.value)

    private fun showMessage(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _snackbar.tryEmit(SnackbarMessage(text, actionLabel, onAction))
    }

    // --- Weather Actions ---

    fun refreshWeather() {
        val s = settings.value
        viewModelScope.launch {
            loadWeather(s.weatherCity, s.weatherLat, s.weatherLon)
        }
    }

    private suspend fun loadWeather(city: String, lat: Double, lon: Double) {
        _weatherState.value = UiState.Loading
        weatherRepository.fetchWeather(city, lat, lon)
            .onSuccess { _weatherState.value = UiState.Success(it) }
            .onFailure { err ->
                _weatherState.value = UiState.Error(
                    err.localizedMessage ?: "Couldn't refresh live weather.",
                )
            }
    }

    fun searchCities(query: String) {
        viewModelScope.launch {
            if (query.trim().length < 2) {
                _cityResults.value = emptyList()
                return@launch
            }
            _isSearchingCity.value = true
            weatherRepository.searchCities(query)
                .onSuccess { _cityResults.value = it }
                .onFailure { showMessage("City search failed. Check your connection.") }
            _isSearchingCity.value = false
        }
    }

    fun selectWeatherCity(city: GeocodedCity) {
        val updated = settings.value.copy(
            weatherCity = city.name.take(100),
            weatherLat = city.latitude,
            weatherLon = city.longitude,
        )
        viewModelScope.launch {
            repository.saveSettings(updated)
                .onSuccess {
                    _cityResults.value = emptyList()
                    loadWeather(updated.weatherCity, updated.weatherLat, updated.weatherLon)
                    showMessage("Weather set to ${updated.weatherCity}")
                }
                .onFailure { showMessage("Couldn't save weather city.") }
        }
    }

    fun useApproximateLocation() {
        viewModelScope.launch {
            _weatherState.value = UiState.Loading
            weatherRepository.getApproximateLocation()
                .onSuccess { city -> selectWeatherCity(city) }
                .onFailure { err ->
                    showMessage(err.message ?: "Location unavailable.")
                    refreshWeather()
                }
        }
    }

    // --- Auto-Scheduler Preview & Actions ---

    fun previewAutoSlot(
        durationMin: Int,
        priority: TaskPriority,
        dueEpochDay: Long?,
        excludeTaskId: String? = null,
    ): ScheduledSlot? {
        val snap = currentSnapshot()
        return AutoSchedulerEngine.findBestSlot(
            durationMin = durationMin,
            priority = priority,
            dueEpochDay = dueEpochDay,
            events = snap.events,
            classSlots = snap.classSlots,
            existingTasks = snap.tasks,
            settings = snap.settings,
            excludeTaskId = excludeTaskId,
        )
    }

    fun saveTask(task: TaskItem, isNew: Boolean) {
        viewModelScope.launch {
            val snap = currentSnapshot()
            val resolvedTask = if (task.autoSchedule && !task.pinned && !task.completed) {
                val slot = AutoSchedulerEngine.findBestSlot(
                    durationMin = task.durationMin.toInt(),
                    priority = task.priorityEnum,
                    dueEpochDay = task.dueEpochDay,
                    events = snap.events,
                    classSlots = snap.classSlots,
                    existingTasks = snap.tasks,
                    settings = snap.settings,
                    excludeTaskId = task.id.takeIf { it.isNotBlank() },
                )
                task.copy(
                    scheduledDateEpochDay = slot?.dateEpochDay,
                    scheduledStartMin = slot?.startMin?.toLong(),
                )
            } else {
                task
            }

            val result = if (isNew || resolvedTask.id.isBlank()) {
                repository.addTask(resolvedTask).map { Unit }
            } else {
                repository.updateTask(resolvedTask)
            }

            result.onSuccess {
                val msg = when {
                    resolvedTask.autoSchedule && resolvedTask.hasScheduledSlot -> {
                        val day = DateUtils.relativeDayLabel(resolvedTask.scheduledDateEpochDay!!)
                        val range = DateUtils.formatTimeRange(
                            resolvedTask.scheduledStartMin!!.toInt(),
                            resolvedTask.scheduledEndMin!!,
                        )
                        "Scheduled: $day · $range"
                    }
                    resolvedTask.autoSchedule -> "Saved — no open slot fit before deadline"
                    isNew -> "Task added"
                    else -> "Task updated"
                }
                showMessage(msg)
            }.onFailure { err ->
                showMessage(err.message ?: "Failed to save task.")
            }
        }
    }

    fun reoptimizeSchedule() {
        viewModelScope.launch {
            val snap = currentSnapshot()
            val result = AutoSchedulerEngine.reoptimizeTasks(
                tasks = snap.tasks,
                events = snap.events,
                classSlots = snap.classSlots,
                settings = snap.settings,
            )
            if (result.updates.isEmpty()) {
                val msg = if (result.overflowCount > 0) {
                    "Schedule unchanged (${result.overflowCount} task(s) still need a slot)"
                } else {
                    "Your schedule is already optimally packed"
                }
                showMessage(msg)
                return@launch
            }
            repository.batchUpdateTaskSlots(result.updates)
                .onSuccess {
                    val moved = result.updates.size
                    val overflowNote = if (result.overflowCount > 0) " · ${result.overflowCount} need a slot" else ""
                    showMessage("Re-optimized $moved task(s)$overflowNote")
                }
                .onFailure { showMessage("Couldn't re-optimize schedule.") }
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        val next = !task.completed
        viewModelScope.launch {
            repository.setTaskCompleted(task.id, next)
                .onSuccess {
                    if (next) {
                        showMessage("Completed \"${task.title}\"", actionLabel = "Undo") {
                            viewModelScope.launch { repository.setTaskCompleted(task.id, false) }
                        }
                    }
                }
                .onFailure { showMessage("Couldn't update task.") }
        }
    }

    fun toggleTaskPinned(task: TaskItem) {
        val next = !task.pinned
        viewModelScope.launch {
            repository.setTaskPinned(task.id, next)
                .onSuccess {
                    showMessage(if (next) "Slot pinned" else "Slot unpinned for auto-scheduling")
                }
                .onFailure { showMessage("Couldn't update pin state.") }
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch {
            repository.deleteTask(task.id)
                .onSuccess {
                    showMessage("Deleted \"${task.title}\"", actionLabel = "Undo") {
                        viewModelScope.launch { repository.addTask(task.copy(id = "")) }
                    }
                }
                .onFailure { showMessage("Couldn't delete task.") }
        }
    }

    // --- Event Actions ---

    fun saveEvent(event: CalendarEvent, isNew: Boolean) {
        viewModelScope.launch {
            val res = if (isNew || event.id.isBlank()) {
                repository.addEvent(event).map { Unit }
            } else {
                repository.updateEvent(event)
            }
            res.onSuccess {
                showMessage(if (isNew) "${event.typeEnum.label} added to calendar" else "Event updated")
            }.onFailure { err ->
                showMessage(err.message ?: "Failed to save event.")
            }
        }
    }

    fun deleteEvent(event: CalendarEvent) {
        viewModelScope.launch {
            repository.deleteEvent(event.id)
                .onSuccess {
                    showMessage("Removed \"${event.title}\"", actionLabel = "Undo") {
                        viewModelScope.launch { repository.addEvent(event.copy(id = "")) }
                    }
                }
                .onFailure { showMessage("Couldn't delete event.") }
        }
    }

    // --- Academic Actions ---

    fun saveSubject(subject: Subject, isNew: Boolean) {
        viewModelScope.launch {
            val res = if (isNew || subject.id.isBlank()) {
                repository.addSubject(subject).map { Unit }
            } else {
                repository.updateSubject(subject)
            }
            res.onSuccess {
                showMessage(if (isNew) "Added subject \"${subject.name}\"" else "Subject updated")
            }.onFailure { err ->
                showMessage(err.message ?: "Couldn't save subject.")
            }
        }
    }

    fun deleteSubject(subject: Subject) {
        val snap = currentSnapshot()
        val gradeIds = snap.grades.filter { it.subjectId == subject.id }.map { it.id }
        val slotIds = snap.classSlots.filter { it.subjectId == subject.id }.map { it.id }
        viewModelScope.launch {
            repository.deleteSubjectCascade(subject.id, gradeIds, slotIds)
                .onSuccess { showMessage("Deleted \"${subject.name}\"") }
                .onFailure { showMessage("Couldn't delete subject.") }
        }
    }

    fun addGrade(grade: GradeEntry) {
        viewModelScope.launch {
            repository.addGrade(grade)
                .onSuccess { showMessage("Grade logged") }
                .onFailure { err -> showMessage(err.message ?: "Couldn't save grade.") }
        }
    }

    fun deleteGrade(grade: GradeEntry) {
        viewModelScope.launch {
            repository.deleteGrade(grade.id)
                .onSuccess {
                    showMessage("Deleted \"${grade.title}\"", actionLabel = "Undo") {
                        viewModelScope.launch { repository.addGrade(grade.copy(id = "")) }
                    }
                }
                .onFailure { showMessage("Couldn't delete grade.") }
        }
    }

    fun addClassSlot(slot: ClassSlot) {
        viewModelScope.launch {
            repository.addClassSlot(slot)
                .onSuccess { showMessage("Added to weekly timetable") }
                .onFailure { err -> showMessage(err.message ?: "Couldn't save class slot.") }
        }
    }

    fun deleteClassSlot(slot: ClassSlot) {
        viewModelScope.launch {
            repository.deleteClassSlot(slot.id)
                .onSuccess { showMessage("Removed class slot") }
                .onFailure { showMessage("Couldn't remove class slot.") }
        }
    }

    // --- Settings & Daily Calories Actions ---

    fun saveSettings(updated: UserSettings) {
        viewModelScope.launch {
            repository.saveSettings(updated)
                .onSuccess { showMessage("Preferences saved") }
                .onFailure { showMessage("Couldn't save preferences.") }
        }
    }

    fun saveCalories(consumed: Int, goal: Int) {
        val today = DateUtils.todayEpochDay()
        val safeConsumed = consumed.coerceIn(0, 25000).toLong()
        val safeGoal = goal.coerceIn(500, 15000).toLong()
        val updated = settings.value.copy(
            dailyCaloriesConsumed = safeConsumed,
            dailyCaloriesGoal = safeGoal,
            caloriesDateEpochDay = today,
        )
        viewModelScope.launch {
            repository.saveSettings(updated)
                .onSuccess { showMessage("Calories saved: $safeConsumed / $safeGoal kcal") }
                .onFailure { showMessage("Couldn't save calories.") }
        }
    }

    // --- Live News & NBA Feed Actions ---

    fun refreshFeeds() {
        viewModelScope.launch {
            _isLoadingFeeds.value = true
            val newsDeferred = async { liveFeedRepository.fetchNews() }
            val nbaDeferred = async { liveFeedRepository.fetchNbaScoreboard() }
            val newsRes = newsDeferred.await()
            val nbaRes = nbaDeferred.await()
            val prev = _feedsState.value
            _feedsState.value = LiveFeedsSnapshot(
                headlines = newsRes.getOrElse { prev.headlines },
                nbaGames = nbaRes.getOrElse { prev.nbaGames },
                newsError = newsRes.exceptionOrNull()?.localizedMessage,
                nbaError = nbaRes.exceptionOrNull()?.localizedMessage,
            )
            _isLoadingFeeds.value = false
        }
    }

    // --- Gemini AI Coach Actions (Firebase AI Logic) ---

    fun sendCoachPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _aiCoachState.value.isLoading) return

        val userMsg = CoachChatMessage(id = "u_${nextMessageSeq++}", isUser = true, text = prompt)
        val modelMsgId = "m_${nextMessageSeq++}"
        val snap = currentSnapshot()
        val weather = (weatherState.value as? UiState.Success)?.data
        val contextBlock = DaygridAiCoach.buildContextSummary(snap, weather)

        _aiCoachState.value = _aiCoachState.value.copy(
            messages = _aiCoachState.value.messages + userMsg,
            isLoading = true,
            errorMessage = null,
        )

        viewModelScope.launch {
            try {
                val fullReply = aiCoach.streamReply(
                    userPrompt = prompt,
                    priorHistory = aiChatHistory.toList(),
                    contextBlock = contextBlock,
                    onResetStream = {
                        _aiCoachState.value = _aiCoachState.value.copy(
                            messages = _aiCoachState.value.messages.filterNot { it.id == modelMsgId },
                            isLoading = true,
                        )
                    },
                    onDelta = { accumulated ->
                        val current = _aiCoachState.value.messages.filterNot { it.id == modelMsgId }
                        _aiCoachState.value = _aiCoachState.value.copy(
                            messages = current + CoachChatMessage(
                                id = modelMsgId,
                                isUser = false,
                                text = accumulated,
                                isStreaming = true,
                            ),
                            isLoading = true,
                        )
                    },
                )

                if (fullReply.isNotBlank()) {
                    aiChatHistory.add(content("user") { text(prompt) })
                    aiChatHistory.add(content("model") { text(fullReply) })
                    val current = _aiCoachState.value.messages.filterNot { it.id == modelMsgId }
                    _aiCoachState.value = _aiCoachState.value.copy(
                        messages = current + CoachChatMessage(
                            id = modelMsgId,
                            isUser = false,
                            text = fullReply,
                            isStreaming = false,
                        ),
                        isLoading = false,
                    )
                } else {
                    _aiCoachState.value = _aiCoachState.value.copy(
                        isLoading = false,
                        errorMessage = "Gemini returned an empty response. Please try again.",
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("MainHubViewModel", "Gemini streaming timed out", e)
                _aiCoachState.value = _aiCoachState.value.copy(
                    isLoading = false,
                    errorMessage = "Request timed out. Please try again.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainHubViewModel", "Gemini streaming failed", e)
                _aiCoachState.value = _aiCoachState.value.copy(
                    isLoading = false,
                    errorMessage = e.localizedMessage ?: "Couldn't reach Gemini Coach.",
                )
            }
        }
    }

    fun generateTaskPlan(rawGoal: String) {
        val goal = rawGoal.trim()
        if (goal.isEmpty() || _aiCoachState.value.isPlanning) return

        val snap = currentSnapshot()
        val weather = (weatherState.value as? UiState.Success)?.data
        val contextBlock = DaygridAiCoach.buildContextSummary(snap, weather)

        _aiCoachState.value = _aiCoachState.value.copy(
            isPlanning = true,
            errorMessage = null,
        )

        viewModelScope.launch {
            try {
                val (summary, plans) = aiCoach.generateStructuredTaskPlan(goal, contextBlock)
                _aiCoachState.value = _aiCoachState.value.copy(
                    isPlanning = false,
                    planSummary = summary,
                    suggestedTasks = plans,
                )
            } catch (e: TimeoutCancellationException) {
                Log.e("MainHubViewModel", "Gemini task plan timed out", e)
                _aiCoachState.value = _aiCoachState.value.copy(
                    isPlanning = false,
                    errorMessage = "Task planning timed out. Please try again.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainHubViewModel", "Gemini task plan failed", e)
                _aiCoachState.value = _aiCoachState.value.copy(
                    isPlanning = false,
                    errorMessage = e.localizedMessage ?: "Couldn't generate task plan.",
                )
            }
        }
    }

    fun acceptSuggestedTask(plan: SuggestedTaskPlan) {
        val snap = currentSnapshot()
        val today = DateUtils.todayEpochDay()
        val matchedSubjectId = plan.subjectName?.let { name ->
            snap.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
        }
        val task = TaskItem(
            title = plan.title,
            notes = plan.notes,
            priority = plan.priority.name,
            durationMin = plan.durationMin.toLong(),
            dueEpochDay = plan.dueOffsetDays?.let { today + it.toLong() },
            subjectId = matchedSubjectId,
            autoSchedule = true,
        )
        _aiCoachState.value = _aiCoachState.value.copy(
            suggestedTasks = _aiCoachState.value.suggestedTasks.filterNot { it == plan },
        )
        saveTask(task, isNew = true)
    }

    fun acceptAllSuggestedTasks() {
        val pending = _aiCoachState.value.suggestedTasks
        if (pending.isEmpty()) return
        val snap = currentSnapshot()
        val today = DateUtils.todayEpochDay()
        _aiCoachState.value = _aiCoachState.value.copy(suggestedTasks = emptyList())

        viewModelScope.launch {
            val virtualTasks = snap.tasks.toMutableList()
            var booked = 0
            for (plan in pending) {
                val matchedSubjectId = plan.subjectName?.let { name ->
                    snap.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                }
                val due = plan.dueOffsetDays?.let { today + it.toLong() }
                val slot = AutoSchedulerEngine.findBestSlot(
                    durationMin = plan.durationMin,
                    priority = plan.priority,
                    dueEpochDay = due,
                    events = snap.events,
                    classSlots = snap.classSlots,
                    existingTasks = virtualTasks,
                    settings = snap.settings,
                )
                val task = TaskItem(
                    title = plan.title,
                    notes = plan.notes,
                    priority = plan.priority.name,
                    durationMin = plan.durationMin.toLong(),
                    dueEpochDay = due,
                    subjectId = matchedSubjectId,
                    autoSchedule = true,
                    scheduledDateEpochDay = slot?.dateEpochDay,
                    scheduledStartMin = slot?.startMin?.toLong(),
                )
                val res = repository.addTask(task)
                if (res.isSuccess) {
                    booked++
                    if (slot != null) {
                        virtualTasks.add(task.copy(id = res.getOrDefault("")))
                    }
                }
            }
            showMessage("Added & auto-scheduled $booked task(s)")
        }
    }

    fun clearCoachSession() {
        aiChatHistory.clear()
        _aiCoachState.value = AiCoachUiState()
    }

    // --- Smart Natural-Language / Voice Calendar Entry (Gemini) ---

    fun smartScheduleFromSentence(rawSentence: String) {
        val sentence = rawSentence.trim()
        if (sentence.isEmpty() || _isParsingSmartSchedule.value) return
        val snap = currentSnapshot()
        val weather = (weatherState.value as? UiState.Success)?.data
        val contextBlock = DaygridAiCoach.buildContextSummary(snap, weather)
        val today = DateUtils.todayEpochDay()

        _isParsingSmartSchedule.value = true
        viewModelScope.launch {
            try {
                val parsed = aiCoach.parseNaturalSchedule(sentence, contextBlock)
                var addedEvents = 0
                var addedTasks = 0

                for (block in parsed.events) {
                    val matchedSubject = block.subjectName?.let { name ->
                        snap.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    }
                    val event = CalendarEvent(
                        title = block.title,
                        location = block.location,
                        dateEpochDay = today + block.dayOffset.toLong(),
                        startMin = block.startMin.toLong(),
                        endMin = block.endMin.toLong(),
                        eventType = block.eventType.name,
                        subjectId = matchedSubject?.id,
                        colorIndex = matchedSubject?.colorIndex ?: 0L,
                    )
                    if (repository.addEvent(event).isSuccess) {
                        addedEvents++
                    }
                }

                val virtualTasks = snap.tasks.toMutableList()
                for (plan in parsed.tasks) {
                    val matchedSubject = plan.subjectName?.let { name ->
                        snap.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    }
                    val due = plan.dueOffsetDays?.let { today + it.toLong() }
                    val slot = AutoSchedulerEngine.findBestSlot(
                        durationMin = plan.durationMin,
                        priority = plan.priority,
                        dueEpochDay = due,
                        events = snap.events,
                        classSlots = snap.classSlots,
                        existingTasks = virtualTasks,
                        settings = snap.settings,
                    )
                    val task = TaskItem(
                        title = plan.title,
                        priority = plan.priority.name,
                        durationMin = plan.durationMin.toLong(),
                        dueEpochDay = due,
                        subjectId = matchedSubject?.id,
                        autoSchedule = true,
                        scheduledDateEpochDay = slot?.dateEpochDay,
                        scheduledStartMin = slot?.startMin?.toLong(),
                    )
                    val res = repository.addTask(task)
                    if (res.isSuccess) {
                        addedTasks++
                        if (slot != null) virtualTasks.add(task.copy(id = res.getOrDefault("")))
                    }
                }

                val summaryMsg = when {
                    addedEvents > 0 && addedTasks > 0 ->
                        "Added $addedEvents event(s) & $addedTasks task(s) to calendar"
                    addedEvents > 0 ->
                        "Added $addedEvents block(s) to calendar"
                    addedTasks > 0 ->
                        "Auto-scheduled $addedTasks task(s)"
                    else -> parsed.summary.ifBlank { "No calendar blocks detected in sentence." }
                }
                showMessage(summaryMsg)
            } catch (e: TimeoutCancellationException) {
                Log.e("MainHubViewModel", "Smart schedule timed out", e)
                showMessage("Gemini scheduling timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainHubViewModel", "Smart schedule failed", e)
                showMessage(e.localizedMessage ?: "Couldn't parse schedule sentence.")
            } finally {
                _isParsingSmartSchedule.value = false
            }
        }
    }

    // --- Local Room Nutrition + Open Food Facts + Gemini Goal Calculator ---

    private suspend fun syncTodayCaloriesToFirestore(overrideGoalKcal: Int? = null) {
        val total = nutritionRepository.getCaloriesSumForDay(todayDayForNutrition)
        val current = settings.value
        val goal = (overrideGoalKcal ?: nutritionState.value.goals.caloriesKcal.toInt())
            .coerceIn(500, 15000)
            .toLong()
        repository.saveSettings(
            current.copy(
                dailyCaloriesConsumed = total.toLong(),
                dailyCaloriesGoal = goal,
                caloriesDateEpochDay = todayDayForNutrition,
            ),
        )
    }

    fun lookupBarcode(code: String) {
        viewModelScope.launch {
            _nutritionTransient.value = _nutritionTransient.value.copy(
                isLookingUpFood = true,
                foodError = null,
            )
            offClient.lookupBarcode(code)
                .onSuccess { product ->
                    _nutritionTransient.value = _nutritionTransient.value.copy(
                        scannedProduct = product,
                        isLookingUpFood = false,
                        foodError = null,
                    )
                }
                .onFailure { err ->
                    _nutritionTransient.value = _nutritionTransient.value.copy(
                        isLookingUpFood = false,
                        foodError = err.message ?: "Barcode lookup failed.",
                    )
                }
        }
    }

    fun searchFood(query: String) {
        viewModelScope.launch {
            _nutritionTransient.value = _nutritionTransient.value.copy(
                isLookingUpFood = true,
                foodError = null,
                scannedProduct = null,
            )
            offClient.searchProducts(query)
                .onSuccess { list ->
                    _nutritionTransient.value = _nutritionTransient.value.copy(
                        searchResults = list,
                        isLookingUpFood = false,
                        foodError = if (list.isEmpty()) "No matching products found on Open Food Facts." else null,
                    )
                }
                .onFailure { err ->
                    _nutritionTransient.value = _nutritionTransient.value.copy(
                        isLookingUpFood = false,
                        foodError = err.message ?: "Food search failed.",
                    )
                }
        }
    }

    fun selectOffProduct(product: OffFoodProduct?) {
        _nutritionTransient.value = _nutritionTransient.value.copy(
            scannedProduct = product,
            foodError = null,
        )
    }

    fun logOffProduct(product: OffFoodProduct, servingGrams: Double, saveAsDefaultBreakfast: Boolean) {
        viewModelScope.launch {
            val meal = product.toMealLog(userId = "", epochDay = todayDayForNutrition, servingGrams = servingGrams)
            nutritionRepository.logMeal(meal)
            if (saveAsDefaultBreakfast) {
                nutritionRepository.savePreset(
                    product.toPreset(userId = "", servingGrams = servingGrams, isDefaultBreakfast = true),
                )
            }
            _nutritionTransient.value = _nutritionTransient.value.copy(scannedProduct = null, searchResults = emptyList())
            syncTodayCaloriesToFirestore()
            showMessage(
                if (saveAsDefaultBreakfast) "Logged & saved as Standard-Frühstück"
                else "Logged ${product.name} (${meal.caloriesKcal.toInt()} kcal)",
            )
        }
    }

    fun logManualMeal(
        name: String,
        kcal: Double,
        protein: Double,
        carbs: Double,
        fat: Double,
        fiber: Double,
        sugar: Double,
        saveAsDefaultBreakfast: Boolean,
    ) {
        viewModelScope.launch {
            val meal = MealLogEntity(
                userId = "",
                dateEpochDay = todayDayForNutrition,
                name = name.trim().take(100),
                servingGrams = 100.0,
                caloriesKcal = kcal.coerceIn(0.0, 10000.0),
                proteinG = protein.coerceIn(0.0, 500.0),
                carbsG = carbs.coerceIn(0.0, 1000.0),
                fatG = fat.coerceIn(0.0, 500.0),
                fiberG = fiber.coerceIn(0.0, 200.0),
                sugarG = sugar.coerceIn(0.0, 500.0),
            )
            nutritionRepository.logMeal(meal)
            if (saveAsDefaultBreakfast) {
                nutritionRepository.savePreset(
                    MealPresetEntity(
                        userId = "",
                        name = meal.name,
                        servingGrams = 100.0,
                        isDefaultBreakfast = true,
                        caloriesKcal = meal.caloriesKcal,
                        proteinG = meal.proteinG,
                        carbsG = meal.carbsG,
                        fatG = meal.fatG,
                        fiberG = meal.fiberG,
                        sugarG = meal.sugarG,
                    ),
                )
            }
            syncTodayCaloriesToFirestore()
            showMessage(
                if (saveAsDefaultBreakfast) "Logged & saved as Standard-Frühstück"
                else "Logged ${meal.name} (${meal.caloriesKcal.toInt()} kcal)",
            )
        }
    }

    fun logPresetMeal(preset: MealPresetEntity) {
        viewModelScope.launch {
            nutritionRepository.logPreset(preset, todayDayForNutrition)
            syncTodayCaloriesToFirestore()
            showMessage("+ ${preset.name} (${preset.caloriesKcal.toInt()} kcal)")
        }
    }

    fun saveMealAsDefaultBreakfast(meal: MealLogEntity) {
        viewModelScope.launch {
            nutritionRepository.savePreset(
                MealPresetEntity(
                    userId = "",
                    name = meal.name,
                    brand = meal.brand,
                    barcode = meal.barcode,
                    servingGrams = meal.servingGrams,
                    isDefaultBreakfast = true,
                    caloriesKcal = meal.caloriesKcal,
                    proteinG = meal.proteinG,
                    carbsG = meal.carbsG,
                    fatG = meal.fatG,
                    saturatedFatG = meal.saturatedFatG,
                    fiberG = meal.fiberG,
                    sugarG = meal.sugarG,
                    sodiumMg = meal.sodiumMg,
                    vitaminAMcg = meal.vitaminAMcg,
                    vitaminCMg = meal.vitaminCMg,
                    vitaminDMcg = meal.vitaminDMcg,
                    vitaminEMg = meal.vitaminEMg,
                    vitaminB12Mcg = meal.vitaminB12Mcg,
                    calciumMg = meal.calciumMg,
                    ironMg = meal.ironMg,
                    potassiumMg = meal.potassiumMg,
                    magnesiumMg = meal.magnesiumMg,
                ),
            )
            showMessage("Saved \"${meal.name}\" as Standard-Frühstück")
        }
    }

    fun deleteMeal(mealId: Long) {
        viewModelScope.launch {
            nutritionRepository.deleteMeal(mealId)
            syncTodayCaloriesToFirestore()
        }
    }

    fun deletePreset(presetId: Long) {
        viewModelScope.launch {
            nutritionRepository.deletePreset(presetId)
        }
    }

    fun calculateNutritionGoalsWithGemini(profile: NutritionProfileInput) {
        if (_nutritionTransient.value.isCalculatingGoals) return
        _nutritionTransient.value = _nutritionTransient.value.copy(
            isCalculatingGoals = true,
            goalError = null,
        )
        viewModelScope.launch {
            try {
                val res = aiCoach.calculateNutritionGoals(profile)
                val entity = NutritionGoalsEntity(
                    userId = "",
                    ageYears = profile.ageYears,
                    heightCm = profile.heightCm,
                    weightKg = profile.weightKg,
                    sex = profile.sex,
                    activityLevel = profile.activityLevel,
                    goalMode = profile.goalMode,
                    caloriesKcal = res.caloriesKcal,
                    proteinG = res.proteinG,
                    carbsG = res.carbsG,
                    fatG = res.fatG,
                    fiberG = res.fiberG,
                    sugarMaxG = res.sugarMaxG,
                    sodiumMaxMg = res.sodiumMaxMg,
                    vitaminAMcg = res.vitaminAMcg,
                    vitaminCMg = res.vitaminCMg,
                    vitaminDMcg = res.vitaminDMcg,
                    vitaminEMg = res.vitaminEMg,
                    vitaminB12Mcg = res.vitaminB12Mcg,
                    calciumMg = res.calciumMg,
                    ironMg = res.ironMg,
                    potassiumMg = res.potassiumMg,
                    magnesiumMg = res.magnesiumMg,
                    aiReasoning = res.reasoning,
                )
                nutritionRepository.saveGoals(entity)
                syncTodayCaloriesToFirestore(overrideGoalKcal = res.caloriesKcal.toInt())
                _nutritionTransient.value = _nutritionTransient.value.copy(isCalculatingGoals = false)
                showMessage("Gemini target set: ${res.caloriesKcal.toInt()} kcal / day")
            } catch (e: TimeoutCancellationException) {
                Log.e("MainHubViewModel", "Gemini nutrition goal timed out", e)
                _nutritionTransient.value = _nutritionTransient.value.copy(
                    isCalculatingGoals = false,
                    goalError = "Gemini goal calculation timed out. Please try again.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainHubViewModel", "Gemini nutrition goal failed", e)
                _nutritionTransient.value = _nutritionTransient.value.copy(
                    isCalculatingGoals = false,
                    goalError = e.localizedMessage ?: "Couldn't calculate nutrition goals.",
                )
            }
        }
    }
}
