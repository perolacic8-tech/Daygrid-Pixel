package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DateUtils
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.ui.HubSnapshot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor

private enum class TaskFilter(val label: String) {
    ALL("Active"),
    SCHEDULED("Scheduled"),
    NEEDS_SLOT("Needs slot"),
    COMPLETED("Completed"),
}

@Composable
fun TasksScreen(
    snapshot: HubSnapshot,
    onToggleCompleted: (TaskItem) -> Unit,
    onTogglePinned: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onReoptimize: () -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(TaskFilter.ALL) }
    var selectedSubjectId by remember { mutableStateOf<String?>(null) }
    val today = DateUtils.todayEpochDay()

    val filteredTasks = remember(snapshot.tasks, selectedFilter, selectedSubjectId) {
        snapshot.tasks
            .filter { task ->
                val matchesFilter = when (selectedFilter) {
                    TaskFilter.ALL -> !task.completed
                    TaskFilter.SCHEDULED -> !task.completed && task.hasScheduledSlot
                    TaskFilter.NEEDS_SLOT -> !task.completed && !task.hasScheduledSlot
                    TaskFilter.COMPLETED -> task.completed
                }
                val matchesSubject = selectedSubjectId == null || task.subjectId == selectedSubjectId
                matchesFilter && matchesSubject
            }
            .sortedWith(
                compareBy<TaskItem>(
                    { it.completed },
                    { it.dueEpochDay ?: Long.MAX_VALUE },
                    { -it.priorityEnum.weight },
                    { it.scheduledDateEpochDay ?: Long.MAX_VALUE },
                    { it.scheduledStartMin ?: Long.MAX_VALUE },
                ),
            )
    }

    val activeCount = snapshot.tasks.count { !it.completed }
    val scheduledCount = snapshot.tasks.count { !it.completed && it.hasScheduledSlot }
    val needsSlotCount = snapshot.tasks.count { !it.completed && !it.hasScheduledSlot }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "$scheduledCount/$activeCount TIME-BLOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Tasks",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                FilledTonalButton(
                    onClick = onReoptimize,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("tasks_reoptimize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Pack slots")
                }
            }
        }

        // Status filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TaskFilter.entries) { filter ->
                    val label = when (filter) {
                        TaskFilter.ALL -> "${filter.label} ($activeCount)"
                        TaskFilter.SCHEDULED -> "${filter.label} ($scheduledCount)"
                        TaskFilter.NEEDS_SLOT -> "${filter.label} ($needsSlotCount)"
                        TaskFilter.COMPLETED -> filter.label
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(label) },
                    )
                }
            }
        }

        // Optional subject filter chips
        if (snapshot.subjects.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedSubjectId == null,
                            onClick = { selectedSubjectId = null },
                            label = { Text("All subjects") },
                        )
                    }
                    items(snapshot.subjects, key = { it.id }) { subject ->
                        val palette = subjectPaletteFor(subject.colorIndex.toInt())
                        FilterChip(
                            selected = selectedSubjectId == subject.id,
                            onClick = {
                                selectedSubjectId = if (selectedSubjectId == subject.id) null else subject.id
                            },
                            label = { Text(subject.name) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent),
                                )
                            },
                        )
                    }
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = if (selectedFilter == TaskFilter.COMPLETED) "No completed tasks yet" else "Nothing here right now",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Add a task with duration and priority — Daygrid finds the best gap around your classes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (selectedFilter != TaskFilter.COMPLETED) {
                            Spacer(Modifier.height(4.dp))
                            FilledTonalButton(onClick = onAddTask) {
                                Text("Add auto-scheduled task")
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    subject = snapshot.subjectById(task.subjectId),
                    today = today,
                    onToggleCompleted = { onToggleCompleted(task) },
                    onTogglePinned = { onTogglePinned(task) },
                    onClick = { onEditTask(task) },
                    onDelete = { onDeleteTask(task) },
                )
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: TaskItem,
    subject: Subject?,
    today: Long,
    onToggleCompleted: () -> Unit,
    onTogglePinned: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val priorityBg = when (task.priorityEnum) {
        TaskPriority.URGENT -> MaterialTheme.colorScheme.errorContainer
        TaskPriority.HIGH -> MaterialTheme.colorScheme.tertiaryContainer
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer
        TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val priorityFg = when (task.priorityEnum) {
        TaskPriority.URGENT -> MaterialTheme.colorScheme.onErrorContainer
        TaskPriority.HIGH -> MaterialTheme.colorScheme.onTertiaryContainer
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.onSecondaryContainer
        TaskPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isOverdue = !task.completed && task.dueEpochDay != null && task.dueEpochDay < today

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .testTag("task_item_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleCompleted) {
                    Icon(
                        imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (task.completed) "Mark incomplete" else "Mark complete",
                        tint = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!task.notes.isNullOrBlank()) {
                        Text(
                            text = task.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (task.hasScheduledSlot && !task.completed) {
                    IconButton(onClick = onTogglePinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = stringResource(R.string.cd_pin_task),
                            tint = if (task.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // Metadata pills row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = priorityBg, shape = CircleShape) {
                    Text(
                        text = task.priorityEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = priorityFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = CircleShape) {
                    Text(
                        text = DateUtils.formatDuration(task.durationMin.toInt()),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (subject != null) {
                    val palette = subjectPaletteFor(subject.colorIndex.toInt())
                    Surface(color = palette.accent.copy(alpha = 0.14f), shape = CircleShape) {
                        Text(
                            text = subject.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (task.dueEpochDay != null) {
                    Text(
                        text = if (isOverdue) "Overdue · ${DateUtils.shortDateLabel(task.dueEpochDay)}" else "Due ${DateUtils.relativeDayLabel(task.dueEpochDay, today)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Assigned calendar slot indicator
            if (!task.completed) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.padding(start = 48.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (task.hasScheduledSlot) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        val dayText = DateUtils.relativeDayLabel(task.scheduledDateEpochDay!!, today)
                        val timeText = DateUtils.formatTimeRange(
                            task.scheduledStartMin!!.toInt(),
                            task.scheduledEndMin!!,
                        )
                        val modeLabel = if (task.pinned) "Pinned" else if (task.autoSchedule) "Auto-booked" else "Booked"
                        Text(
                            text = "$modeLabel · $dayText, $timeText",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "Needs slot — tap to edit or pack slots",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
        }
    }
}
