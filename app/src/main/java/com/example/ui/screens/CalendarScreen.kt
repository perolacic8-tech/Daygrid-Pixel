package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CalendarEvent
import com.example.data.model.DateUtils
import com.example.data.model.EventType
import com.example.data.model.TaskItem
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineBlock
import com.example.ui.HubSnapshot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor

private const val START_HOUR = 6
private const val END_HOUR = 23
private val HOUR_HEIGHT = 68.dp

@Composable
fun CalendarScreen(
    snapshot: HubSnapshot,
    onReoptimize: () -> Unit,
    onToggleTaskCompleted: (TaskItem) -> Unit,
    onToggleTaskPinned: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onEditEvent: (CalendarEvent) -> Unit,
    onQuickAddForDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = DateUtils.todayEpochDay()
    var selectedDay by remember { mutableLongStateOf(today) }
    val weekStart = remember(selectedDay) { DateUtils.mondayOfWeek(selectedDay) }
    val weekDays = remember(weekStart) { (0L..6L).map { weekStart + it } }
    val dayBlocks = remember(snapshot, selectedDay) { snapshot.timelineForDay(selectedDay) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    val isDark = when (snapshot.settings.themeEnum) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    LaunchedEffect(Unit) {
        val targetHour = (snapshot.settings.workDayStartMin.toInt() / 60 - START_HOUR).coerceAtLeast(0)
        val px = with(density) { (HOUR_HEIGHT * targetHour).roundToPx() }
        scrollState.scrollTo(px)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp),
    ) {
        // Top Header + Re-optimize Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "WEEK ${snapshot.settings.weekParityMode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = DateUtils.monthYearLabel(selectedDay),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            FilledTonalButton(
                onClick = onReoptimize,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("reoptimize_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_reoptimize))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Week navigation row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { selectedDay -= 7L }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_previous_week),
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                weekDays.forEach { day ->
                    val isSelected = day == selectedDay
                    val isToday = day == today
                    val blocksForDot = snapshot.timelineForDay(day)
                    val hasExam = blocksForDot.any { (it as? TimelineBlock.EventBlock)?.event?.typeEnum == EventType.EXAM }
                    val hasTask = blocksForDot.any { it is TimelineBlock.TaskBlock }
                    val hasOther = blocksForDot.any { it is TimelineBlock.ClassBlock || it is TimelineBlock.EventBlock }

                    val bgColor = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val contentColor = when {
                        isSelected -> MaterialTheme.colorScheme.onPrimary
                        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }

                    Column(
                        modifier = Modifier
                            .width(42.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(bgColor)
                            .clickable { selectedDay = day }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = DateUtils.shortDayName(day).take(2),
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = if (isSelected) 0.9f else 0.7f),
                        )
                        Text(
                            text = DateUtils.dayOfMonth(day).toString(),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = contentColor,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.height(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasExam) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSelected) contentColor else MaterialTheme.colorScheme.tertiary))
                            }
                            if (hasTask) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSelected) contentColor else MaterialTheme.colorScheme.primary))
                            }
                            if (hasOther && !hasExam) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSelected) contentColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline))
                            }
                        }
                    }
                }
            }
            IconButton(onClick = { selectedDay += 7L }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_week),
                )
            }
        }

        // Selected day subheader + quick jump to today
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${DateUtils.relativeDayLabel(selectedDay, today)} · ${dayBlocks.size} block(s)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (selectedDay != today) {
                    TextButton(onClick = { selectedDay = today }) {
                        Text("Today")
                    }
                }
                TextButton(onClick = { onQuickAddForDay(selectedDay) }) {
                    Text("+ Add")
                }
            }
        }

        // Scrollable Hourly Timeline Canvas
        val totalHours = END_HOUR - START_HOUR
        val totalHeight = HOUR_HEIGHT * totalHours
        val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        val activeWindowBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.04f)
        val nowColor = MaterialTheme.colorScheme.tertiary
        val nowMin = DateUtils.nowMinuteOfDay()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 12.dp, end = 16.dp, bottom = 104.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight),
            ) {
                // Background grid lines, active auto-schedule window shading, and now-indicator
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftGutter = 52.dp.toPx()
                    val hourPx = HOUR_HEIGHT.toPx()

                    // Active scheduling window shading
                    val wStartH = ((snapshot.settings.workDayStartMin.toFloat() / 60f) - START_HOUR).coerceIn(0f, totalHours.toFloat())
                    val wEndH = ((snapshot.settings.workDayEndMin.toFloat() / 60f) - START_HOUR).coerceIn(wStartH, totalHours.toFloat())
                    drawRect(
                        color = activeWindowBg,
                        topLeft = Offset(leftGutter, wStartH * hourPx),
                        size = androidx.compose.ui.geometry.Size(size.width - leftGutter, (wEndH - wStartH) * hourPx),
                    )

                    for (h in 0..totalHours) {
                        val y = h * hourPx
                        drawLine(
                            color = lineColor,
                            start = Offset(leftGutter, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    if (selectedDay == today) {
                        val nowH = (nowMin / 60f) - START_HOUR
                        if (nowH in 0f..totalHours.toFloat()) {
                            val y = nowH * hourPx
                            drawCircle(color = nowColor, radius = 4.5.dp.toPx(), center = Offset(leftGutter, y))
                            drawLine(
                                color = nowColor,
                                start = Offset(leftGutter, y),
                                end = Offset(size.width, y),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }
                }

                // Hour labels
                for (h in START_HOUR until END_HOUR) {
                    val yOffset = HOUR_HEIGHT * (h - START_HOUR)
                    Text(
                        text = String.format("%02d:00", h),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .offset(x = 2.dp, y = yOffset - 7.dp)
                            .width(44.dp),
                    )
                }

                // Positioned Timeline Blocks
                dayBlocks.forEach { block ->
                    val clampedStart = block.startMin.coerceIn(START_HOUR * 60, END_HOUR * 60 - 15)
                    val clampedEnd = block.endMin.coerceIn(clampedStart + 20, END_HOUR * 60)
                    val topDp = HOUR_HEIGHT * ((clampedStart - START_HOUR * 60) / 60f)
                    val heightDp = (HOUR_HEIGHT * ((clampedEnd - clampedStart) / 60f)).coerceAtLeast(42.dp)

                    TimelineBlockCard(
                        block = block,
                        isDark = isDark,
                        onToggleTaskCompleted = onToggleTaskCompleted,
                        onToggleTaskPinned = onToggleTaskPinned,
                        onEditTask = onEditTask,
                        onEditEvent = onEditEvent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 58.dp, end = 4.dp)
                            .offset(y = topDp)
                            .height(heightDp - 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineBlockCard(
    block: TimelineBlock,
    isDark: Boolean,
    onToggleTaskCompleted: (TaskItem) -> Unit,
    onToggleTaskPinned: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onEditEvent: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = subjectPaletteFor(block.colorIndex)
    val isDone = (block as? TimelineBlock.TaskBlock)?.task?.completed == true
    val bg = when (block) {
        is TimelineBlock.ClassBlock -> if (isDark) palette.containerDark.copy(alpha = 0.72f) else palette.containerLight.copy(alpha = 0.85f)
        is TimelineBlock.EventBlock -> if (block.event.typeEnum == EventType.EXAM) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
        is TimelineBlock.TaskBlock -> if (isDone) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        }
    }
    val fg = when (block) {
        is TimelineBlock.ClassBlock -> if (isDark) palette.onContainerDark else palette.onContainerLight
        is TimelineBlock.EventBlock -> if (block.event.typeEnum == EventType.EXAM) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
        is TimelineBlock.TaskBlock -> if (isDone) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
    }

    val border = when (block) {
        is TimelineBlock.TaskBlock -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        is TimelineBlock.EventBlock -> if (block.event.typeEnum == EventType.EXAM) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary)
        } else {
            BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
        }
        is TimelineBlock.ClassBlock -> null
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                when (block) {
                    is TimelineBlock.TaskBlock -> onEditTask(block.task)
                    is TimelineBlock.EventBlock -> onEditEvent(block.event)
                    is TimelineBlock.ClassBlock -> Unit
                }
            },
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (block is TimelineBlock.EventBlock && block.event.typeEnum == EventType.EXAM) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            palette.accent
                        },
                    ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = when (block) {
                    is TimelineBlock.ClassBlock -> listOfNotNull(
                        DateUtils.formatTimeRange(block.startMin, block.endMin),
                        "Class",
                        block.slot.room?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    is TimelineBlock.EventBlock -> listOfNotNull(
                        DateUtils.formatTimeRange(block.startMin, block.endMin),
                        block.event.typeEnum.label,
                        block.event.location?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    is TimelineBlock.TaskBlock -> buildString {
                        append(DateUtils.formatTimeRange(block.startMin, block.endMin))
                        append(" · ")
                        append(if (block.task.autoSchedule) "Auto" else "Manual")
                        append(" · ")
                        append(block.task.priorityEnum.label)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (block is TimelineBlock.TaskBlock) {
                IconButton(
                    onClick = { onToggleTaskPinned(block.task) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.cd_pin_task),
                        tint = if (block.task.pinned) MaterialTheme.colorScheme.primary else fg.copy(alpha = 0.45f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = { onToggleTaskCompleted(block.task) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (block.task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (block.task.completed) "Mark incomplete" else "Mark complete",
                        tint = if (block.task.completed) MaterialTheme.colorScheme.primary else fg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
