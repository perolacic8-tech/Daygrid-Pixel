package com.example.ai

import android.util.Log
import com.example.data.model.DateUtils
import com.example.data.model.EventType
import com.example.data.model.TaskPriority
import com.example.data.model.TimelineBlock
import com.example.data.weather.WeatherSnapshot
import com.example.domain.GradeCalculator
import com.example.ui.HubSnapshot
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "DaygridAiCoach"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class SuggestedTaskPlan(
    val title: String,
    val priority: TaskPriority,
    val durationMin: Int,
    val dueOffsetDays: Int?,
    val subjectName: String?,
    val notes: String?,
)

data class CoachChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

data class ParsedCalendarBlock(
    val title: String,
    val dayOffset: Int, // 0 = today, 1 = tomorrow, etc.
    val startMin: Int, // minutes from midnight (0..1439)
    val endMin: Int, // minutes from midnight (1..1440)
    val eventType: EventType,
    val location: String?,
    val subjectName: String?,
)

data class ParsedScheduleResult(
    val summary: String,
    val events: List<ParsedCalendarBlock>,
    val tasks: List<SuggestedTaskPlan>,
)

data class NutritionProfileInput(
    val ageYears: Int,
    val heightCm: Int,
    val weightKg: Double,
    val sex: String,
    val activityLevel: String,
    val goalMode: String,
)

data class AiNutritionGoalResult(
    val caloriesKcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val sugarMaxG: Double,
    val sodiumMaxMg: Double,
    val vitaminAMcg: Double,
    val vitaminCMg: Double,
    val vitaminDMcg: Double,
    val vitaminEMg: Double,
    val vitaminB12Mcg: Double,
    val calciumMg: Double,
    val ironMg: Double,
    val potassiumMg: Double,
    val magnesiumMg: Double,
    val reasoning: String,
)

/**
 * Gemini-powered daily & academic coach backed by Firebase AI Logic (`Firebase.ai`).
 * Uses lazy `gemini-4-hydrogen` (ThinkingLevel.LOW) with automatic failover to
 * `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) on transient availability errors.
 */
class DaygridAiCoach {

    private val coachSystemInstruction: Content = content {
        text(
            "You are the concise, supportive daily & academic coach inside Daygrid, a student " +
                "planner app on Google Pixel. Give practical, specific advice grounded in the user's " +
                "actual schedule, tasks, grades, and weather provided in context. Keep answers brief " +
                "(under 140 words unless asked for detail), structured with short plain bullet points, " +
                "and never invent fake grades or events that are not in context.",
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coachSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryChatModel by lazy {
        createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val taskPlanSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "One-sentence summary of the proposed tasks."),
            "tasks" to Schema.array(
                description = "1 to 4 concrete, actionable study or daily tasks ready to schedule.",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise task title under 80 characters."),
                        "priority" to Schema.enumeration(
                            values = listOf("URGENT", "HIGH", "MEDIUM", "LOW"),
                            description = "Task priority level.",
                        ),
                        "durationMin" to Schema.integer(description = "Estimated duration in minutes (15 to 120)."),
                        "dueOffsetDays" to Schema.integer(description = "Days from today until due (0 = today, 1 = tomorrow).", nullable = true),
                        "subjectName" to Schema.string(description = "Matching subject name from the user's list if relevant.", nullable = true),
                        "notes" to Schema.string(description = "Brief actionable tip or step.", nullable = true),
                    ),
                    optionalProperties = listOf("dueOffsetDays", "subjectName", "notes"),
                ),
            ),
        ),
    )

    private fun createPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = taskPlanSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryPlanModel by lazy {
        createPlanModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackPlanModel by lazy {
        createPlanModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val naturalScheduleSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Short confirmation message in the user's language."),
            "events" to Schema.array(
                description = "Fixed-time calendar blocks extracted from the sentence (resolve relative chained times like 'danach 45 Min').",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise block title under 80 chars."),
                        "dayOffset" to Schema.integer(description = "Days from today (0 = today, 1 = tomorrow, etc.)."),
                        "startMin" to Schema.integer(description = "Start time in minutes from midnight (e.g. 16:00 = 960)."),
                        "endMin" to Schema.integer(description = "End time in minutes from midnight (must be > startMin). Default 60m if unspecified."),
                        "eventType" to Schema.enumeration(
                            values = listOf("PERSONAL", "EXAM", "STUDY", "DEADLINE"),
                            description = "Category for the calendar block.",
                        ),
                        "location" to Schema.string(description = "Optional room or place.", nullable = true),
                        "subjectName" to Schema.string(description = "Matching subject name if academic.", nullable = true),
                    ),
                    optionalProperties = listOf("location", "subjectName"),
                ),
            ),
            "tasks" to Schema.array(
                description = "Flexible tasks without a specific clock time to be auto-scheduled.",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise task title."),
                        "priority" to Schema.enumeration(values = listOf("URGENT", "HIGH", "MEDIUM", "LOW")),
                        "durationMin" to Schema.integer(description = "Duration in minutes (15..180)."),
                        "dueOffsetDays" to Schema.integer(description = "Days from today until due.", nullable = true),
                        "subjectName" to Schema.string(description = "Matching subject name if relevant.", nullable = true),
                    ),
                    optionalProperties = listOf("dueOffsetDays", "subjectName"),
                ),
            ),
        ),
    )

    private fun createScheduleParserModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = naturalScheduleSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryScheduleParserModel by lazy {
        createScheduleParserModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackScheduleParserModel by lazy {
        createScheduleParserModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val nutritionGoalSchema = Schema.obj(
        properties = mapOf(
            "caloriesKcal" to Schema.integer(description = "Recommended daily energy intake in kcal (1200..6000)."),
            "proteinG" to Schema.integer(description = "Daily protein target in grams."),
            "carbsG" to Schema.integer(description = "Daily carbohydrates target in grams."),
            "fatG" to Schema.integer(description = "Daily fat target in grams."),
            "fiberG" to Schema.integer(description = "Daily dietary fiber target in grams."),
            "sugarMaxG" to Schema.integer(description = "Recommended daily max added/free sugar in grams."),
            "sodiumMaxMg" to Schema.integer(description = "Daily max sodium in milligrams."),
            "vitaminAMcg" to Schema.integer(description = "Daily Vitamin A target in micrograms (RAE)."),
            "vitaminCMg" to Schema.integer(description = "Daily Vitamin C target in milligrams."),
            "vitaminDMcg" to Schema.integer(description = "Daily Vitamin D target in micrograms."),
            "vitaminEMg" to Schema.integer(description = "Daily Vitamin E target in milligrams."),
            "vitaminB12Mcg" to Schema.double(description = "Daily Vitamin B12 target in micrograms."),
            "calciumMg" to Schema.integer(description = "Daily Calcium target in milligrams."),
            "ironMg" to Schema.integer(description = "Daily Iron target in milligrams."),
            "potassiumMg" to Schema.integer(description = "Daily Potassium target in milligrams."),
            "magnesiumMg" to Schema.integer(description = "Daily Magnesium target in milligrams."),
            "reasoning" to Schema.string(description = "2 concise sentences explaining the Mifflin-St Jeor estimate and macro split."),
        ),
    )

    private fun createNutritionGoalModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = nutritionGoalSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryNutritionGoalModel by lazy {
        createNutritionGoalModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackNutritionGoalModel by lazy {
        createNutritionGoalModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Streams a multi-turn coaching reply grounded in the user's current Daygrid state.
     */
    suspend fun streamReply(
        userPrompt: String,
        priorHistory: List<Content>,
        contextBlock: String,
        onResetStream: () -> Unit,
        onDelta: (accumulatedText: String) -> Unit,
    ): String {
        val enrichedPrompt = if (priorHistory.isEmpty()) {
            "$contextBlock\n\nUser request: $userPrompt"
        } else {
            "Updated snapshot:\n$contextBlock\n\nUser request: $userPrompt"
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            onResetStream()
            val chat = model.startChat(history = priorHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    /**
     * Generates 1–4 structured tasks ready to be auto-scheduled by AutoSchedulerEngine.
     */
    suspend fun generateStructuredTaskPlan(
        goalPrompt: String,
        contextBlock: String,
    ): Pair<String, List<SuggestedTaskPlan>> {
        val prompt = buildString {
            appendLine(contextBlock)
            appendLine()
            appendLine("Break down the following student goal into 1 to 4 concrete tasks that can be time-blocked on their calendar:")
            appendLine(goalPrompt)
        }

        val jsonString = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty task plan.")
        }

        val root = JSONObject(jsonString)
        val summary = root.optString("summary", "Suggested study plan:")
        val array = root.getJSONArray("tasks")
        val plans = (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            SuggestedTaskPlan(
                title = item.getString("title").trim().take(120),
                priority = TaskPriority.safeValueOf(item.optString("priority", "MEDIUM")),
                durationMin = item.optInt("durationMin", 45).coerceIn(15, 180),
                dueOffsetDays = if (item.has("dueOffsetDays") && !item.isNull("dueOffsetDays")) {
                    item.optInt("dueOffsetDays", 1).coerceIn(0, 14)
                } else {
                    null
                },
                subjectName = if (item.has("subjectName") && !item.isNull("subjectName")) {
                    item.optString("subjectName").trim().ifBlank { null }
                } else {
                    null
                },
                notes = if (item.has("notes") && !item.isNull("notes")) {
                    item.optString("notes").trim().ifBlank { null }
                } else {
                    null
                },
            )
        }
        return summary to plans
    }

    /**
     * Parses a spoken or typed natural-language sentence (German or English, e.g.
     * "Morgen 16 Uhr Gym, danach 45 Min Mathe lernen") into concrete calendar blocks
     * and optional flexible tasks ready to insert directly into Daygrid.
     */
    suspend fun parseNaturalSchedule(
        utterance: String,
        contextBlock: String,
    ): ParsedScheduleResult {
        val prompt = buildString {
            appendLine(contextBlock)
            appendLine()
            appendLine("Parse the user's natural-language scheduling sentence (may be German or English) into exact calendar blocks and/or flexible tasks.")
            appendLine("Rules:")
            appendLine("- If a block has a time (e.g. '16 Uhr', '4pm') or follows immediately after another ('danach 45 Min', 'then 30m'), put it in `events` with sequential `startMin`/`endMin`.")
            appendLine("- Default duration for an unspecified workout/event is 60 minutes.")
            appendLine("- Resolve 'heute'/'today' = dayOffset 0, 'morgen'/'tomorrow' = dayOffset 1, 'übermorgen' = dayOffset 2, or weekday names relative to today's date in context.")
            appendLine("- Only put items without a clock time (or chained time) into `tasks`.")
            appendLine()
            appendLine("User sentence: $utterance")
        }

        val jsonString = runWithFallback(primaryScheduleParserModel, fallbackScheduleParserModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty schedule response.")
        }

        val root = JSONObject(jsonString)
        val summary = root.optString("summary", "Schedule parsed.")
        val eventsArr = root.optJSONArray("events")
        val parsedEvents = buildList {
            if (eventsArr != null) {
                for (i in 0 until eventsArr.length()) {
                    val obj = eventsArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim().take(120)
                    if (title.isEmpty()) continue
                    val start = obj.optInt("startMin", 960).coerceIn(0, 1410)
                    val end = obj.optInt("endMin", start + 60).coerceIn(start + 15, 1440)
                    add(
                        ParsedCalendarBlock(
                            title = title,
                            dayOffset = obj.optInt("dayOffset", 0).coerceIn(0, 60),
                            startMin = start,
                            endMin = end,
                            eventType = EventType.safeValueOf(obj.optString("eventType", "PERSONAL")),
                            location = obj.optString("location").takeIf { !obj.isNull("location") && it.isNotBlank() }?.take(120),
                            subjectName = obj.optString("subjectName").takeIf { !obj.isNull("subjectName") && it.isNotBlank() },
                        ),
                    )
                }
            }
        }
        val tasksArr = root.optJSONArray("tasks")
        val parsedTasks = buildList {
            if (tasksArr != null) {
                for (i in 0 until tasksArr.length()) {
                    val obj = tasksArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim().take(120)
                    if (title.isEmpty()) continue
                    add(
                        SuggestedTaskPlan(
                            title = title,
                            priority = TaskPriority.safeValueOf(obj.optString("priority", "MEDIUM")),
                            durationMin = obj.optInt("durationMin", 45).coerceIn(15, 180),
                            dueOffsetDays = if (obj.has("dueOffsetDays") && !obj.isNull("dueOffsetDays")) {
                                obj.optInt("dueOffsetDays", 1).coerceIn(0, 30)
                            } else {
                                null
                            },
                            subjectName = obj.optString("subjectName").takeIf { !obj.isNull("subjectName") && it.isNotBlank() },
                            notes = null,
                        ),
                    )
                }
            }
        }
        return ParsedScheduleResult(summary = summary, events = parsedEvents, tasks = parsedTasks)
    }

    /**
     * Calculates personalized daily calories, macronutrients, and key vitamin/mineral targets
     * using evidence-based guidelines (Mifflin-St Jeor + D-A-CH / RDA reference values).
     */
    suspend fun calculateNutritionGoals(
        profile: NutritionProfileInput,
    ): AiNutritionGoalResult {
        val prompt = buildString {
            appendLine("Calculate realistic daily nutrition targets using Mifflin-St Jeor TDEE and D-A-CH / RDA micronutrient reference values.")
            appendLine("This is a general wellness estimate, not medical advice.")
            appendLine("Profile:")
            appendLine("- Age: ${profile.ageYears} years")
            appendLine("- Height: ${profile.heightCm} cm")
            appendLine("- Weight: ${profile.weightKg} kg")
            appendLine("- Sex: ${profile.sex}")
            appendLine("- Activity level: ${profile.activityLevel}")
            appendLine("- Goal: ${profile.goalMode} (CUT = moderate deficit, MAINTAIN = maintenance, BULK = lean surplus)")
            appendLine("Keep macro kcal aligned with total caloriesKcal.")
        }

        val jsonString = runWithFallback(primaryNutritionGoalModel, fallbackNutritionGoalModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty nutrition goal estimate.")
        }

        val r = JSONObject(jsonString)
        return AiNutritionGoalResult(
            caloriesKcal = r.optDouble("caloriesKcal", 2200.0).coerceIn(1100.0, 8000.0),
            proteinG = r.optDouble("proteinG", 130.0).coerceIn(40.0, 400.0),
            carbsG = r.optDouble("carbsG", 250.0).coerceIn(40.0, 900.0),
            fatG = r.optDouble("fatG", 70.0).coerceIn(25.0, 250.0),
            fiberG = r.optDouble("fiberG", 30.0).coerceIn(15.0, 80.0),
            sugarMaxG = r.optDouble("sugarMaxG", 50.0).coerceIn(15.0, 120.0),
            sodiumMaxMg = r.optDouble("sodiumMaxMg", 2300.0).coerceIn(1200.0, 4000.0),
            vitaminAMcg = r.optDouble("vitaminAMcg", 900.0).coerceIn(400.0, 2000.0),
            vitaminCMg = r.optDouble("vitaminCMg", 95.0).coerceIn(45.0, 500.0),
            vitaminDMcg = r.optDouble("vitaminDMcg", 20.0).coerceIn(10.0, 100.0),
            vitaminEMg = r.optDouble("vitaminEMg", 15.0).coerceIn(8.0, 100.0),
            vitaminB12Mcg = r.optDouble("vitaminB12Mcg", 4.0).coerceIn(1.5, 25.0),
            calciumMg = r.optDouble("calciumMg", 1000.0).coerceIn(600.0, 2000.0),
            ironMg = r.optDouble("ironMg", 11.0).coerceIn(6.0, 35.0),
            potassiumMg = r.optDouble("potassiumMg", 3500.0).coerceIn(2000.0, 6000.0),
            magnesiumMg = r.optDouble("magnesiumMg", 400.0).coerceIn(200.0, 800.0),
            reasoning = r.optString("reasoning", "Estimated from your profile using Mifflin-St Jeor and standard daily reference values."),
        )
    }

    companion object {
        fun buildContextSummary(
            snapshot: HubSnapshot,
            weather: WeatherSnapshot?,
        ): String {
            val today = DateUtils.todayEpochDay()
            val scale = snapshot.settings.scaleEnum
            val todayBlocks = snapshot.timelineForDay(today)
            val activeTasks = snapshot.tasks.filter { !it.completed }
            val upcomingExams = snapshot.events
                .filter { it.typeEnum == EventType.EXAM && it.dateEpochDay >= today }
                .sortedBy { it.dateEpochDay }
                .take(5)

            return buildString {
                appendLine("=== DAYGRID LIVE CONTEXT ===")
                appendLine("Date: ${DateUtils.fullDateLabel(today)} (Now: ${DateUtils.formatMinutes(DateUtils.nowMinuteOfDay())})")
                appendLine("Active window: ${DateUtils.formatTimeRange(snapshot.settings.workDayStartMin.toInt(), snapshot.settings.workDayEndMin.toInt())}, buffer ${snapshot.settings.bufferMin}m")
                appendLine("Grading scale: ${scale.label} (${if (scale.lowerIsBetter) "lower is better" else "higher is better"})")
                if (weather != null) {
                    val temp = weather.displayTemp(weather.currentTempC, snapshot.settings.useFahrenheit)
                    appendLine("Weather (${weather.cityName}): $temp, ${weather.conditionLabel}, rain chance ${weather.precipChance}%")
                }
                appendLine("Today's timeline (${todayBlocks.size} blocks):")
                if (todayBlocks.isEmpty()) {
                    appendLine("- No classes, events, or tasks scheduled yet today.")
                } else {
                    todayBlocks.take(10).forEach { b ->
                        val kind = when (b) {
                            is TimelineBlock.ClassBlock -> "Class"
                            is TimelineBlock.EventBlock -> b.event.typeEnum.label
                            is TimelineBlock.TaskBlock -> if (b.task.completed) "Task (done)" else "Task"
                        }
                        appendLine("- ${DateUtils.formatTimeRange(b.startMin, b.endMin)} [$kind] ${b.title}")
                    }
                }
                appendLine("Open tasks (${activeTasks.size}):")
                activeTasks.take(10).forEach { t ->
                    val due = t.dueEpochDay?.let { DateUtils.relativeDayLabel(it, today) } ?: "no deadline"
                    val slot = if (t.hasScheduledSlot) "scheduled" else "NEEDS SLOT"
                    appendLine("- ${t.title} (${t.priorityEnum.label}, ${t.durationMin}m, due $due, $slot)")
                }
                appendLine("Subjects & weighted averages (overall: ${GradeCalculator.formatScore(snapshot.overallAverage, scale)}):")
                if (snapshot.subjectSummaries.isEmpty()) {
                    appendLine("- No subjects added yet.")
                } else {
                    snapshot.subjectSummaries.forEach { s ->
                        val flag = if (s.belowTarget) " [BELOW TARGET]" else ""
                        appendLine("- ${s.subject.name}: avg ${GradeCalculator.formatScore(s.weightedAverage, scale)} vs target ${GradeCalculator.formatScore(s.subject.targetGrade, scale)}$flag")
                    }
                }
                if (upcomingExams.isNotEmpty()) {
                    appendLine("Upcoming exams:")
                    upcomingExams.forEach { e ->
                        appendLine("- ${e.title} on ${DateUtils.shortDateLabel(e.dateEpochDay)}")
                    }
                }
            }
        }
    }
}
