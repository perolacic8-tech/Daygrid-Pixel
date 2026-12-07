package com.example.data.nutrition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Per-100g nutrition product retrieved from the free Open Food Facts API.
 */
data class OffFoodProduct(
    val barcode: String,
    val name: String,
    val brand: String?,
    val defaultServingGrams: Double,
    val nutriscore: String?,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val saturatedFatPer100g: Double,
    val fiberPer100g: Double,
    val sugarPer100g: Double,
    val sodiumMgPer100g: Double,
    val vitaminAMcgPer100g: Double,
    val vitaminCMgPer100g: Double,
    val vitaminDMcgPer100g: Double,
    val vitaminEMgPer100g: Double,
    val vitaminB12McgPer100g: Double,
    val calciumMgPer100g: Double,
    val ironMgPer100g: Double,
    val potassiumMgPer100g: Double,
    val magnesiumMgPer100g: Double,
) {
    fun toMealLog(userId: String, epochDay: Long, servingGrams: Double): MealLogEntity {
        val f = (servingGrams.coerceIn(1.0, 5000.0)) / 100.0
        return MealLogEntity(
            userId = userId,
            dateEpochDay = epochDay,
            name = name,
            brand = brand,
            barcode = barcode.ifBlank { null },
            servingGrams = servingGrams,
            caloriesKcal = caloriesPer100g * f,
            proteinG = proteinPer100g * f,
            carbsG = carbsPer100g * f,
            fatG = fatPer100g * f,
            saturatedFatG = saturatedFatPer100g * f,
            fiberG = fiberPer100g * f,
            sugarG = sugarPer100g * f,
            sodiumMg = sodiumMgPer100g * f,
            vitaminAMcg = vitaminAMcgPer100g * f,
            vitaminCMg = vitaminCMgPer100g * f,
            vitaminDMcg = vitaminDMcgPer100g * f,
            vitaminEMg = vitaminEMgPer100g * f,
            vitaminB12Mcg = vitaminB12McgPer100g * f,
            calciumMg = calciumMgPer100g * f,
            ironMg = ironMgPer100g * f,
            potassiumMg = potassiumMgPer100g * f,
            magnesiumMg = magnesiumMgPer100g * f,
        )
    }

    fun toPreset(userId: String, servingGrams: Double, isDefaultBreakfast: Boolean): MealPresetEntity {
        val f = (servingGrams.coerceIn(1.0, 5000.0)) / 100.0
        return MealPresetEntity(
            userId = userId,
            name = name,
            brand = brand,
            barcode = barcode.ifBlank { null },
            servingGrams = servingGrams,
            isDefaultBreakfast = isDefaultBreakfast,
            caloriesKcal = caloriesPer100g * f,
            proteinG = proteinPer100g * f,
            carbsG = carbsPer100g * f,
            fatG = fatPer100g * f,
            saturatedFatG = saturatedFatPer100g * f,
            fiberG = fiberPer100g * f,
            sugarG = sugarPer100g * f,
            sodiumMg = sodiumMgPer100g * f,
            vitaminAMcg = vitaminAMcgPer100g * f,
            vitaminCMg = vitaminCMgPer100g * f,
            vitaminDMcg = vitaminDMcgPer100g * f,
            vitaminEMg = vitaminEMgPer100g * f,
            vitaminB12Mcg = vitaminB12McgPer100g * f,
            calciumMg = calciumMgPer100g * f,
            ironMg = ironMgPer100g * f,
            potassiumMg = potassiumMgPer100g * f,
            magnesiumMg = magnesiumMgPer100g * f,
        )
    }
}

/**
 * Zero-key client for the free Open Food Facts public API (barcode lookup & product search).
 */
class OpenFoodFactsClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    private val userAgent = "DaygridAndroid/1.0 (https://openfoodfacts.org)"

    suspend fun lookupBarcode(rawBarcode: String): Result<OffFoodProduct> = withContext(Dispatchers.IO) {
        val code = rawBarcode.trim().filter { it.isDigit() }
        if (code.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid EAN/UPC barcode."))
        }
        try {
            val url = "https://world.openfoodfacts.org/api/v2/product/$code.json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Open Food Facts returned HTTP ${resp.code}"),
                    )
                }
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                if (root.optInt("status", 0) != 1) {
                    return@withContext Result.failure(
                        NoSuchElementException("Product $code not found on Open Food Facts."),
                    )
                }
                val prod = root.optJSONObject("product")
                    ?: return@withContext Result.failure(NoSuchElementException("Empty product payload."))
                Result.success(parseProduct(prod, code))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchProducts(query: String): Result<List<OffFoodProduct>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://world.openfoodfacts.org/cgi/search.pl" +
                "?search_terms=$encoded&search_simple=1&action=process&json=1&page_size=8"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Food search returned HTTP ${resp.code}"),
                    )
                }
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val arr = root.optJSONArray("products") ?: return@withContext Result.success(emptyList())
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val prod = arr.optJSONObject(i) ?: continue
                        val parsed = parseProduct(prod, prod.optString("code", ""))
                        if (parsed.name.isNotBlank() && parsed.caloriesPer100g >= 0.0) {
                            add(parsed)
                        }
                    }
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseProduct(prod: JSONObject, fallbackCode: String): OffFoodProduct {
        val name = prod.optString("product_name_de").takeIf { it.isNotBlank() }
            ?: prod.optString("product_name").takeIf { it.isNotBlank() }
            ?: prod.optString("generic_name").takeIf { it.isNotBlank() }
            ?: "Unknown product"
        val brand = prod.optString("brands").split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
        val serving = prod.optDouble("serving_quantity", Double.NaN)
            .takeIf { !it.isNaN() && it in 5.0..2000.0 } ?: 100.0
        val nutriscore = prod.optString("nutriscore_grade")
            .trim()
            .uppercase()
            .takeIf { it in setOf("A", "B", "C", "D", "E") }

        val n = prod.optJSONObject("nutriments") ?: JSONObject()
        val kcal = n.optPositive("energy-kcal_100g")
            ?: n.optPositive("energy-kcal")
            ?: n.optPositive("energy-kj_100g")?.div(4.184)
            ?: 0.0

        // Open Food Facts stores standard *_100g micronutrients in GRAMS; convert cleanly using *_unit when present.
        return OffFoodProduct(
            barcode = prod.optString("code", fallbackCode),
            name = name.trim().take(120),
            brand = brand?.take(80),
            defaultServingGrams = serving,
            nutriscore = nutriscore,
            caloriesPer100g = kcal,
            proteinPer100g = n.optPositive("proteins_100g") ?: 0.0,
            carbsPer100g = n.optPositive("carbohydrates_100g") ?: 0.0,
            fatPer100g = n.optPositive("fat_100g") ?: 0.0,
            saturatedFatPer100g = n.optPositive("saturated-fat_100g") ?: 0.0,
            fiberPer100g = n.optPositive("fiber_100g") ?: 0.0,
            sugarPer100g = n.optPositive("sugars_100g") ?: 0.0,
            sodiumMgPer100g = n.readToMg("sodium") ?: (n.optPositive("salt_100g")?.times(393.0) ?: 0.0),
            vitaminAMcgPer100g = n.readToMcg("vitamin-a") ?: 0.0,
            vitaminCMgPer100g = n.readToMg("vitamin-c") ?: 0.0,
            vitaminDMcgPer100g = n.readToMcg("vitamin-d") ?: 0.0,
            vitaminEMgPer100g = n.readToMg("vitamin-e") ?: 0.0,
            vitaminB12McgPer100g = n.readToMcg("vitamin-b12") ?: 0.0,
            calciumMgPer100g = n.readToMg("calcium") ?: 0.0,
            ironMgPer100g = n.readToMg("iron") ?: 0.0,
            potassiumMgPer100g = n.readToMg("potassium") ?: 0.0,
            magnesiumMgPer100g = n.readToMg("magnesium") ?: 0.0,
        )
    }

    private fun JSONObject.optPositive(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN() || v < 0.0) null else v
    }

    private fun JSONObject.readToMg(baseKey: String): Double? {
        val raw = optPositive("${baseKey}_100g") ?: return null
        val unit = optString("${baseKey}_unit", "g").lowercase().trim()
        return when (unit) {
            "mg" -> if (raw < 0.5) raw * 1000.0 else raw
            "µg", "ug", "mcg" -> raw / 1000.0
            else -> raw * 1000.0 // OFF canonical *_100g is in grams
        }
    }

    private fun JSONObject.readToMcg(baseKey: String): Double? {
        val raw = optPositive("${baseKey}_100g") ?: return null
        val unit = optString("${baseKey}_unit", "g").lowercase().trim()
        return when (unit) {
            "µg", "ug", "mcg" -> if (raw < 0.01) raw * 1_000_000.0 else raw
            "mg" -> if (raw < 0.01) raw * 1_000_000.0 else raw * 1000.0
            else -> raw * 1_000_000.0 // OFF canonical *_100g is in grams
        }
    }
}
