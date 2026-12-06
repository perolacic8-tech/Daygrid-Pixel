package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.DateUtils
import com.example.data.model.EventType
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineBlock
import com.example.data.model.UiState
import com.example.data.weather.WeatherMood
import com.example.data.weather.WeatherSnapshot
import com.example.domain.GradeCalculator
import com.example.ui.HubSnapshot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor

@Composable
fun TodayScreen(
    snapshot: HubSnapshot,
    userFirstName: String?,
    weatherState: UiState<WeatherSnapshot>,
    onOpenSettings: () -> Unit,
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
    val nowMin = DateUtils.nowMinuteOfDay()
    val todayBlocks = snapshot.timelineForDay(today)
    val nextBlock = todayBlocks.firstOrNull { block ->
        val notDone = (block as? TimelineBlock.TaskBlock)?.task?.completed != true
        notDone && block.endMin > nowMin
    }

    val todayTasks = snapshot.tasks.filter {
        it.scheduledDateEpochDay == today || it.dueEpochDay == today
    }
    val completedToday = todayTasks.count { it.completed }
    val totalToday = todayTasks.size
    val needsSlotCount = snapshot.tasks.count { !it.completed && it.autoSchedule && !it.hasScheduledSlot }

    val belowTargetSubjects = snapshot.subjectSummaries.filter { it.belowTarget }
    val upcomingExams = snapshot.events
        .filter { it.typeEnum == EventType.EXAM && it.dateEpochDay >= today }
        .sortedWith(compareBy({ it.dateEpochDay }, { it.startMin }))
        .take(3)

    val isDark = when (snapshot.settings.themeEnum) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Greeting Header
        item {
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

        // Live Weather Card (Open-Meteo)
        item {
            LiveWeatherCard(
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

        // At-a-Glance Bento Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Up Next / Countdown card
                Surface(
                    modifier = Modifier
                        .weight(1.3f)
                        .height(114.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onOpenCalendar() }
                        .testTag("glance_next_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "UP NEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (nextBlock != null) {
                            Column {
                                Text(
                                    text = nextBlock.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val delta = nextBlock.startMin - nowMin
                                val sub = when {
                                    delta <= 0 -> "Now · ends ${DateUtils.formatMinutes(nextBlock.endMin)}"
                                    delta < 60 -> "In ${delta}m · ${DateUtils.formatMinutes(nextBlock.startMin)}"
                                    else -> "At ${DateUtils.formatMinutes(nextBlock.startMin)}"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    text = "All clear",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "No more blocks today",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Task Focus Ring
                Surface(
                    modifier = Modifier
                        .weight(0.85f)
                        .height(114.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onOpenTasks() }
                        .testTag("glance_tasks_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    val progressTarget = if (totalToday == 0) 0f else completedToday.toFloat() / totalToday.toFloat()
                    val animatedProgress by animateFloatAsState(
                        targetValue = progressTarget,
                        animationSpec = spring(stiffness = 280f),
                        label = "task_ring",
                    )
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    val ringColor = MaterialTheme.colorScheme.primary

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(trackColor, 0f, 360f, false, style = stroke)
                                drawArc(ringColor, -90f, animatedProgress * 360f, false, style = stroke)
                            }
                            Text(
                                text = "$completedToday/$totalToday",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tasks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Grade Average Pill
                Surface(
                    modifier = Modifier
                        .weight(0.85f)
                        .height(114.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onOpenGrades() }
                        .testTag("glance_grades_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = GradeCalculator.formatScore(
                                snapshot.overallAverage,
                                snapshot.settings.scaleEnum,
                            ).replace(" pts", ""),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                        Text(
                            text = "Avg",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }

        // Needs-slot callout if any auto-scheduled task overflowed
        if (needsSlotCount > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenTasks() },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "$needsSlotCount task(s) need an open calendar slot. Tap to adjust or re-optimize.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Today's Timeline Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Today's flow",
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = onOpenCalendar) {
                    Text("Full calendar")
                }
            }
        }

        if (todayBlocks.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "Your day is wide open",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Add a task and Daygrid will automatically book the best open time slot for you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(
                            onClick = onQuickAddTask,
                            modifier = Modifier.testTag("empty_today_add_task"),
                        ) {
                            Text("Auto-schedule a task")
                        }
                    }
                }
            }
        } else {
            items(todayBlocks.take(6)) { block ->
                TodayBlockRow(
                    block = block,
                    isDark = isDark,
                    onToggleTask = onToggleTask,
                    onClickBlock = onOpenCalendar,
                )
            }
        }

        // Academic Pulse (Exams & Below-Target Subjects)
        if (upcomingExams.isNotEmpty() || belowTargetSubjects.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Academic pulse",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onOpenGrades) {
                        Text("Grades")
                    }
                }
            }

            items(belowTargetSubjects) { summary ->
                val palette = subjectPaletteFor(summary.subject.colorIndex.toInt())
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp, 40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accent),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.subject.name,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Current ${GradeCalculator.formatScore(summary.weightedAverage, snapshot.settings.scaleEnum)} · Target ${GradeCalculator.formatScore(summary.subject.targetGrade, snapshot.settings.scaleEnum)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AssistChip(
                            onClick = { onScheduleStudyForSubject(summary.subject) },
                            label = { Text("Study") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }

            items(upcomingExams) { exam ->
                val daysLeft = exam.dateEpochDay - today
                val badge = when (daysLeft) {
                    0L -> "Today"
                    1L -> "Tomorrow"
                    else -> "In ${daysLeft}d"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exam.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "${DateUtils.shortDateLabel(exam.dateEpochDay)} · ${DateUtils.formatTimeRange(exam.startMin.toInt(), exam.endMin.toInt())}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveWeatherCard(
    weatherState: UiState<WeatherSnapshot>,
    useFahrenheit: Boolean,
    onRefresh: () -> Unit,
    onPickCity: () -> Unit,
    onUseGps: () -> Unit,
) {
    val gradientColors = when ((weatherState as? UiState.Success)?.data?.mood) {
        WeatherMood.CLEAR -> listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        )
        WeatherMood.RAIN, WeatherMood.STORM -> listOf(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        else -> listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weather_card"),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 1.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(18.dp),
        ) {
            when (weatherState) {
                is UiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Fetching live weather…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                is UiState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Weather unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = weatherState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        FilledTonalButton(onClick = onRefresh) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
                is UiState.Success -> {
                    val w = weatherState.data
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onPickCity() }
                                    .testTag("weather_city_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = w.cityName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = onUseGps,
                                    modifier = Modifier.testTag("weather_gps_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = stringResource(R.string.cd_use_location),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("weather_refresh_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh_weather),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = weatherMoodIcon(w.mood),
                                    contentDescription = w.conditionLabel,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(46.dp),
                                )
                                Text(
                                    text = w.displayTemp(w.currentTempC, useFahrenheit),
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = w.conditionLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "H ${w.displayTemp(w.highTempC, useFahrenheit)} · L ${w.displayTemp(w.lowTempC, useFahrenheit)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                    Text(
                                        text = "${w.precipChance}% · ${w.windKmh.toInt()} km/h",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                            }
                        }

                        if (w.hourly.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(w.hourly) { pt ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                                        shape = RoundedCornerShape(16.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = pt.hourLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Icon(
                                                imageVector = weatherMoodIcon(pt.mood),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = w.displayTemp(pt.tempC, useFahrenheit),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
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
    }
}

private fun weatherMoodIcon(mood: WeatherMood): ImageVector = when (mood) {
    WeatherMood.CLEAR -> Icons.Rounded.WbSunny
    WeatherMood.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
    WeatherMood.CLOUDY, WeatherMood.FOG -> Icons.Outlined.Cloud
    WeatherMood.RAIN -> Icons.Rounded.Umbrella
    WeatherMood.SNOW -> Icons.Rounded.AcUnit
    WeatherMood.STORM -> Icons.Rounded.Thunderstorm
}

@Composable
private fun TodayBlockRow(
    block: TimelineBlock,
    isDark: Boolean,
    onToggleTask: (TaskItem) -> Unit,
    onClickBlock: () -> Unit,
) {
    val palette = subjectPaletteFor(block.colorIndex)
    val isDone = (block as? TimelineBlock.TaskBlock)?.task?.completed == true
    val container = when (block) {
        is TimelineBlock.ClassBlock -> if (isDark) palette.containerDark.copy(alpha = 0.55f) else palette.containerLight.copy(alpha = 0.65f)
        is TimelineBlock.EventBlock -> MaterialTheme.colorScheme.surfaceContainerLow
        is TimelineBlock.TaskBlock -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClickBlock() },
        shape = RoundedCornerShape(20.dp),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.width(54.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = DateUtils.formatMinutes(block.startMin),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = DateUtils.formatMinutes(block.endMin),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(4.dp, 34.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when (block) {
                    is TimelineBlock.ClassBlock -> listOfNotNull("Class", block.slot.room?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    is TimelineBlock.EventBlock -> listOfNotNull(block.event.typeEnum.label, block.event.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    is TimelineBlock.TaskBlock -> buildString {
                        append(if (block.task.autoSchedule) "Auto-scheduled" else "Task")
                        append(" · ")
                        append(block.task.priorityEnum.label)
                        block.subject?.let { append(" · ${it.name}") }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (block is TimelineBlock.TaskBlock) {
                IconButton(onClick = { onToggleTask(block.task) }) {
                    Icon(
                        imageVector = if (block.task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (block.task.completed) "Mark incomplete" else "Mark complete",
                        tint = if (block.task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
