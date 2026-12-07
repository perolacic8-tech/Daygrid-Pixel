@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GradingScale
import com.example.data.model.ThemeMode
import com.example.data.model.UserSettings
import com.example.data.weather.GeocodedCity

@Composable
fun QuickAddPickerSheet(
    hasSubjects: Boolean,
    onDismiss: () -> Unit,
    onPickTask: () -> Unit,
    onPickEvent: () -> Unit,
    onPickGrade: () -> Unit,
    onPickSubject: () -> Unit,
    onPickCalories: () -> Unit,
    onPickAiCoach: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Quick add", style = MaterialTheme.typography.headlineSmall)
            QuickAddOptionRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Auto-scheduled task",
                subtitle = "Smartly finds an open calendar slot by priority & deadline",
                tag = "quick_add_task",
                onClick = { onDismiss(); onPickTask() },
            )
            QuickAddOptionRow(
                icon = Icons.Rounded.Event,
                title = "Calendar event or exam",
                subtitle = "Fixed time block that tasks schedule around",
                tag = "quick_add_event",
                onClick = { onDismiss(); onPickEvent() },
            )
            if (hasSubjects) {
                QuickAddOptionRow(
                    icon = Icons.Rounded.School,
                    title = "Log grade",
                    subtitle = "Updates weighted subject & overall averages instantly",
                    tag = "quick_add_grade",
                    onClick = { onDismiss(); onPickGrade() },
                )
            } else {
                QuickAddOptionRow(
                    icon = Icons.Rounded.School,
                    title = "Add academic subject",
                    subtitle = "Set up weighted grade categories & timetable classes",
                    tag = "quick_add_subject",
                    onClick = { onDismiss(); onPickSubject() },
                )
            }
            QuickAddOptionRow(
                icon = Icons.Rounded.LocalFireDepartment,
                title = "Log daily calories",
                subtitle = "Update eaten kcal or adjust your daily goal",
                tag = "quick_add_calories",
                onClick = { onDismiss(); onPickCalories() },
            )
            QuickAddOptionRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Plan with Gemini Coach",
                subtitle = "Turn a study goal into auto-scheduled tasks or get a day brief",
                tag = "quick_add_ai_coach",
                onClick = { onDismiss(); onPickAiCoach() },
            )
        }
    }
}

@Composable
private fun QuickAddOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .testTag(tag),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SettingsSheet(
    settings: UserSettings,
    userEmail: String?,
    onDismiss: () -> Unit,
    onSave: (UserSettings) -> Unit,
    onSignOut: () -> Unit,
) {
    var scale by remember { mutableStateOf(settings.scaleEnum) }
    var semester by remember { mutableStateOf(settings.activeSemester) }
    var startMin by remember { mutableIntStateOf(settings.workDayStartMin.toInt()) }
    var endMin by remember { mutableIntStateOf(settings.workDayEndMin.toInt()) }
    var bufferMin by remember { mutableIntStateOf(settings.bufferMin.toInt()) }
    var useFahrenheit by remember { mutableStateOf(settings.useFahrenheit) }
    var useDynamicColor by remember { mutableStateOf(settings.useDynamicColor) }
    var themeMode by remember { mutableStateOf(settings.themeEnum) }
    var parity by remember { mutableStateOf(settings.weekParityMode) }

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
            Text("Preferences", style = MaterialTheme.typography.headlineSmall)

            Text("Auto-scheduler window", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeStepperPill("Day start", startMin, stepMin = 30, modifier = Modifier.weight(1f)) { next ->
                    startMin = next.coerceAtMost(1380)
                    if (endMin <= startMin + 30) endMin = (startMin + 60).coerceAtMost(1440)
                }
                TimeStepperPill("Day end", endMin, stepMin = 30, modifier = Modifier.weight(1f)) { next ->
                    endMin = next.coerceAtLeast(startMin + 60)
                }
            }

            Text("Buffer between blocks", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(0, 5, 10, 15, 20, 30)) { b ->
                    FilterChip(selected = bufferMin == b, onClick = { bufferMin = b }, label = { Text("${b}m") })
                }
            }

            HorizontalDivider()

            Text("Academics", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GradingScale.entries) { s ->
                    FilterChip(selected = scale == s, onClick = { scale = s }, label = { Text(s.label) })
                }
            }

            OutlinedTextField(
                value = semester,
                onValueChange = { if (it.length <= 60) semester = it },
                label = { Text("Active semester / term") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Timetable week:", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                FilterChip(selected = parity == "A", onClick = { parity = "A" }, label = { Text("Week A") })
                FilterChip(selected = parity == "B", onClick = { parity = "B" }, label = { Text("Week B") })
            }

            HorizontalDivider()

            Text("Appearance & Weather", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m ->
                    FilterChip(selected = themeMode == m, onClick = { themeMode = m }, label = { Text(m.label) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Material You dynamic color", style = MaterialTheme.typography.bodyMedium)
                    Text("Match your Pixel wallpaper (Android 12+)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = useDynamicColor, onCheckedChange = { useDynamicColor = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Use Fahrenheit (°F)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = useFahrenheit, onCheckedChange = { useFahrenheit = it })
            }

            Button(
                onClick = {
                    onSave(
                        settings.copy(
                            gradingScale = scale.name,
                            activeSemester = semester.trim().ifBlank { "2026/27 Term 1" },
                            workDayStartMin = startMin.toLong(),
                            workDayEndMin = endMin.toLong(),
                            bufferMin = bufferMin.toLong(),
                            useFahrenheit = useFahrenheit,
                            useDynamicColor = useDynamicColor,
                            themeMode = themeMode.name,
                            weekParityMode = parity,
                        ),
                    )
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("save_settings_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Signed in", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(userEmail ?: "Google Account", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedButton(
                    onClick = { onDismiss(); onSignOut() },
                    modifier = Modifier.testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }
    }
}

@Composable
fun CitySearchDialog(
    results: List<GeocodedCity>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onSelect: (GeocodedCity) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val presets = remember {
        listOf(
            GeocodedCity("Berlin", "Germany", null, 52.52, 13.405),
            GeocodedCity("Zurich", "Switzerland", null, 47.3769, 8.5417),
            GeocodedCity("Munich", "Germany", null, 48.1351, 11.5820),
            GeocodedCity("London", "United Kingdom", null, 51.5072, -0.1276),
            GeocodedCity("New York", "United States", null, 40.7128, -74.0060),
            GeocodedCity("San Francisco", "United States", null, 37.7749, -122.4194),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        onSearch(it)
                    },
                    label = { Text("Search city") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("city_search_input"),
                )
                if (isSearching) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Searching…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                val listToShow = if (query.trim().length >= 2) results else presets
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listToShow.take(6).forEach { city ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(city); onDismiss() },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(city.displayLabel, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
