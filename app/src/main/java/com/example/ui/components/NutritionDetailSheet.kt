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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BreakfastDining
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.NutritionProfileInput
import com.example.data.nutrition.DailyNutrientTotals
import com.example.data.nutrition.MealLogEntity
import com.example.data.nutrition.MealPresetEntity
import com.example.data.nutrition.NutritionGoalsEntity
import com.example.data.nutrition.OffFoodProduct
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

enum class NutritionSheetTab(val label: String) {
    OVERVIEW("Today"),
    LOG("Scan & Log"),
    GOALS("Gemini Goal"),
}

data class NutritionUiState(
    val todayMeals: List<MealLogEntity> = emptyList(),
    val presets: List<MealPresetEntity> = emptyList(),
    val goals: NutritionGoalsEntity = NutritionGoalsEntity(userId = ""),
    val totals: DailyNutrientTotals = DailyNutrientTotals(),
    val scannedProduct: OffFoodProduct? = null,
    val searchResults: List<OffFoodProduct> = emptyList(),
    val isLookingUpFood: Boolean = false,
    val foodError: String? = null,
    val isCalculatingGoals: Boolean = false,
    val goalError: String? = null,
) {
    val defaultBreakfast: MealPresetEntity?
        get() = presets.firstOrNull { it.isDefaultBreakfast }
}

@Composable
fun NutritionDetailSheet(
    state: NutritionUiState,
    onLookupBarcode: (String) -> Unit,
    onSearchFood: (String) -> Unit,
    onSelectProduct: (OffFoodProduct?) -> Unit,
    onLogProduct: (OffFoodProduct, Double, Boolean) -> Unit,
    onLogManualMeal: (name: String, kcal: Double, protein: Double, carbs: Double, fat: Double, fiber: Double, sugar: Double, saveAsBreakfast: Boolean) -> Unit,
    onLogPreset: (MealPresetEntity) -> Unit,
    onSaveMealAsBreakfast: (MealLogEntity) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onCalculateGoalsWithGemini: (NutritionProfileInput) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(NutritionSheetTab.OVERVIEW) }
    var showBarcodeScanner by remember { mutableStateOf(false) }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onBarcodeDetected = { code ->
                showBarcodeScanner = false
                selectedTab = NutritionSheetTab.LOG
                onLookupBarcode(code)
            },
            onDismiss = { showBarcodeScanner = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(9.dp).size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.calories_sheet_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Local Room DB · Open Food Facts · Gemini",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { showBarcodeScanner = true },
                    modifier = Modifier.testTag("nutrition_header_scan_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = stringResource(R.string.cd_scan_barcode),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                NutritionSheetTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, NutritionSheetTab.entries.size),
                        modifier = Modifier.testTag("nutrition_tab_${tab.name.lowercase()}"),
                    ) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (selectedTab) {
                    NutritionSheetTab.OVERVIEW -> NutritionOverviewContent(
                        state = state,
                        onOpenScanner = { showBarcodeScanner = true },
                        onGoToLog = { selectedTab = NutritionSheetTab.LOG },
                        onGoToGoals = { selectedTab = NutritionSheetTab.GOALS },
                        onLogPreset = onLogPreset,
                        onSaveMealAsBreakfast = onSaveMealAsBreakfast,
                        onDeleteMeal = onDeleteMeal,
                        onDeletePreset = onDeletePreset,
                    )
                    NutritionSheetTab.LOG -> NutritionLogAndScanContent(
                        state = state,
                        onOpenScanner = { showBarcodeScanner = true },
                        onLookupBarcode = onLookupBarcode,
                        onSearchFood = onSearchFood,
                        onSelectProduct = onSelectProduct,
                        onLogProduct = { prod, grams, asBreakfast ->
                            onLogProduct(prod, grams, asBreakfast)
                            selectedTab = NutritionSheetTab.OVERVIEW
                        },
                        onLogManualMeal = { name, kcal, p, c, f, fib, sug, asBreakfast ->
                            onLogManualMeal(name, kcal, p, c, f, fib, sug, asBreakfast)
                            selectedTab = NutritionSheetTab.OVERVIEW
                        },
                    )
                    NutritionSheetTab.GOALS -> GeminiNutritionGoalContent(
                        goals = state.goals,
                        isCalculating = state.isCalculatingGoals,
                        errorMessage = state.goalError,
                        onCalculate = onCalculateGoalsWithGemini,
                    )
                }
            }
        }
    }
}

@Composable
private fun NutritionOverviewContent(
    state: NutritionUiState,
    onOpenScanner: () -> Unit,
    onGoToLog: () -> Unit,
    onGoToGoals: () -> Unit,
    onLogPreset: (MealPresetEntity) -> Unit,
    onSaveMealAsBreakfast: (MealLogEntity) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    onDeletePreset: (Long) -> Unit,
) {
    val nf = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val t = state.totals
    val g = state.goals
    val calGoal = g.caloriesKcal.coerceAtLeast(500.0)
    val calConsumed = t.caloriesKcal.roundToInt()
    val calRemaining = calGoal.roundToInt() - calConsumed
    val calProgress = (t.caloriesKcal / calGoal).toFloat().coerceIn(0f, 1f)

    // 1. Hero Calorie Card
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "${nf.format(calConsumed)} kcal",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = if (calRemaining >= 0) "${nf.format(calRemaining)} kcal left today"
                        else "${nf.format(-calRemaining)} kcal over goal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onGoToGoals() }
                        .testTag("open_gemini_goal_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Goal ${nf.format(calGoal.roundToInt())}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { calProgress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                color = if (calRemaining < 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onOpenScanner,
                    modifier = Modifier.weight(1f).testTag("overview_scan_barcode_btn"),
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan barcode")
                }
                OutlinedButton(
                    onClick = onGoToLog,
                    modifier = Modifier.weight(1f).testTag("overview_add_meal_btn"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add food")
                }
            }
        }
    }

    // 2. One-Tap Standard-Frühstück Quick-Add
    val breakfast = state.defaultBreakfast
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("standard_breakfast_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BreakfastDining,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Standard-Frühstück",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = if (breakfast != null) {
                        "${breakfast.name} · ${breakfast.caloriesKcal.roundToInt()} kcal · ${breakfast.proteinG.roundToInt()}g P"
                    } else {
                        "Save any scanned or manual meal for 1-tap logging"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (breakfast != null) {
                Button(
                    onClick = { onLogPreset(breakfast) },
                    modifier = Modifier.testTag("quick_add_breakfast_button"),
                ) {
                    Text("+1 Tap")
                }
            } else {
                FilledTonalButton(
                    onClick = onGoToLog,
                    modifier = Modifier.testTag("setup_breakfast_button"),
                ) {
                    Text("Set up")
                }
            }
        }
    }

    // Other saved presets (if any)
    val otherPresets = state.presets.filterNot { it.isDefaultBreakfast }
    if (otherPresets.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(otherPresets, key = { it.id }) { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onLogPreset(preset) },
                    label = { Text("+ ${preset.name} (${preset.caloriesKcal.roundToInt()} kcal)") },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove preset",
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onDeletePreset(preset.id) },
                        )
                    },
                )
            }
        }
    }

    // 3. Macronutrients
    Text("Macronutrients", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MacroPill("Protein", t.proteinG, g.proteinG, "g", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        MacroPill("Carbs", t.carbsG, g.carbsG, "g", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        MacroPill("Fat", t.fatG, g.fatG, "g", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NutrientBarRow("Dietary fiber", t.fiberG, g.fiberG, "g")
            NutrientBarRow("Sugar (max)", t.sugarG, g.sugarMaxG, "g", isUpperLimit = true)
            NutrientBarRow("Saturated fat", t.saturatedFatG, (g.fatG * 0.3).coerceAtLeast(10.0), "g", isUpperLimit = true)
            NutrientBarRow("Sodium (max)", t.sodiumMg, g.sodiumMaxMg, "mg", isUpperLimit = true)
        }
    }

    // 4. Vitamins & Minerals
    Text("Vitamins & Minerals", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NutrientBarRow("Vitamin A", t.vitaminAMcg, g.vitaminAMcg, "µg")
            NutrientBarRow("Vitamin C", t.vitaminCMg, g.vitaminCMg, "mg")
            NutrientBarRow("Vitamin D", t.vitaminDMcg, g.vitaminDMcg, "µg")
            NutrientBarRow("Vitamin E", t.vitaminEMg, g.vitaminEMg, "mg")
            NutrientBarRow("Vitamin B12", t.vitaminB12Mcg, g.vitaminB12Mcg, "µg", decimals = 1)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            NutrientBarRow("Calcium", t.calciumMg, g.calciumMg, "mg")
            NutrientBarRow("Iron", t.ironMg, g.ironMg, "mg", decimals = 1)
            NutrientBarRow("Potassium", t.potassiumMg, g.potassiumMg, "mg")
            NutrientBarRow("Magnesium", t.magnesiumMg, g.magnesiumMg, "mg")
        }
    }

    // 5. Logged meals today
    Text(
        text = "Logged today (${state.todayMeals.size})",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
    if (state.todayMeals.isEmpty()) {
        Text(
            text = "No meals logged today. Scan a barcode, search Open Food Facts, or tap Standard-Frühstück above.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.todayMeals.forEach { meal ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = meal.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${meal.caloriesKcal.roundToInt()} kcal · P ${meal.proteinG.roundToInt()}g · C ${meal.carbsG.roundToInt()}g · F ${meal.fatG.roundToInt()}g · ${meal.servingGrams.roundToInt()}g",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onSaveMealAsBreakfast(meal) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = stringResource(R.string.cd_save_preset),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onDeleteMeal(meal.id) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_meal),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroPill(
    label: String,
    value: Double,
    goal: Double,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val ratio = if (goal > 0.0) (value / goal).toFloat().coerceIn(0f, 1f) else 0f
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "${value.roundToInt()}$unit",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Text(
                text = "/ ${goal.roundToInt()}$unit",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NutrientBarRow(
    label: String,
    value: Double,
    goal: Double,
    unit: String,
    decimals: Int = 0,
    isUpperLimit: Boolean = false,
) {
    val safeGoal = goal.coerceAtLeast(0.1)
    val ratio = (value / safeGoal).toFloat().coerceIn(0f, 1f)
    val over = isUpperLimit && value > safeGoal
    val fmt = remember(decimals) { "%.${decimals}f" }
    val valText = String.format(Locale.US, fmt, value)
    val goalText = String.format(Locale.US, fmt, safeGoal)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "$valText / $goalText $unit",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            color = when {
                over -> MaterialTheme.colorScheme.error
                isUpperLimit -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.primary
            },
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
private fun NutritionLogAndScanContent(
    state: NutritionUiState,
    onOpenScanner: () -> Unit,
    onLookupBarcode: (String) -> Unit,
    onSearchFood: (String) -> Unit,
    onSelectProduct: (OffFoodProduct?) -> Unit,
    onLogProduct: (OffFoodProduct, Double, Boolean) -> Unit,
    onLogManualMeal: (String, Double, Double, Double, Double, Double, Double, Boolean) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var manualKcal by remember { mutableStateOf("") }
    var manualProtein by remember { mutableStateOf("") }
    var manualCarbs by remember { mutableStateOf("") }
    var manualFat by remember { mutableStateOf("") }
    var manualFiber by remember { mutableStateOf("") }
    var manualSugar by remember { mutableStateOf("") }
    var saveManualAsBreakfast by remember { mutableStateOf(false) }

    // Camera Barcode Scan CTA
    Button(
        onClick = onOpenScanner,
        modifier = Modifier.fillMaxWidth().testTag("launch_barcode_scanner_button"),
    ) {
        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Scan barcode (Open Food Facts)")
    }

    // Search food name OR barcode
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search food or EAN barcode") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("off_search_input"),
        )
        FilledTonalButton(
            onClick = {
                val trimmed = searchQuery.trim()
                if (trimmed.all { it.isDigit() } && trimmed.length >= 6) {
                    onLookupBarcode(trimmed)
                } else if (trimmed.length >= 2) {
                    onSearchFood(trimmed)
                }
            },
            enabled = searchQuery.trim().length >= 2 && !state.isLookingUpFood,
            modifier = Modifier.testTag("off_search_button"),
        ) {
            Text("Find")
        }
    }

    if (state.isLookingUpFood) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Querying Open Food Facts…", style = MaterialTheme.typography.bodySmall)
        }
    }

    state.foodError?.let { err ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
        ) {
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    // Selected / Scanned product preview card
    state.scannedProduct?.let { prod ->
        var servingText by remember(prod.barcode, prod.name) {
            mutableStateOf(prod.defaultServingGrams.roundToInt().toString())
        }
        val grams = servingText.toDoubleOrNull()?.coerceIn(1.0, 5000.0) ?: 100.0
        val factor = grams / 100.0

        Surface(
            modifier = Modifier.fillMaxWidth().testTag("off_product_preview"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prod.name, style = MaterialTheme.typography.titleMedium)
                        val meta = listOfNotNull(
                            prod.brand,
                            prod.nutriscore?.let { "Nutri-Score $it" },
                            prod.barcode.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(onClick = { onSelectProduct(null) }) { Text("Clear") }
                }

                OutlinedTextField(
                    value = servingText,
                    onValueChange = { servingText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Portion (grams)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "${(prod.caloriesPer100g * factor).roundToInt()} kcal · " +
                        "P ${(prod.proteinPer100g * factor).roundToInt()}g · " +
                        "C ${(prod.carbsPer100g * factor).roundToInt()}g · " +
                        "F ${(prod.fatPer100g * factor).roundToInt()}g · " +
                        "Fiber ${(prod.fiberPer100g * factor).roundToInt()}g",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                )

                val microHighlights = listOfNotNull(
                    (prod.vitaminCMgPer100g * factor).takeIf { it >= 0.5 }?.let { "Vit C ${it.roundToInt()}mg" },
                    (prod.vitaminDMcgPer100g * factor).takeIf { it >= 0.2 }?.let { "Vit D ${String.format(Locale.US, "%.1f", it)}µg" },
                    (prod.calciumMgPer100g * factor).takeIf { it >= 5.0 }?.let { "Ca ${it.roundToInt()}mg" },
                    (prod.ironMgPer100g * factor).takeIf { it >= 0.3 }?.let { "Fe ${String.format(Locale.US, "%.1f", it)}mg" },
                    (prod.magnesiumMgPer100g * factor).takeIf { it >= 5.0 }?.let { "Mg ${it.roundToInt()}mg" },
                )
                if (microHighlights.isNotEmpty()) {
                    Text(
                        text = microHighlights.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onLogProduct(prod, grams, false) },
                        modifier = Modifier.weight(1f).testTag("log_scanned_product_button"),
                    ) {
                        Text("Log meal")
                    }
                    FilledTonalButton(
                        onClick = { onLogProduct(prod, grams, true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Log & Breakfast")
                    }
                }
            }
        }
    }

    // Search results list
    if (state.searchResults.isNotEmpty() && state.scannedProduct == null) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.searchResults.forEach { item ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectProduct(item) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            item.brand?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = "${item.caloriesPer100g.roundToInt()} kcal/100g",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    HorizontalDivider()

    // Manual quick meal form
    Text("Manual entry / Standard-Frühstück", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
    OutlinedTextField(
        value = manualName,
        onValueChange = { if (it.length <= 80) manualName = it },
        label = { Text("Meal name (e.g. Oats, Skyr & Berries)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("manual_meal_name_input"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = manualKcal,
            onValueChange = { manualKcal = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
            label = { Text("kcal") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("manual_meal_kcal_input"),
        )
        OutlinedTextField(
            value = manualProtein,
            onValueChange = { manualProtein = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Protein (g)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = manualCarbs,
            onValueChange = { manualCarbs = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Carbs (g)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = manualFat,
            onValueChange = { manualFat = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Fat (g)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = manualFiber,
            onValueChange = { manualFiber = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Fiber (g)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = manualSugar,
            onValueChange = { manualSugar = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Sugar (g)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { saveManualAsBreakfast = !saveManualAsBreakfast },
    ) {
        Checkbox(
            checked = saveManualAsBreakfast,
            onCheckedChange = { saveManualAsBreakfast = it },
        )
        Text("Save as 1-tap Standard-Frühstück", style = MaterialTheme.typography.bodySmall)
    }
    FilledTonalButton(
        onClick = {
            val kcal = manualKcal.toDoubleOrNull() ?: 0.0
            if (manualName.isNotBlank() && kcal > 0.0) {
                onLogManualMeal(
                    manualName.trim(),
                    kcal,
                    manualProtein.toDoubleOrNull() ?: 0.0,
                    manualCarbs.toDoubleOrNull() ?: 0.0,
                    manualFat.toDoubleOrNull() ?: 0.0,
                    manualFiber.toDoubleOrNull() ?: 0.0,
                    manualSugar.toDoubleOrNull() ?: 0.0,
                    saveManualAsBreakfast,
                )
            }
        },
        enabled = manualName.isNotBlank() && (manualKcal.toDoubleOrNull() ?: 0.0) > 0.0,
        modifier = Modifier.fillMaxWidth().testTag("save_manual_meal_button"),
    ) {
        Text("Save & log meal")
    }
}

@Composable
private fun GeminiNutritionGoalContent(
    goals: NutritionGoalsEntity,
    isCalculating: Boolean,
    errorMessage: String?,
    onCalculate: (NutritionProfileInput) -> Unit,
) {
    var ageText by remember(goals.ageYears) { mutableStateOf(goals.ageYears.toString()) }
    var heightText by remember(goals.heightCm) { mutableStateOf(goals.heightCm.toString()) }
    var weightText by remember(goals.weightKg) { mutableStateOf(goals.weightKg.roundToInt().toString()) }
    var sex by remember(goals.sex) { mutableStateOf(goals.sex) }
    var activity by remember(goals.activityLevel) { mutableStateOf(goals.activityLevel) }
    var goalMode by remember(goals.goalMode) { mutableStateOf(goals.goalMode) }

    Text(
        text = "Let Gemini estimate your daily calories, macros, and vitamin/mineral targets based on your profile.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = ageText,
            onValueChange = { ageText = it.filter { c -> c.isDigit() }.take(3) },
            label = { Text("Age") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = heightText,
            onValueChange = { heightText = it.filter { c -> c.isDigit() }.take(3) },
            label = { Text("Height (cm)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = weightText,
            onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
            label = { Text("Weight (kg)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }

    Text("Sex", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("MALE" to "Male", "FEMALE" to "Female", "OTHER" to "Other").forEach { (key, label) ->
            FilterChip(selected = sex == key, onClick = { sex = key }, label = { Text(label) })
        }
    }

    Text("Activity level", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(
            listOf(
                "SEDENTARY" to "Sedentary",
                "LIGHT" to "Light (1–2x)",
                "MODERATE" to "Moderate (3–4x)",
                "ACTIVE" to "Active (5–6x)",
                "ATHLETE" to "Athlete",
            ),
        ) { (key, label) ->
            FilterChip(selected = activity == key, onClick = { activity = key }, label = { Text(label) })
        }
    }

    Text("Goal", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("CUT" to "Cut", "MAINTAIN" to "Maintain", "BULK" to "Build muscle").forEach { (key, label) ->
            FilterChip(selected = goalMode == key, onClick = { goalMode = key }, label = { Text(label) })
        }
    }

    Button(
        onClick = {
            onCalculate(
                NutritionProfileInput(
                    ageYears = (ageText.toIntOrNull() ?: 18).coerceIn(13, 100),
                    heightCm = (heightText.toIntOrNull() ?: 178).coerceIn(120, 230),
                    weightKg = (weightText.toDoubleOrNull() ?: 72.0).coerceIn(35.0, 250.0),
                    sex = sex,
                    activityLevel = activity,
                    goalMode = goalMode,
                ),
            )
        },
        enabled = !isCalculating,
        modifier = Modifier.fillMaxWidth().testTag("calculate_gemini_goals_button"),
    ) {
        if (isCalculating) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
            Text("Calculating with Gemini…")
        } else {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Calculate targets with Gemini")
        }
    }

    errorMessage?.let { err ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
        ) {
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    if (!goals.aiReasoning.isNullOrBlank()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Gemini Estimate · ${goals.caloriesKcal.roundToInt()} kcal / day",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "P ${goals.proteinG.roundToInt()}g · C ${goals.carbsG.roundToInt()}g · F ${goals.fatG.roundToInt()}g · Fiber ${goals.fiberG.roundToInt()}g",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = goals.aiReasoning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                )
            }
        }
    }
}
