package com.example.data.nutrition

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "meal_logs")
data class MealLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val dateEpochDay: Long,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val servingGrams: Double = 100.0,
    val caloriesKcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val saturatedFatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val vitaminAMcg: Double = 0.0,
    val vitaminCMg: Double = 0.0,
    val vitaminDMcg: Double = 0.0,
    val vitaminEMg: Double = 0.0,
    val vitaminB12Mcg: Double = 0.0,
    val calciumMg: Double = 0.0,
    val ironMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val magnesiumMg: Double = 0.0,
    val loggedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "meal_presets")
data class MealPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val servingGrams: Double = 100.0,
    val isDefaultBreakfast: Boolean = false,
    val caloriesKcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val saturatedFatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val vitaminAMcg: Double = 0.0,
    val vitaminCMg: Double = 0.0,
    val vitaminDMcg: Double = 0.0,
    val vitaminEMg: Double = 0.0,
    val vitaminB12Mcg: Double = 0.0,
    val calciumMg: Double = 0.0,
    val ironMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val magnesiumMg: Double = 0.0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "nutrition_goals")
data class NutritionGoalsEntity(
    @PrimaryKey val userId: String,
    val ageYears: Int = 18,
    val heightCm: Int = 178,
    val weightKg: Double = 72.0,
    val sex: String = "MALE", // MALE, FEMALE, OTHER
    val activityLevel: String = "MODERATE", // SEDENTARY, LIGHT, MODERATE, ACTIVE, ATHLETE
    val goalMode: String = "MAINTAIN", // CUT, MAINTAIN, BULK
    val caloriesKcal: Double = 2200.0,
    val proteinG: Double = 135.0,
    val carbsG: Double = 260.0,
    val fatG: Double = 70.0,
    val fiberG: Double = 30.0,
    val sugarMaxG: Double = 50.0,
    val sodiumMaxMg: Double = 2300.0,
    val vitaminAMcg: Double = 900.0,
    val vitaminCMg: Double = 95.0,
    val vitaminDMcg: Double = 20.0,
    val vitaminEMg: Double = 15.0,
    val vitaminB12Mcg: Double = 4.0,
    val calciumMg: Double = 1000.0,
    val ironMg: Double = 11.0,
    val potassiumMg: Double = 3500.0,
    val magnesiumMg: Double = 400.0,
    val aiReasoning: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class DailyNutrientTotals(
    val caloriesKcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val saturatedFatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val vitaminAMcg: Double = 0.0,
    val vitaminCMg: Double = 0.0,
    val vitaminDMcg: Double = 0.0,
    val vitaminEMg: Double = 0.0,
    val vitaminB12Mcg: Double = 0.0,
    val calciumMg: Double = 0.0,
    val ironMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val magnesiumMg: Double = 0.0,
) {
    companion object {
        fun fromMeals(meals: List<MealLogEntity>): DailyNutrientTotals = DailyNutrientTotals(
            caloriesKcal = meals.sumOf { it.caloriesKcal },
            proteinG = meals.sumOf { it.proteinG },
            carbsG = meals.sumOf { it.carbsG },
            fatG = meals.sumOf { it.fatG },
            saturatedFatG = meals.sumOf { it.saturatedFatG },
            fiberG = meals.sumOf { it.fiberG },
            sugarG = meals.sumOf { it.sugarG },
            sodiumMg = meals.sumOf { it.sodiumMg },
            vitaminAMcg = meals.sumOf { it.vitaminAMcg },
            vitaminCMg = meals.sumOf { it.vitaminCMg },
            vitaminDMcg = meals.sumOf { it.vitaminDMcg },
            vitaminEMg = meals.sumOf { it.vitaminEMg },
            vitaminB12Mcg = meals.sumOf { it.vitaminB12Mcg },
            calciumMg = meals.sumOf { it.calciumMg },
            ironMg = meals.sumOf { it.ironMg },
            potassiumMg = meals.sumOf { it.potassiumMg },
            magnesiumMg = meals.sumOf { it.magnesiumMg },
        )
    }
}

@Dao
interface NutritionDao {
    @Query("SELECT * FROM meal_logs WHERE userId = :userId AND dateEpochDay = :dateEpochDay ORDER BY loggedAtMs DESC")
    fun observeMealsForDay(userId: String, dateEpochDay: Long): Flow<List<MealLogEntity>>

    @Query("SELECT * FROM meal_logs WHERE userId = :userId AND dateEpochDay = :dateEpochDay")
    suspend fun getMealsForDayOnce(userId: String, dateEpochDay: Long): List<MealLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeal(meal: MealLogEntity): Long

    @Query("DELETE FROM meal_logs WHERE id = :id AND userId = :userId")
    suspend fun deleteMealById(id: Long, userId: String)

    @Query("DELETE FROM meal_logs WHERE userId = :userId AND dateEpochDay = :dateEpochDay")
    suspend fun clearDayMeals(userId: String, dateEpochDay: Long)

    @Query("SELECT * FROM meal_presets WHERE userId = :userId ORDER BY isDefaultBreakfast DESC, updatedAtMs DESC")
    fun observePresets(userId: String): Flow<List<MealPresetEntity>>

    @Query("UPDATE meal_presets SET isDefaultBreakfast = 0 WHERE userId = :userId")
    suspend fun clearDefaultBreakfastFlag(userId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: MealPresetEntity): Long

    @Query("DELETE FROM meal_presets WHERE id = :id AND userId = :userId")
    suspend fun deletePresetById(id: Long, userId: String)

    @Query("SELECT * FROM nutrition_goals WHERE userId = :userId LIMIT 1")
    fun observeGoals(userId: String): Flow<NutritionGoalsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoals(goals: NutritionGoalsEntity)
}

@Database(
    entities = [MealLogEntity::class, MealPresetEntity::class, NutritionGoalsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class NutritionDatabase : RoomDatabase() {
    abstract fun nutritionDao(): NutritionDao

    companion object {
        @Volatile
        private var INSTANCE: NutritionDatabase? = null

        fun getInstance(context: Context): NutritionDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NutritionDatabase::class.java,
                    "daygrid_nutrition.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class NutritionRepository(
    private val dao: NutritionDao,
    private val userId: String,
) {
    constructor(context: Context, userId: String) : this(
        dao = NutritionDatabase.getInstance(context).nutritionDao(),
        userId = userId,
    )

    fun observeMealsForDay(epochDay: Long): Flow<List<MealLogEntity>> =
        dao.observeMealsForDay(userId, epochDay)

    fun observePresets(): Flow<List<MealPresetEntity>> =
        dao.observePresets(userId)

    fun observeGoals(): Flow<NutritionGoalsEntity?> =
        dao.observeGoals(userId)

    suspend fun getCaloriesSumForDay(epochDay: Long): Int =
        dao.getMealsForDayOnce(userId, epochDay).sumOf { it.caloriesKcal }.toInt().coerceIn(0, 25000)

    suspend fun logMeal(meal: MealLogEntity): Long =
        dao.insertMeal(meal.copy(userId = userId, loggedAtMs = System.currentTimeMillis()))

    suspend fun logPreset(preset: MealPresetEntity, epochDay: Long): Long =
        dao.insertMeal(
            MealLogEntity(
                userId = userId,
                dateEpochDay = epochDay,
                name = preset.name,
                brand = preset.brand,
                barcode = preset.barcode,
                servingGrams = preset.servingGrams,
                caloriesKcal = preset.caloriesKcal,
                proteinG = preset.proteinG,
                carbsG = preset.carbsG,
                fatG = preset.fatG,
                saturatedFatG = preset.saturatedFatG,
                fiberG = preset.fiberG,
                sugarG = preset.sugarG,
                sodiumMg = preset.sodiumMg,
                vitaminAMcg = preset.vitaminAMcg,
                vitaminCMg = preset.vitaminCMg,
                vitaminDMcg = preset.vitaminDMcg,
                vitaminEMg = preset.vitaminEMg,
                vitaminB12Mcg = preset.vitaminB12Mcg,
                calciumMg = preset.calciumMg,
                ironMg = preset.ironMg,
                potassiumMg = preset.potassiumMg,
                magnesiumMg = preset.magnesiumMg,
            ),
        )

    suspend fun deleteMeal(id: Long) = dao.deleteMealById(id, userId)

    suspend fun clearDay(epochDay: Long) = dao.clearDayMeals(userId, epochDay)

    suspend fun savePreset(preset: MealPresetEntity): Long {
        if (preset.isDefaultBreakfast) {
            dao.clearDefaultBreakfastFlag(userId)
        }
        return dao.insertPreset(preset.copy(userId = userId, updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun deletePreset(id: Long) = dao.deletePresetById(id, userId)

    suspend fun saveGoals(goals: NutritionGoalsEntity) =
        dao.upsertGoals(goals.copy(userId = userId, updatedAtMs = System.currentTimeMillis()))
}
