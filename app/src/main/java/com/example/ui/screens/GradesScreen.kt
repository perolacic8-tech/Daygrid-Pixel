package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ClassSlot
import com.example.data.model.DateUtils
import com.example.data.model.GradeCategory
import com.example.data.model.GradeEntry
import com.example.data.model.GradingScale
import com.example.data.model.Subject
import com.example.data.model.WeekParity
import com.example.domain.GradeCalculator
import com.example.domain.SubjectSummary
import com.example.ui.HubSnapshot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.subjectPaletteFor

@Composable
fun GradesScreen(
    snapshot: HubSnapshot,
    onAddSubject: () -> Unit,
    onEditSubject: (Subject) -> Unit,
    onDeleteSubject: (Subject) -> Unit,
    onAddGradeForSubject: (Subject) -> Unit,
    onDeleteGrade: (GradeEntry) -> Unit,
    onScheduleStudyForSubject: (Subject) -> Unit,
    onAddClassSlot: () -> Unit,
    onDeleteClassSlot: (ClassSlot) -> Unit,
    onToggleWeekParity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSubjectId by remember { mutableStateOf<String?>(null) }
    var subTab by remember { mutableIntStateOf(0) } // 0 = Subjects, 1 = Timetable
    val scale = snapshot.settings.scaleEnum

    val activeSummary = selectedSubjectId?.let { id ->
        snapshot.subjectSummaries.firstOrNull { it.subject.id == id }
    }

    if (activeSummary != null) {
        BackHandler { selectedSubjectId = null }
        SubjectDetailView(
            summary = activeSummary,
            grades = snapshot.grades.filter { it.subjectId == activeSummary.subject.id },
            scale = scale,
            onBack = { selectedSubjectId = null },
            onEditSubject = { onEditSubject(activeSummary.subject) },
            onDeleteSubject = {
                onDeleteSubject(activeSummary.subject)
                selectedSubjectId = null
            },
            onAddGrade = { onAddGradeForSubject(activeSummary.subject) },
            onDeleteGrade = onDeleteGrade,
            onScheduleStudy = { onScheduleStudyForSubject(activeSummary.subject) },
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "${snapshot.settings.activeSemester.uppercase()} · ${scale.shortLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Academics",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                FilledTonalButton(
                    onClick = if (subTab == 0) onAddSubject else onAddClassSlot,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag(if (subTab == 0) "add_subject_button" else "add_class_slot_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (subTab == 0) "Subject" else "Class")
                }
            }
        }

        // Segmented switcher: Subjects / Timetable
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) {
                    Text("Grades & Subjects")
                }
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) {
                    Text("Timetable")
                }
            }
        }

        if (subTab == 0) {
            // Hero Weighted Average Card + Canvas Bar Chart
            item {
                HeroAverageCard(
                    overallAverage = snapshot.overallAverage,
                    scale = scale,
                    totalGrades = snapshot.grades.size,
                    summaries = snapshot.subjectSummaries,
                )
            }

            if (snapshot.subjectSummaries.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.School,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Text("Start tracking your grades", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Add your subjects with custom Written, Oral, and Homework weights — just like Notan, linked straight to your calendar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            FilledTonalButton(onClick = onAddSubject) {
                                Text("Add first subject")
                            }
                        }
                    }
                }
            } else {
                items(snapshot.subjectSummaries, key = { it.subject.id }) { summary ->
                    SubjectCard(
                        summary = summary,
                        scale = scale,
                        onOpenDetail = { selectedSubjectId = summary.subject.id },
                        onAddGrade = { onAddGradeForSubject(summary.subject) },
                        onScheduleStudy = { onScheduleStudyForSubject(summary.subject) },
                    )
                }
            }
        } else {
            // Timetable View
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active timetable parity: Week ${snapshot.settings.weekParityMode}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Recurring classes automatically block time on your Calendar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AssistChip(
                            onClick = onToggleWeekParity,
                            label = { Text("Switch to ${if (snapshot.settings.weekParityMode == "A") "B" else "A"}") },
                        )
                    }
                }
            }

            if (snapshot.classSlots.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Text("No weekly classes yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (snapshot.subjects.isEmpty()) {
                                    "Create a subject first, then add your recurring weekly class times."
                                } else {
                                    "Add lectures so Daygrid never auto-schedules tasks during class."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = if (snapshot.subjects.isEmpty()) onAddSubject else onAddClassSlot,
                            ) {
                                Text(if (snapshot.subjects.isEmpty()) "Add subject" else "Add class slot")
                            }
                        }
                    }
                }
            } else {
                val daysWithSlots = (1..6).map { dow ->
                    dow to snapshot.classSlots.filter { it.dayOfWeek.toInt() == dow }.sortedBy { it.startMin }
                }.filter { it.second.isNotEmpty() }

                items(daysWithSlots) { (dow, slots) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = DateUtils.shortDayNameFromIso(dow).uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                        )
                        slots.forEach { slot ->
                            val subject = snapshot.subjectById(slot.subjectId)
                            val palette = subjectPaletteFor((subject?.colorIndex ?: 0L).toInt())
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp, 36.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = subject?.name ?: "Class",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        val info = listOfNotNull(
                                            DateUtils.formatTimeRange(slot.startMin.toInt(), slot.endMin.toInt()),
                                            slot.room?.takeIf { it.isNotBlank() },
                                            slot.parityEnum.label.takeIf { slot.parityEnum != WeekParity.ALL },
                                        ).joinToString(" · ")
                                        Text(
                                            text = info,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteClassSlot(slot) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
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

@Composable
private fun HeroAverageCard(
    overallAverage: Double?,
    scale: GradingScale,
    totalGrades: Int,
    summaries: List<SubjectSummary>,
) {
    val ratedSummaries = summaries.filter { it.weightedAverage != null }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "OVERALL AVERAGE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        text = GradeCalculator.formatScore(overallAverage, scale),
                        style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${summaries.size} subject(s)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "$totalGrades grade(s) logged",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }
            }

            // Custom Canvas Subject Comparison Bar Chart
            if (ratedSummaries.isNotEmpty()) {
                val trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                    ) {
                        val count = ratedSummaries.size
                        val spacing = 10.dp.toPx()
                        val barWidth = ((size.width - spacing * (count - 1)) / count).coerceAtMost(44.dp.toPx())
                        val totalW = barWidth * count + spacing * (count - 1)
                        val startX = (size.width - totalW) / 2f

                        ratedSummaries.forEachIndexed { idx, s ->
                            val x = startX + idx * (barWidth + spacing)
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(x, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                            )
                            val barH = (size.height * s.normalizedQuality.coerceIn(0.12f, 1f))
                            val barColor = subjectPaletteFor(s.subject.colorIndex.toInt()).accent
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(x, size.height - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ratedSummaries.take(6).forEach { s ->
                            Text(
                                text = s.subject.name.take(4),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectCard(
    summary: SubjectSummary,
    scale: GradingScale,
    onOpenDetail: () -> Unit,
    onAddGrade: () -> Unit,
    onScheduleStudy: () -> Unit,
) {
    val palette = subjectPaletteFor(summary.subject.colorIndex.toInt())
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenDetail() }
            .testTag("subject_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp, 42.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.subject.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append("Target ${GradeCalculator.formatScore(summary.subject.targetGrade, scale)}")
                            append(" · ${summary.gradeCount} grade(s)")
                            summary.subject.teacher?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    color = if (summary.belowTarget) MaterialTheme.colorScheme.tertiaryContainer else palette.accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        text = GradeCalculator.formatScore(summary.weightedAverage, scale),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (summary.belowTarget) MaterialTheme.colorScheme.onTertiaryContainer else palette.accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            if (summary.weightedAverage != null) {
                LinearProgressIndicator(
                    progress = { summary.normalizedQuality.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = if (summary.belowTarget) MaterialTheme.colorScheme.tertiary else palette.accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = onAddGrade,
                    label = { Text(stringResource(R.string.action_add_grade)) },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AssistChip(
                    onClick = onScheduleStudy,
                    label = { Text(stringResource(R.string.action_schedule_study)) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }
        }
    }
}

@Composable
private fun SubjectDetailView(
    summary: SubjectSummary,
    grades: List<GradeEntry>,
    scale: GradingScale,
    onBack: () -> Unit,
    onEditSubject: () -> Unit,
    onDeleteSubject: () -> Unit,
    onAddGrade: () -> Unit,
    onDeleteGrade: (GradeEntry) -> Unit,
    onScheduleStudy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subject = summary.subject
    val palette = subjectPaletteFor(subject.colorIndex.toInt())

    // Interactive What-If Grade Simulator state
    var simCategory by remember { mutableStateOf(GradeCategory.WRITTEN) }
    var simScore by remember(scale) {
        mutableFloatStateOf(subject.targetGrade.coerceIn(scale.minScore, scale.maxScore).toFloat())
    }
    var simWeight by remember { mutableFloatStateOf(1f) }
    val whatIf = remember(subject, grades, simCategory, simScore, simWeight, scale) {
        GradeCalculator.simulateWhatIf(
            subject = subject,
            grades = grades,
            category = simCategory,
            nextWeight = simWeight.toDouble(),
            hypotheticalScore = simScore.toDouble(),
            targetAverage = subject.targetGrade,
            scale = scale,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onEditSubject) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit subject")
                }
                IconButton(onClick = onDeleteSubject) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete subject")
                }
            }
        }

        // Subject average & category breakdown
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("WEIGHTED AVERAGE", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                            Text(
                                text = GradeCalculator.formatScore(summary.weightedAverage, scale),
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFamily),
                            )
                            Text(
                                text = "Target ${GradeCalculator.formatScore(subject.targetGrade, scale)} · Weight ${subject.creditWeight}x",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(onClick = onScheduleStudy) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Study")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        summary.categories.forEach { cat ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "${cat.weightPercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = GradeCalculator.formatScore(cat.average, scale).replace(" pts", ""),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    )
                                    Text(
                                        text = cat.category.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive What-If Grade Simulator
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "What-If Grade Simulator",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GradeCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = simCategory == cat,
                                onClick = { simCategory = cat },
                                label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "If next score is ${GradeCalculator.formatScore(simScore.toDouble(), scale)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "New avg: ${GradeCalculator.formatScore(whatIf.projectedAverageWithSample, scale)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = simScore,
                        onValueChange = { simScore = it },
                        valueRange = scale.minScore.toFloat()..scale.maxScore.toFloat(),
                    )
                    val targetAdvice = if (whatIf.isAchievable) {
                        val clampedReq = whatIf.requiredScore.coerceIn(scale.minScore, scale.maxScore)
                        "To reach ${GradeCalculator.formatScore(subject.targetGrade, scale)}, aim for ${GradeCalculator.formatScore(clampedReq, scale)} on your next ${simCategory.label.lowercase()}."
                    } else {
                        "Target ${GradeCalculator.formatScore(subject.targetGrade, scale)} needs more than one grade — keep building steady scores!"
                    }
                    Text(
                        text = targetAdvice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                    )
                }
            }
        }

        // Grade Entries Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Grade log (${grades.size})", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onAddGrade) {
                    Text("+ Add grade")
                }
            }
        }

        if (grades.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = "No grades logged for ${subject.name} yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(grades, key = { it.id }) { grade ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = palette.accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = GradeCalculator.formatScore(grade.score, scale),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(grade.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${grade.categoryEnum.label} · ${grade.entryWeight}x · ${DateUtils.shortDateLabel(grade.dateEpochDay)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteGrade(grade) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
