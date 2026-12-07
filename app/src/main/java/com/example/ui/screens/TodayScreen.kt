package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.feeds.LiveFeedsSnapshot
import com.example.data.model.DateUtils
import com.example.data.model.EventType
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineBlock
import com.example.data.model.UiState
import com.example.data.weather.WeatherSnapshot
import com.example.ui.HubSnapshot
import com.example.ui.components.FeedTab
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor

@Composable
fun TodayScreen(
    snapshot: HubSnapshot,
    userFirstName: String?,
    weatherState: UiState<WeatherSnapshot>,
    feedsState: LiveFeedsSnapshot,
    isLoadingFeeds: Boolean,
    liveConsumedCalories: Int,
    liveCalorieGoal: Int,
    isParsingSmartSchedule: Boolean,
    onSmartScheduleSentence: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAiCoach: () -> Unit,
    onOpenCalories: () -> Unit,
    onOpenFeeds: (FeedTab) -> Unit,
    onRefreshFeeds: () -> Unit,
    onRefreshWeather: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onUseLocation: () -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenGrades: () -> Unit,
    onScheduleStudyForSubject: (Subject) -> Unit,
    onQuickAddTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onUseLocation()
    }

    val today = DateUtils.todayEpochDay()
    val todayBlocks = remember(snapshot, today) { snapshot.timelineForDay(today) }

    // Cleanly separate calendar events/classes from the next 3 due tasks
    val todayScheduleEvents = remember(todayBlocks) {
        todayBlocks.filter { it !is TimelineBlock.TaskBlock }
    }
    val nextThreeDueTasks = remember(snapshot.tasks) {
        snapshot.tasks
            .filter { !it.completed }
            .sortedWith(
                compareBy<TaskItem>(
                    { it.dueEpochDay ?: Long.MAX_VALUE },
                    { it.scheduledDateEpochDay ?: Long.MAX_VALUE },
                    { -it.priorityEnum.weight },
                    { it.title.lowercase() },
                ),
            )
            .take(3)
    }

    val totalOpenTasks = remember(snapshot.tasks) { snapshot.tasks.count { !it.completed } }
    val needsSlotCount = remember(snapshot.tasks) {
        snapshot.tasks.count { !it.completed && it.autoSchedule && !it.hasScheduledSlot }
    }
    val gradedSubjectsCount = remember(snapshot.subjectSummaries) {
        snapshot.subjectSummaries.count { it.weightedAverage != null }
    }
    val upcomingExams = remember(snapshot.events, today) {
        snapshot.events
            .filter { it.typeEnum == EventType.EXAM && it.dateEpochDay >= today }
            .sortedWith(compareBy({ it.dateEpochDay }, { it.startMin }))
            .take(3)
    }

    val consumedCalories = liveConsumedCalories
    val calorieGoal = liveCalorieGoal

    val isDark = when (snapshot.settings.themeEnum) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useTwoColumnBento = maxWidth >= 520.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. De-cluttered Greeting + Date Header + Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DateUtils.fullDateLabel(today).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(2.dp))
                            val greeting = DateUtils.greetingForHour()
                            val title = if (!userFirstName.isNullOrBlank()) "$greeting, $userFirstName" else greeting
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                            ) {
                                IconButton(
                                    onClick = onOpenAiCoach,
                                    modifier = Modifier.testTag("ai_coach_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = stringResource(R.string.cd_ai_coach),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = CircleShape,
                            ) {
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("settings_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = stringResource(R.string.cd_settings),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    // Compact live weather directly integrated under greeting + date
                    CompactWeatherStrip(
                        weatherState = weatherState,
                        useFahrenheit = snapshot.settings.useFahrenheit,
                        onRefresh = onRefreshWeather,
                        onPickCity = onOpenCityPicker,
                        onUseGps = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onUseLocation()
                            } else {
                                locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        },
                    )
                }
            }

            // 2. Slim, swipeable News & NBA Mini-Tile
            item {
                SwipeableNewsNbaStrip(
                    feedsState = feedsState,
                    isLoading = isLoadingFeeds,
                    onOpenFeeds = onOpenFeeds,
                    onRefreshFeeds = onRefreshFeeds,
                )
            }

            // 3. Equal-height Calories & Grades Avg. Combo Bar
            item {
                CaloriesAndGradesComboBar(
                    consumedCalories = consumedCalories,
                    calorieGoal = calorieGoal,
                    overallAverage = snapshot.overallAverage,
                    gradedSubjectsCount = gradedSubjectsCount,
                    scale = snapshot.settings.scaleEnum,
                    onOpenCalories = onOpenCalories,
                    onOpenGrades = onOpenGrades,
                )
            }

            // 3b. Gemini Voice & Text Smart Schedule Bar
            item {
                SmartScheduleInputBar(
                    isLoading = isParsingSmartSchedule,
                    onSubmitSentence = onSmartScheduleSentence,
                )
            }

            // Optional auto-scheduler overflow banner
            if (needsSlotCount > 0) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpenTasks() },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "$needsSlotCount task(s) need an open calendar slot. Tap to re-optimize.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // 4. Cleanly separated Today's Events + Next 3 Due Tasks & Academic Pulse (Top 3 highest/lowest)
            if (useTwoColumnBento) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1.18f),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            TodayAgendaCard(
                                events = todayScheduleEvents,
                                isDark = isDark,
                                onOpenCalendar = onOpenCalendar,
                            )
                            NextDueTasksCard(
                                tasks = nextThreeDueTasks,
                                totalOpenTasks = totalOpenTasks,
                                snapshot = snapshot,
                                today = today,
                                onToggleTask = onToggleTask,
                                onOpenTasks = onOpenTasks,
                                onQuickAddTask = onQuickAddTask,
                            )
                        }
                        AcademicPulseCard(
                            summaries = snapshot.subjectSummaries,
                            upcomingExams = upcomingExams,
                            scale = snapshot.settings.scaleEnum,
                            todayEpochDay = today,
                            onOpenGrades = onOpenGrades,
                            onScheduleStudyForSubject = onScheduleStudyForSubject,
                            modifier = Modifier.weight(0.82f),
                        )
                    }
                }
            } else {
                item {
                    TodayAgendaCard(
                        events = todayScheduleEvents,
                        isDark = isDark,
                        onOpenCalendar = onOpenCalendar,
                    )
                }
                item {
                    NextDueTasksCard(
                        tasks = nextThreeDueTasks,
                        totalOpenTasks = totalOpenTasks,
                        snapshot = snapshot,
                        today = today,
                        onToggleTask = onToggleTask,
                        onOpenTasks = onOpenTasks,
                        onQuickAddTask = onQuickAddTask,
                    )
                }
                item {
                    AcademicPulseCard(
                        summaries = snapshot.subjectSummaries,
                        upcomingExams = upcomingExams,
                        scale = snapshot.settings.scaleEnum,
                        todayEpochDay = today,
                        onOpenGrades = onOpenGrades,
                        onScheduleStudyForSubject = onScheduleStudyForSubject,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayAgendaCard(
    events: List<TimelineBlock>,
    isDark: Boolean,
    onOpenCalendar: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_events_card"),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = "Today's events",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                TextButton(
                    onClick = onOpenCalendar,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("open_full_calendar_button"),
                ) {
                    Text("Full calendar")
                }
            }

            if (events.isEmpty()) {
                Text(
                    text = "No classes or events scheduled today.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    events.take(5).forEach { block ->
                        CompactEventRow(
                            block = block,
                            isDark = isDark,
                            onClick = onOpenCalendar,
                        )
                    }
                    if (events.size > 5) {
                        Text(
                            text = "+${events.size - 5} more in Calendar tab",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenCalendar() }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactEventRow(
    block: TimelineBlock,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val palette = subjectPaletteFor(block.colorIndex)
    val rowBg = when (block) {
        is TimelineBlock.ClassBlock -> if (isDark) palette.containerDark.copy(alpha = 0.45f) else palette.containerLight.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = rowBg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.width(48.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = DateUtils.formatMinutes(block.startMin),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(
                    text = DateUtils.formatMinutes(block.endMin),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(3.5.dp, 28.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when (block) {
                    is TimelineBlock.ClassBlock -> listOfNotNull("Class", block.slot.room?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    is TimelineBlock.EventBlock -> listOfNotNull(block.event.typeEnum.label, block.event.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    is TimelineBlock.TaskBlock -> "Task"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NextDueTasksCard(
    tasks: List<TaskItem>,
    totalOpenTasks: Int,
    snapshot: HubSnapshot,
    today: Long,
    onToggleTask: (TaskItem) -> Unit,
    onOpenTasks: () -> Unit,
    onQuickAddTask: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("next_tasks_card"),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = "Next 3 due tasks",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                TextButton(
                    onClick = onOpenTasks,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("open_all_tasks_button"),
                ) {
                    Text(if (totalOpenTasks > 3) "All ($totalOpenTasks)" else "All tasks")
                }
            }

            if (tasks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "You're all caught up. Add a task and Daygrid will auto-book the best open slot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onQuickAddTask,
                        modifier = Modifier.testTag("empty_today_add_task"),
                    ) {
                        Text("Auto-schedule a task")
                    }
                }
            } else {
                tasks.forEachIndexed { idx, task ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                    val subj = snapshot.subjectById(task.subjectId)
                    val dueText = task.dueEpochDay?.let { DateUtils.relativeDayLabel(it, today) }
                    val slotText = if (task.hasScheduledSlot) {
                        "${DateUtils.relativeDayLabel(task.scheduledDateEpochDay!!, today)} ${DateUtils.formatMinutes(task.scheduledStartMin!!.toInt())}"
                    } else {
                        null
                    }
                    val meta = listOfNotNull(
                        dueText?.let { "Due $it" },
                        slotText,
                        task.priorityEnum.label,
                        subj?.name,
                    ).joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenTasks() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { onToggleTask(task) },
                            modifier = Modifier.testTag("today_task_toggle_${task.id}"),
                        ) {
                            Icon(
                                imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (task.completed) "Mark incomplete" else "Mark complete",
                                tint = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = DateUtils.formatDuration(task.durationMin.toInt()),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartScheduleInputBar(
    isLoading: Boolean,
    onSubmitSentence: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                input = spoken
                onSubmitSentence(spoken)
                input = ""
            }
        }
    }

    val submit = {
        val text = input.trim()
        if (text.isNotEmpty() && !isLoading) {
            onSubmitSentence(text)
            input = ""
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_schedule_bar"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 10.dp).size(18.dp),
            )
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= 220) input = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.smart_schedule_hint),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("smart_schedule_input"),
            )
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else if (input.isNotBlank()) {
                IconButton(
                    onClick = submit,
                    modifier = Modifier.testTag("smart_schedule_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_prompt),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "e.g. Morgen 16 Uhr Gym, danach 45 Min Mathe lernen")
                        }
                        runCatching { speechLauncher.launch(intent) }
                    },
                    modifier = Modifier.testTag("smart_schedule_mic_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_voice_schedule),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
