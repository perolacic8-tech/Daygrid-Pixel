@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CalendarEvent
import com.example.data.model.ClassSlot
import com.example.data.model.DateUtils
import com.example.data.model.EventType
import com.example.data.model.GradeCategory
import com.example.data.model.GradeEntry
import com.example.data.model.GradingScale
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.WeekParity
import com.example.domain.ScheduledSlot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SubjectPalettes

@Composable
fun TaskEditorSheet(
    initialTask: TaskItem?,
    prefilledSubjectId: String? = null,
    prefilledTitle: String? = null,
    subjects: List<Subject>,
    previewSlot: (durationMin: Int, priority: TaskPriority, dueEpochDay: Long?, excludeId: String?) -> ScheduledSlot?,
    onDismiss: () -> Unit,
    onSave: (TaskItem, isNew: Boolean) -> Unit,
    onDelete: ((TaskItem) -> Unit)? = null,
) {
    val isNew = initialTask == null || initialTask.id.isBlank()
    val today = DateUtils.todayEpochDay()
    var title by remember { mutableStateOf(initialTask?.title ?: prefilledTitle ?: "") }
    var notes by remember { mutableStateOf(initialTask?.notes.orEmpty()) }
    var priority by remember { mutableStateOf(initialTask?.priorityEnum ?: if (prefilledSubjectId != null) TaskPriority.HIGH else TaskPriority.MEDIUM) }
    var durationMin by remember { mutableIntStateOf((initialTask?.durationMin ?: 45L).toInt()) }
    var dueEpochDay by remember { mutableStateOf(initialTask?.dueEpochDay) }
    var subjectId by remember { mutableStateOf(initialTask?.subjectId ?: prefilledSubjectId) }
    var autoSchedule by remember { mutableStateOf(initialTask?.autoSchedule ?: true) }
    var manualDay by remember { mutableLongStateOf(initialTask?.scheduledDateEpochDay ?: today) }
    var manualStartMin by remember { mutableIntStateOf((initialTask?.scheduledStartMin ?: 600L).toInt()) }

    val predicted = remember(durationMin, priority, dueEpochDay, autoSchedule) {
        if (autoSchedule) previewSlot(durationMin, priority, dueEpochDay, initialTask?.id) else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isNew) "New task" else "Edit task",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 160) title = it },
                label = { Text("What needs to get done?") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 500) notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // Priority chips
            Text("Priority", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TaskPriority.entries) { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label) },
                    )
                }
            }

            // Duration chips
            Text("Estimated duration", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(15, 30, 45, 60, 90, 120)) { mins ->
                    FilterChip(
                        selected = durationMin == mins,
                        onClick = { durationMin = mins },
                        label = { Text(DateUtils.formatDuration(mins)) },
                    )
                }
            }

            // Deadline chips
            Text("Deadline", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = dueEpochDay == null,
                        onClick = { dueEpochDay = null },
                        label = { Text("None") },
                    )
                }
                items(listOf(0L to "Today", 1L to "Tomorrow", 3L to "In 3 days", 7L to "Next week")) { (offset, label) ->
                    val day = today + offset
                    FilterChip(
                        selected = dueEpochDay == day,
                        onClick = { dueEpochDay = day },
                        label = { Text(label) },
                    )
                }
            }

            // Subject linker
            if (subjects.isNotEmpty()) {
                Text("Link to subject", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = subjectId == null,
                            onClick = { subjectId = null },
                            label = { Text("None") },
                        )
                    }
                    items(subjects, key = { it.id }) { s ->
                        FilterChip(
                            selected = subjectId == s.id,
                            onClick = { subjectId = s.id },
                            label = { Text(s.name) },
                        )
                    }
                }
            }

            // Auto-schedule toggle + live slot preview
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Auto-schedule on calendar", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Books the best open slot automatically",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(checked = autoSchedule, onCheckedChange = { autoSchedule = it })
                    }

                    if (autoSchedule) {
                        val previewText = if (predicted != null) {
                            "Next slot: ${DateUtils.relativeDayLabel(predicted.dateEpochDay)} · ${DateUtils.formatTimeRange(predicted.startMin, predicted.startMin + durationMin)}"
                        } else {
                            "No open gap found before deadline — will save as Needs Slot"
                        }
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (predicted != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        )
                    } else {
                        DayAndTimeStepper(
                            dayEpoch = manualDay,
                            onDayChange = { manualDay = it },
                            startMin = manualStartMin,
                            onStartChange = { manualStartMin = it },
                            endMin = null,
                            onEndChange = {},
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isNew && onDelete != null && initialTask != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialTask); onDismiss() },
                        modifier = Modifier.weight(0.9f),
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
                Button(
                    onClick = {
                        val built = (initialTask ?: TaskItem()).copy(
                            title = title.trim(),
                            notes = notes.trim().ifBlank { null },
                            priority = priority.name,
                            durationMin = durationMin.toLong(),
                            dueEpochDay = dueEpochDay,
                            subjectId = subjectId,
                            autoSchedule = autoSchedule,
                            pinned = if (autoSchedule) false else (initialTask?.pinned ?: false),
                            scheduledDateEpochDay = if (autoSchedule) predicted?.dateEpochDay else manualDay,
                            scheduledStartMin = if (autoSchedule) predicted?.startMin?.toLong() else manualStartMin.toLong(),
                        )
                        onSave(built, isNew)
                        onDismiss()
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1.4f).testTag("save_task_button"),
                ) {
                    Text(if (autoSchedule) "Save & schedule" else stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
fun EventEditorSheet(
    initialEvent: CalendarEvent?,
    defaultDay: Long,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent, isNew: Boolean) -> Unit,
    onDelete: ((CalendarEvent) -> Unit)? = null,
) {
    val isNew = initialEvent == null || initialEvent.id.isBlank()
    var title by remember { mutableStateOf(initialEvent?.title.orEmpty()) }
    var location by remember { mutableStateOf(initialEvent?.location.orEmpty()) }
    var eventType by remember { mutableStateOf(initialEvent?.typeEnum ?: EventType.PERSONAL) }
    var dateEpoch by remember { mutableLongStateOf(initialEvent?.dateEpochDay ?: defaultDay) }
    var startMin by remember { mutableIntStateOf((initialEvent?.startMin ?: 600L).toInt()) }
    var endMin by remember { mutableIntStateOf((initialEvent?.endMin ?: 660L).toInt()) }
    var subjectId by remember { mutableStateOf(initialEvent?.subjectId) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (isNew) "New event or exam" else "Edit event", style = MaterialTheme.typography.headlineSmall)

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 120) title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("event_title_input"),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EventType.entries) { type ->
                    FilterChip(
                        selected = eventType == type,
                        onClick = { eventType = type },
                        label = { Text(type.label) },
                    )
                }
            }

            DayAndTimeStepper(
                dayEpoch = dateEpoch,
                onDayChange = { dateEpoch = it },
                startMin = startMin,
                onStartChange = { s ->
                    startMin = s
                    if (endMin <= s) endMin = (s + 60).coerceAtMost(1440)
                },
                endMin = endMin,
                onEndChange = { e -> endMin = e.coerceAtLeast(startMin + 15) },
            )

            OutlinedTextField(
                value = location,
                onValueChange = { if (it.length <= 120) location = it },
                label = { Text("Location / Room (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (subjects.isNotEmpty()) {
                Text("Link to subject", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = subjectId == null, onClick = { subjectId = null }, label = { Text("None") })
                    }
                    items(subjects, key = { it.id }) { s ->
                        FilterChip(selected = subjectId == s.id, onClick = { subjectId = s.id }, label = { Text(s.name) })
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isNew && onDelete != null && initialEvent != null) {
                    OutlinedButton(onClick = { onDelete(initialEvent); onDismiss() }, modifier = Modifier.weight(0.9f)) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
                Button(
                    onClick = {
                        val colorIdx = subjects.firstOrNull { it.id == subjectId }?.colorIndex ?: if (eventType == EventType.EXAM) 2L else 0L
                        val built = (initialEvent ?: CalendarEvent()).copy(
                            title = title.trim(),
                            location = location.trim().ifBlank { null },
                            eventType = eventType.name,
                            dateEpochDay = dateEpoch,
                            startMin = startMin.toLong(),
                            endMin = endMin.toLong().coerceAtLeast(startMin + 15L),
                            subjectId = subjectId,
                            colorIndex = colorIdx,
                        )
                        onSave(built, isNew)
                        onDismiss()
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1.4f).testTag("save_event_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
fun SubjectEditorSheet(
    initialSubject: Subject?,
    defaultSemester: String,
    scale: GradingScale,
    onDismiss: () -> Unit,
    onSave: (Subject, isNew: Boolean) -> Unit,
) {
    val isNew = initialSubject == null || initialSubject.id.isBlank()
    var name by remember { mutableStateOf(initialSubject?.name.orEmpty()) }
    var teacher by remember { mutableStateOf(initialSubject?.teacher.orEmpty()) }
    var colorIndex by remember { mutableIntStateOf((initialSubject?.colorIndex ?: 0L).toInt()) }
    var targetText by remember { mutableStateOf((initialSubject?.targetGrade ?: scale.defaultTarget).toString()) }
    var creditText by remember { mutableStateOf((initialSubject?.creditWeight ?: 1.0).toString()) }
    var writtenText by remember { mutableStateOf((initialSubject?.writtenWeight ?: 50L).toString()) }
    var oralText by remember { mutableStateOf((initialSubject?.oralWeight ?: 30L).toString()) }
    var hwText by remember { mutableStateOf((initialSubject?.homeworkWeight ?: 20L).toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (isNew) "New subject" else "Edit subject", style = MaterialTheme.typography.headlineSmall)

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 80) name = it },
                label = { Text("Subject name (e.g. Mathematics)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("subject_name_input"),
            )

            OutlinedTextField(
                value = teacher,
                onValueChange = { if (it.length <= 80) teacher = it },
                label = { Text("Teacher / Professor (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Accent color", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(SubjectPalettes) { idx, pal ->
                    val selected = idx == colorIndex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(pal.accent)
                            .then(
                                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier,
                            )
                            .clickable { colorIndex = idx },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target (${scale.shortLabel})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = creditText,
                    onValueChange = { creditText = it },
                    label = { Text("Credit weight") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("Category weights (%)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = writtenText,
                    onValueChange = { writtenText = it },
                    label = { Text("Written") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = oralText,
                    onValueChange = { oralText = it },
                    label = { Text("Oral") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = hwText,
                    onValueChange = { hwText = it },
                    label = { Text("Homework") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Button(
                onClick = {
                    val target = (targetText.replace(",", ".").toDoubleOrNull() ?: scale.defaultTarget)
                        .coerceIn(scale.minScore, scale.maxScore)
                    val credit = (creditText.replace(",", ".").toDoubleOrNull() ?: 1.0).coerceIn(0.1, 20.0)
                    val built = (initialSubject ?: Subject()).copy(
                        name = name.trim(),
                        semester = initialSubject?.semester?.ifBlank { defaultSemester } ?: defaultSemester,
                        teacher = teacher.trim().ifBlank { null },
                        colorIndex = colorIndex.toLong(),
                        targetGrade = target,
                        creditWeight = credit,
                        writtenWeight = (writtenText.toLongOrNull() ?: 50L).coerceIn(0L, 100L),
                        oralWeight = (oralText.toLongOrNull() ?: 30L).coerceIn(0L, 100L),
                        homeworkWeight = (hwText.toLongOrNull() ?: 20L).coerceIn(0L, 100L),
                    )
                    onSave(built, isNew)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("save_subject_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
fun GradeEditorSheet(
    subjects: List<Subject>,
    initialSubjectId: String?,
    scale: GradingScale,
    onDismiss: () -> Unit,
    onSave: (GradeEntry) -> Unit,
) {
    var selectedSubjectId by remember { mutableStateOf(initialSubjectId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(GradeCategory.WRITTEN) }
    var scoreText by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf(1.0) }

    val parsedScore = scoreText.replace(",", ".").toDoubleOrNull()
    val scoreValid = parsedScore != null && parsedScore in scale.minScore..scale.maxScore

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Log grade", style = MaterialTheme.typography.headlineSmall)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjects, key = { it.id }) { s ->
                    FilterChip(
                        selected = selectedSubjectId == s.id,
                        onClick = { selectedSubjectId = s.id },
                        label = { Text(s.name) },
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 120) title = it },
                label = { Text("Assessment (e.g. Midterm Exam)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("grade_title_input"),
            )

            OutlinedTextField(
                value = scoreText,
                onValueChange = { scoreText = it },
                label = { Text("Score (${scale.minScore} – ${scale.maxScore})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = scoreText.isNotBlank() && !scoreValid,
                modifier = Modifier.fillMaxWidth().testTag("grade_score_input"),
            )

            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GradeCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                    )
                }
            }

            Text("Relative weight", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(0.5, 1.0, 1.5, 2.0, 3.0)) { w ->
                    FilterChip(
                        selected = weight == w,
                        onClick = { weight = w },
                        label = { Text("${w}x") },
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        GradeEntry(
                            subjectId = selectedSubjectId,
                            title = title.trim(),
                            category = category.name,
                            score = parsedScore!!,
                            entryWeight = weight,
                            dateEpochDay = DateUtils.todayEpochDay(),
                        ),
                    )
                    onDismiss()
                },
                enabled = selectedSubjectId.isNotBlank() && title.isNotBlank() && scoreValid,
                modifier = Modifier.fillMaxWidth().testTag("save_grade_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
fun ClassSlotEditorSheet(
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onSave: (ClassSlot) -> Unit,
) {
    var selectedSubjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
    var dayOfWeek by remember { mutableIntStateOf(1) }
    var startMin by remember { mutableIntStateOf(510) } // 08:30
    var endMin by remember { mutableIntStateOf(600) } // 10:00
    var room by remember { mutableStateOf("") }
    var parity by remember { mutableStateOf(WeekParity.ALL) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add weekly class", style = MaterialTheme.typography.headlineSmall)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjects, key = { it.id }) { s ->
                    FilterChip(
                        selected = selectedSubjectId == s.id,
                        onClick = { selectedSubjectId = s.id },
                        label = { Text(s.name) },
                    )
                }
            }

            Text("Day of week", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..6).toList()) { dow ->
                    FilterChip(
                        selected = dayOfWeek == dow,
                        onClick = { dayOfWeek = dow },
                        label = { Text(DateUtils.shortDayNameFromIso(dow)) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                TimeStepperPill("Start", startMin, modifier = Modifier.weight(1f)) { next ->
                    startMin = next
                    if (endMin <= next) endMin = (next + 45).coerceAtMost(1440)
                }
                TimeStepperPill("End", endMin, modifier = Modifier.weight(1f)) { next ->
                    endMin = next.coerceAtLeast(startMin + 15)
                }
            }

            OutlinedTextField(
                value = room,
                onValueChange = { if (it.length <= 60) room = it },
                label = { Text("Room (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WeekParity.entries) { p ->
                    FilterChip(selected = parity == p, onClick = { parity = p }, label = { Text(p.label) })
                }
            }

            Button(
                onClick = {
                    onSave(
                        ClassSlot(
                            subjectId = selectedSubjectId,
                            dayOfWeek = dayOfWeek.toLong(),
                            startMin = startMin.toLong(),
                            endMin = endMin.toLong().coerceAtLeast(startMin + 15L),
                            room = room.trim().ifBlank { null },
                            weekParity = parity.name,
                        ),
                    )
                    onDismiss()
                },
                enabled = selectedSubjectId.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("save_class_slot_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun DayAndTimeStepper(
    dayEpoch: Long,
    onDayChange: (Long) -> Unit,
    startMin: Int,
    onStartChange: (Int) -> Unit,
    endMin: Int?,
    onEndChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onDayChange(dayEpoch - 1L) }) { Text("−1d") }
                Text(
                    text = "${DateUtils.relativeDayLabel(dayEpoch)} · ${DateUtils.shortDateLabel(dayEpoch)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                TextButton(onClick = { onDayChange(dayEpoch + 1L) }) { Text("+1d") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            TimeStepperPill("Start", startMin, modifier = Modifier.weight(1f), onChange = onStartChange)
            if (endMin != null) {
                TimeStepperPill("End", endMin, modifier = Modifier.weight(1f), onChange = onEndChange)
            }
        }
    }
}

@Composable
internal fun TimeStepperPill(
    label: String,
    minutes: Int,
    modifier: Modifier = Modifier,
    stepMin: Int = 15,
    onChange: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onChange((minutes - stepMin).coerceAtLeast(0)) }) { Text("−") }
                Text(
                    text = DateUtils.formatMinutes(minutes),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                )
                TextButton(onClick = { onChange((minutes + stepMin).coerceAtMost(1425)) }) { Text("+") }
            }
        }
    }
}
