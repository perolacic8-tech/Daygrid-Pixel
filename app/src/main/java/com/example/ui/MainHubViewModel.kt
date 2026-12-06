package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.HubRepository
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
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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

    init {
        viewModelScope.launch {
            settings
                .map { Triple(it.weatherCity, it.weatherLat, it.weatherLon) }
                .distinctUntilChanged()
                .collect { (city, lat, lon) ->
                    loadWeather(city, lat, lon)
                }
        }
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

    // --- Settings Actions ---

    fun saveSettings(updated: UserSettings) {
        viewModelScope.launch {
            repository.saveSettings(updated)
                .onSuccess { showMessage("Preferences saved") }
                .onFailure { showMessage("Couldn't save preferences.") }
        }
    }
}
