package com.example.domain

import com.example.data.model.GradeCategory
import com.example.data.model.GradeEntry
import com.example.data.model.GradingScale
import com.example.data.model.Subject
import java.util.Locale

data class CategoryBreakdown(
    val category: GradeCategory,
    val weightPercent: Int,
    val average: Double?,
    val count: Int,
)

data class SubjectSummary(
    val subject: Subject,
    val weightedAverage: Double?,
    val gradeCount: Int,
    val categories: List<CategoryBreakdown>,
    val normalizedQuality: Float, // 0f (worst) .. 1f (best)
    val belowTarget: Boolean,
)

data class WhatIfResult(
    val requiredScore: Double,
    val isAchievable: Boolean,
    val projectedAverageWithSample: Double?,
)

/**
 * Notan-inspired multi-scale weighted grade calculation engine.
 * Supports lower-is-better (German 1.0–6.0) and higher-is-better scales cleanly.
 */
object GradeCalculator {

    fun summarizeSubject(
        subject: Subject,
        grades: List<GradeEntry>,
        scale: GradingScale,
    ): SubjectSummary {
        val subjectGrades = grades.filter { it.subjectId == subject.id }
        val categoryWeights = mapOf(
            GradeCategory.WRITTEN to subject.writtenWeight.toInt(),
            GradeCategory.ORAL to subject.oralWeight.toInt(),
            GradeCategory.HOMEWORK to subject.homeworkWeight.toInt(),
        )

        val breakdowns = GradeCategory.entries.map { cat ->
            val catGrades = subjectGrades.filter { it.categoryEnum == cat }
            val avg = weightedMean(catGrades.map { it.score to it.entryWeight })
            CategoryBreakdown(
                category = cat,
                weightPercent = categoryWeights[cat] ?: 0,
                average = avg,
                count = catGrades.size,
            )
        }

        val activeCatPairs = breakdowns
            .filter { it.average != null && it.weightPercent > 0 }
            .map { it.average!! to it.weightPercent.toDouble() }

        val finalAvg = when {
            activeCatPairs.isNotEmpty() -> weightedMean(activeCatPairs)
            subjectGrades.isNotEmpty() -> weightedMean(subjectGrades.map { it.score to it.entryWeight })
            else -> null
        }

        val quality = if (finalAvg != null) normalizeScore(finalAvg, scale) else 0f
        val belowTarget = if (finalAvg != null) {
            isWorseThanTarget(finalAvg, subject.targetGrade, scale)
        } else {
            false
        }

        return SubjectSummary(
            subject = subject,
            weightedAverage = finalAvg,
            gradeCount = subjectGrades.size,
            categories = breakdowns,
            normalizedQuality = quality,
            belowTarget = belowTarget,
        )
    }

    fun overallAverage(summaries: List<SubjectSummary>): Double? {
        val pairs = summaries
            .filter { it.weightedAverage != null && it.subject.creditWeight > 0.0 }
            .map { it.weightedAverage!! to it.subject.creditWeight }
        return weightedMean(pairs)
    }

    fun normalizeScore(score: Double, scale: GradingScale): Float {
        val span = (scale.maxScore - scale.minScore).coerceAtLeast(0.001)
        val clamped = score.coerceIn(scale.minScore, scale.maxScore)
        val ratio = ((clamped - scale.minScore) / span).toFloat()
        return if (scale.lowerIsBetter) (1f - ratio) else ratio
    }

    fun isWorseThanTarget(current: Double, target: Double, scale: GradingScale): Boolean {
        val epsilon = 0.005
        return if (scale.lowerIsBetter) {
            current > target + epsilon
        } else {
            current < target - epsilon
        }
    }

    fun formatScore(score: Double?, scale: GradingScale): String {
        if (score == null) return "—"
        val pattern = "%.${scale.decimals}f"
        val formatted = String.format(Locale.US, pattern, score)
        return when (scale) {
            GradingScale.PERCENT_100 -> "$formatted%"
            GradingScale.DE_ABITUR_15 -> "$formatted pts"
            else -> formatted
        }
    }

    /**
     * Calculates what score is required on the next assignment in [category] (with weight [nextWeight])
     * to reach [targetAverage], plus the projected average if the student gets [hypotheticalScore].
     */
    fun simulateWhatIf(
        subject: Subject,
        grades: List<GradeEntry>,
        category: GradeCategory,
        nextWeight: Double,
        hypotheticalScore: Double,
        targetAverage: Double,
        scale: GradingScale,
    ): WhatIfResult {
        val safeNextWeight = nextWeight.coerceAtLeast(0.1)
        val subjectGrades = grades.filter { it.subjectId == subject.id }

        // Project average with hypothetical score directly using summarizeSubject
        val hypotheticalEntry = GradeEntry(
            id = "_sim_",
            subjectId = subject.id,
            title = "Simulated",
            category = category.name,
            score = hypotheticalScore.coerceIn(scale.minScore, scale.maxScore),
            entryWeight = safeNextWeight,
        )
        val projected = summarizeSubject(subject, subjectGrades + hypotheticalEntry, scale).weightedAverage

        // Solve required score for targetAverage inside the chosen category
        val catWeights = mapOf(
            GradeCategory.WRITTEN to subject.writtenWeight.toDouble(),
            GradeCategory.ORAL to subject.oralWeight.toDouble(),
            GradeCategory.HOMEWORK to subject.homeworkWeight.toDouble(),
        )
        val chosenCatWeight = catWeights[category] ?: 0.0
        val otherWeightedSum: Double
        val otherWeightTotal: Double

        if (chosenCatWeight > 0.0) {
            var s = 0.0
            var w = 0.0
            GradeCategory.entries.filter { it != category }.forEach { other ->
                val cw = catWeights[other] ?: 0.0
                val avg = weightedMean(subjectGrades.filter { it.categoryEnum == other }.map { it.score to it.entryWeight })
                if (cw > 0.0 && avg != null) {
                    s += avg * cw
                    w += cw
                }
            }
            otherWeightedSum = s
            otherWeightTotal = w
            val targetCatAvg = (targetAverage * (otherWeightTotal + chosenCatWeight) - otherWeightedSum) / chosenCatWeight
            val existingCat = subjectGrades.filter { it.categoryEnum == category }
            val existingCatSum = existingCat.sumOf { it.score * it.entryWeight }
            val existingCatW = existingCat.sumOf { it.entryWeight }
            val req = (targetCatAvg * (existingCatW + safeNextWeight) - existingCatSum) / safeNextWeight
            val achievable = if (scale.lowerIsBetter) {
                req >= scale.minScore
            } else {
                req <= scale.maxScore
            }
            return WhatIfResult(req, achievable, projected)
        } else {
            val sum = subjectGrades.sumOf { it.score * it.entryWeight }
            val totalW = subjectGrades.sumOf { it.entryWeight }
            val req = (targetAverage * (totalW + safeNextWeight) - sum) / safeNextWeight
            val achievable = if (scale.lowerIsBetter) req >= scale.minScore else req <= scale.maxScore
            return WhatIfResult(req, achievable, projected)
        }
    }

    private fun weightedMean(pairs: List<Pair<Double, Double>>): Double? {
        val totalWeight = pairs.sumOf { it.second }
        if (totalWeight <= 0.0) return null
        return pairs.sumOf { it.first * it.second } / totalWeight
    }
}
