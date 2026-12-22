package com.example.nutritrack

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class MascotSpecies(
    val defaultName: String,
    val speciesLabel: String,
    val emoji: String
) {
    RACCOON("Rocky", "Raccoon", "🦝"),
    FOX("Rusty", "Red Fox", "🦊"),
    PANDA("Bao", "Panda", "🐼")
}

@Serializable
enum class MealSlot(
    val label: String,
    val emoji: String,
    val suggestedShare: Float
) {
    BREAKFAST("Breakfast", "🌅", 0.25f),
    LUNCH("Lunch", "☀️", 0.35f),
    DINNER("Dinner", "🌙", 0.30f),
    SNACK("Snacks", "🍎", 0.10f);

    companion object {
        fun defaultForHour(hour: Int): MealSlot = when (hour) {
            in 5..10 -> BREAKFAST
            in 11..15 -> LUNCH
            in 17..21 -> DINNER
            else -> SNACK
        }

        fun fromTimestamp(timestampMs: Long): MealSlot {
            val hour = runCatching {
                Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).hour
            }.getOrDefault(12)
            return defaultForHour(hour)
        }
    }
}

enum class MascotMood {
    HUNGRY,
    WAITING_FOR_MEAL,
    HAPPY,
    CHEERING,
    STUFFED,
    SLEEPY
}

@Serializable
data class MealComponent(
    val name: String,
    val quantityDescription: String,
    val calories: Int,
    val proteinGrams: Float,
    val carbsGrams: Float,
    val fatGrams: Float,
    val fiberGrams: Float = 0f
)

@Serializable
data class MealEntry(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String = LocalDate.now().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val name: String,
    val quantityDescription: String,
    val ingredients: List<String>,
    val calories: Int,
    val proteinGrams: Float,
    val carbsGrams: Float,
    val fatGrams: Float,
    val fiberGrams: Float,
    val aiNotes: String = "",
    val mealSlot: MealSlot = MealSlot.SNACK,
    val mealSlotAssigned: Boolean = false,
    val healthScore: Int? = null
) {
    fun resolvedSlot(): MealSlot = if (mealSlotAssigned) mealSlot else MealSlot.fromTimestamp(timestamp)

    fun resolvedHealthScore(): Int = healthScore ?: NutritionAnalyzer.computeMealHealthScore(
        calories = calories,
        proteinG = proteinGrams,
        carbsG = carbsGrams,
        fatG = fatGrams,
        fiberG = fiberGrams
    )
}

@Serializable
data class DailyWaterLog(
    val dateIso: String,
    val milliliters: Int
)

@Serializable
data class CustomBarcodeItem(
    val barcode: String,
    val name: String,
    val caloriesPer100g: Int,
    val proteinPer100g: Float,
    val carbsPer100g: Float,
    val fatPer100g: Float,
    val fiberPer100g: Float = 0f,
    val brand: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toAiMealEstimate(consumedGrams: Float = 100f): AiMealEstimate {
        val scaleFactor = (consumedGrams / 100f).coerceAtLeast(0.01f)
        val fullName = if (brand.isNotBlank()) "$name ($brand)" else name
        return AiMealEstimate(
            mealName = fullName,
            estimatedQuantity = "${consumedGrams.toInt()}g (Local Barcode $barcode)",
            ingredients = listOf("Custom Barcode Entry ($barcode)"),
            calories = kotlin.math.round((caloriesPer100g * scaleFactor)).toInt(),
            proteinGrams = kotlin.math.round((proteinPer100g * scaleFactor * 10f)) / 10f,
            carbsGrams = kotlin.math.round((carbsPer100g * scaleFactor * 10f)) / 10f,
            fatGrams = kotlin.math.round((fatPer100g * scaleFactor * 10f)) / 10f,
            fiberGrams = kotlin.math.round((fiberPer100g * scaleFactor * 10f)) / 10f,
            healthTip = "Loaded from local custom barcode database ($barcode)."
        )
    }
}

@Serializable
data class AppStateData(
    val dailyCalorieGoal: Int = 2000,
    val dailyWaterGoalMl: Int = 2500,
    val meals: List<MealEntry> = emptyList(),
    val waterLogs: Map<String, Int> = emptyMap(),
    val customApiKey: String = "",
    val customBarcodes: List<CustomBarcodeItem> = emptyList(),
    val mascotSpecies: MascotSpecies = MascotSpecies.RACCOON,
    val mascotName: String = "",
    val totalXp: Int = 0
) {
    fun effectiveMascotName(): String = mascotName.trim().ifBlank { mascotSpecies.defaultName }
}

data class MacroTargets(
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fiberG: Int = 28
)

data class StreakInfo(
    val currentStreak: Int,
    val bestStreak: Int,
    val loggedToday: Boolean,
    val activeDaysLast7: Int
)

data class MascotStatus(
    val mood: MascotMood,
    val petName: String,
    val headline: String,
    val speechBubble: String,
    val ctaLabel: String?,
    val suggestedSlot: MealSlot,
    val streakInfo: StreakInfo,
    val heartsFilled: Int,
    val level: Int,
    val xpInLevel: Int,
    val xpForNextLevel: Int = 150
)

data class NutrientSummary(
    val calories: Int,
    val proteinG: Float,
    val carbsG: Float,
    val fatG: Float,
    val fiberG: Float,
    val waterMl: Int
)

data class WeeklyReport(
    val dailySummaries: List<Pair<LocalDate, NutrientSummary>>,
    val avgCalories: Int,
    val avgProteinG: Float,
    val avgCarbsG: Float,
    val avgFatG: Float,
    val avgFiberG: Float,
    val avgWaterMl: Int,
    val healthyScore: Int,
    val insights: List<String>
)

object NutritionAnalyzer {

    fun summarizeDay(
        date: LocalDate,
        meals: List<MealEntry>,
        waterLogs: Map<String, Int>
    ): NutrientSummary {
        val key = date.toString()
        val dayMeals = meals.filter { it.dateIso == key }
        return NutrientSummary(
            calories = dayMeals.sumOf { it.calories },
            proteinG = dayMeals.map { it.proteinGrams }.sum(),
            carbsG = dayMeals.map { it.carbsGrams }.sum(),
            fatG = dayMeals.map { it.fatGrams }.sum(),
            fiberG = dayMeals.map { it.fiberGrams }.sum(),
            waterMl = waterLogs[key] ?: 0
        )
    }

    fun computeMacroTargets(calorieGoal: Int): MacroTargets {
        val safeGoal = calorieGoal.coerceAtLeast(800)
        return MacroTargets(
            proteinG = ((safeGoal * 0.25f) / 4f).roundToInt(),
            carbsG = ((safeGoal * 0.45f) / 4f).roundToInt(),
            fatG = ((safeGoal * 0.30f) / 9f).roundToInt(),
            fiberG = 28
        )
    }

    /**
     * Computes a 0-100 quality score for a single meal based on protein ratio,
     * dietary fat moderation, fiber density per 500 kcal, and energy balance.
     */
    fun computeMealHealthScore(
        calories: Int,
        proteinG: Float,
        carbsG: Float,
        fatG: Float,
        fiberG: Float
    ): Int {
        if (calories <= 0) {
            return if (fiberG > 0f || proteinG > 0f) 75 else 50
        }

        val macroCals = (proteinG * 4f + carbsG * 4f + fatG * 9f).coerceAtLeast(calories.toFloat()).coerceAtLeast(1f)
        val protPct = (proteinG * 4f / macroCals) * 100f
        val fatPct = (fatG * 9f / macroCals) * 100f
        val fiberPer500 = fiberG * (500f / calories.coerceAtLeast(100))

        // Base balanced score
        var score = 58f

        // Protein quality contribution (up to +20)
        score += when {
            protPct in 18f..42f -> 18f
            protPct > 42f -> 14f
            protPct >= 12f -> 8f
            else -> -6f
        }

        // Fiber density contribution (up to +18)
        score += (fiberPer500.coerceIn(0f, 9f) * 2f)

        // Fat moderation adjustment
        when {
            fatPct > 50f -> score -= 20f
            fatPct > 38f -> score -= (fatPct - 38f) * 0.9f
            fatPct in 15f..32f -> score += 6f
        }

        // Single-meal portion calorie moderation
        when {
            calories > 1100 -> score -= 18f
            calories > 850 -> score -= 8f
            calories in 150..650 -> score += 4f
        }

        return score.roundToInt().coerceIn(20, 100)
    }

    fun healthScoreLabel(score: Int): String = when {
        score >= 85 -> "Super Fuel"
        score >= 70 -> "Balanced"
        score >= 55 -> "Good Bite"
        else -> "Treat"
    }

    fun calculateStreaks(
        meals: List<MealEntry>,
        today: LocalDate = LocalDate.now()
    ): StreakInfo {
        val loggedDates = meals
            .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
            .toSet()

        val loggedToday = today in loggedDates

        var currentStreak = 0
        var cursor = if (loggedToday) today else today.minusDays(1)
        while (cursor in loggedDates) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }

        val sortedDates = loggedDates.sorted()
        var bestStreak = 0
        var runLength = 0
        var prevDate: LocalDate? = null
        for (date in sortedDates) {
            runLength = if (prevDate != null && prevDate.plusDays(1) == date) {
                runLength + 1
            } else {
                1
            }
            if (runLength > bestStreak) bestStreak = runLength
            prevDate = date
        }

        val activeDaysLast7 = (0..6).count { today.minusDays(it.toLong()) in loggedDates }

        return StreakInfo(
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            loggedToday = loggedToday,
            activeDaysLast7 = activeDaysLast7
        )
    }

    fun evaluateMascotStatus(
        state: AppStateData,
        selectedDate: LocalDate,
        currentHour: Int = LocalTime.now().hour,
        isCelebrating: Boolean = false
    ): MascotStatus {
        val today = LocalDate.now()
        val petName = state.effectiveMascotName()
        val dayKey = selectedDate.toString()
        val dayMeals = state.meals.filter { it.dateIso == dayKey }
        val summary = summarizeDay(selectedDate, state.meals, state.waterLogs)
        val targets = computeMacroTargets(state.dailyCalorieGoal)
        val streakInfo = calculateStreaks(state.meals, today)

        val distinctSlots = dayMeals.map { it.resolvedSlot() }.toSet()
        var hearts = 0
        if (dayMeals.isNotEmpty()) hearts++
        if (distinctSlots.size >= 2) hearts++
        if (dayMeals.size >= 3 || summary.fiberG >= 15f) hearts++
        if (summary.waterMl >= (state.dailyWaterGoalMl * 0.5f)) hearts++
        val inHealthyCalZone = summary.calories in
            (state.dailyCalorieGoal * 0.65f).toInt()..(state.dailyCalorieGoal * 1.10f).toInt()
        if (inHealthyCalZone || summary.proteinG >= targets.proteinG * 0.6f) hearts++
        hearts = hearts.coerceIn(0, 5)

        val xpPerLevel = 150
        val level = 1 + (state.totalXp.coerceAtLeast(0) / xpPerLevel)
        val xpInLevel = state.totalXp.coerceAtLeast(0) % xpPerLevel

        if (isCelebrating) {
            return MascotStatus(
                mood = MascotMood.CHEERING,
                petName = petName,
                headline = "Woohoo! Yummy!",
                speechBubble = "That meal gave me so much energy! Keep the healthy momentum rolling!",
                ctaLabel = null,
                suggestedSlot = MealSlot.defaultForHour(currentHour),
                streakInfo = streakInfo,
                heartsFilled = hearts,
                level = level,
                xpInLevel = xpInLevel,
                xpForNextLevel = xpPerLevel
            )
        }

        val remainingKcal = (state.dailyCalorieGoal - summary.calories).coerceAtLeast(0)

        if (selectedDate == today && dayMeals.isEmpty()) {
            return when (currentHour) {
                in 5..10 -> MascotStatus(
                    mood = MascotMood.HUNGRY,
                    petName = petName,
                    headline = "Breakfast Time!",
                    speechBubble = "Good morning! My tummy is rumbling—snap or log breakfast to power up our day!",
                    ctaLabel = "Log Breakfast",
                    suggestedSlot = MealSlot.BREAKFAST,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
                in 11..16 -> MascotStatus(
                    mood = MascotMood.HUNGRY,
                    petName = petName,
                    headline = "Feed $petName!",
                    speechBubble = if (streakInfo.currentStreak > 0) {
                        "We haven't logged today yet! Tap below to keep our ${streakInfo.currentStreak}-day streak alive!"
                    } else {
                        "I'm getting snacky! Log your first meal today to start a fresh streak together!"
                    },
                    ctaLabel = "Log Lunch",
                    suggestedSlot = MealSlot.LUNCH,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
                in 17..21 -> MascotStatus(
                    mood = MascotMood.WAITING_FOR_MEAL,
                    petName = petName,
                    headline = "Don't Break the Chain!",
                    speechBubble = "Dinner time! Log at least one meal today so I don't go to bed hungry!",
                    ctaLabel = "Log Dinner",
                    suggestedSlot = MealSlot.DINNER,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
                else -> MascotStatus(
                    mood = MascotMood.SLEEPY,
                    petName = petName,
                    headline = "Sleepy & Hungry...",
                    speechBubble = "Before you sleep, quickly log what you ate today so we lock in your progress!",
                    ctaLabel = "Quick Log",
                    suggestedSlot = MealSlot.DINNER,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
            }
        }

        if (summary.calories > (state.dailyCalorieGoal * 1.15f)) {
            return MascotStatus(
                mood = MascotMood.STUFFED,
                petName = petName,
                headline = "Oof, So Full!",
                speechBubble = "My belly is packed (${summary.calories} kcal)! Let's sip some water and take it easy.",
                ctaLabel = null,
                suggestedSlot = MealSlot.SNACK,
                streakInfo = streakInfo,
                heartsFilled = hearts,
                level = level,
                xpInLevel = xpInLevel,
                xpForNextLevel = xpPerLevel
            )
        }

        if (selectedDate != today) {
            return if (dayMeals.isEmpty()) {
                MascotStatus(
                    mood = MascotMood.WAITING_FOR_MEAL,
                    petName = petName,
                    headline = "Quiet Day",
                    speechBubble = "No meals saved for this date yet. Tap below if you want to back-log one!",
                    ctaLabel = "Add Meal",
                    suggestedSlot = MealSlot.LUNCH,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
            } else {
                val avgScore = dayMeals.map { it.resolvedHealthScore() }.average().roundToInt()
                MascotStatus(
                    mood = MascotMood.HAPPY,
                    petName = petName,
                    headline = "Logged Memory!",
                    speechBubble = "You logged ${dayMeals.size} meal${if (dayMeals.size == 1) "" else "s"} (${summary.calories} kcal) with an average score of $avgScore/100!",
                    ctaLabel = "Add Meal",
                    suggestedSlot = MealSlot.SNACK,
                    streakInfo = streakInfo,
                    heartsFilled = hearts,
                    level = level,
                    xpInLevel = xpInLevel,
                    xpForNextLevel = xpPerLevel
                )
            }
        }

        val lastMealTs = dayMeals.maxOfOrNull { it.timestamp } ?: 0L
        val hoursSinceLastMeal = if (lastMealTs > 0L) {
            (System.currentTimeMillis() - lastMealTs) / 3_600_000f
        } else {
            0f
        }

        val expectedSlot: MealSlot? = when {
            currentHour in 12..15 && MealSlot.LUNCH !in distinctSlots -> MealSlot.LUNCH
            currentHour in 18..21 && MealSlot.DINNER !in distinctSlots -> MealSlot.DINNER
            hoursSinceLastMeal >= 4.5f && currentHour in 8..21 -> MealSlot.defaultForHour(currentHour)
            else -> null
        }

        if (expectedSlot != null && remainingKcal > 150) {
            return MascotStatus(
                mood = MascotMood.WAITING_FOR_MEAL,
                petName = petName,
                headline = "Ready for ${expectedSlot.label}?",
                speechBubble = "You have $remainingKcal kcal left today—what's on the menu for ${expectedSlot.label.lowercase()}?",
                ctaLabel = "Log ${expectedSlot.label}",
                suggestedSlot = expectedSlot,
                streakInfo = streakInfo,
                heartsFilled = hearts,
                level = level,
                xpInLevel = xpInLevel,
                xpForNextLevel = xpPerLevel
            )
        }

        val proteinGap = (targets.proteinG - summary.proteinG.roundToInt()).coerceAtLeast(0)
        val waterPct = ((summary.waterMl.toFloat() / state.dailyWaterGoalMl.coerceAtLeast(1)) * 100f).roundToInt()

        val happyMessage = when {
            waterPct < 50 && currentHour >= 13 -> "Great meals so far! Let's drink a glass of water—we're at $waterPct% hydration."
            proteinGap > 30 -> "Awesome tracking! $remainingKcal kcal left and about ${proteinGap}g protein to crush your target."
            summary.fiberG < 12f && dayMeals.size >= 2 -> "Nice job logging! Add some berries, greens, or oats later for a fiber boost."
            else -> "You're crushing it today! $remainingKcal kcal left in your budget and ${streakInfo.currentStreak}d streak glowing!"
        }

        return MascotStatus(
            mood = if (currentHour >= 22 || currentHour < 5) MascotMood.SLEEPY else MascotMood.HAPPY,
            petName = petName,
            headline = if (hearts >= 4) "Superstar Fueling!" else "Feeling Awesome!",
            speechBubble = happyMessage,
            ctaLabel = "Log Snack",
            suggestedSlot = MealSlot.SNACK,
            streakInfo = streakInfo,
            heartsFilled = hearts,
            level = level,
            xpInLevel = xpInLevel,
            xpForNextLevel = xpPerLevel
        )
    }

    /**
     * Generates a 0-100 Healthy Score and actionable dietary adjustments based on:
     * 1. Calorie adherence to daily target (35 pts)
     * 2. Macronutrient balance: ~20-30% protein, ~45-55% carbs, ~20-30% fat (35 pts)
     * 3. Dietary fiber adequacy >= 25g/day (15 pts)
     * 4. Hydration consistency against water goal (15 pts)
     */
    fun generateWeeklyReport(state: AppStateData): WeeklyReport {
        val today = LocalDate.now()
        val last7Days = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val dailyList = last7Days.map { date ->
            date to summarizeDay(date, state.meals, state.waterLogs)
        }

        val activeDays = dailyList.filter { it.second.calories > 0 || it.second.waterMl > 0 }
        val divisor = if (activeDays.isEmpty()) 1 else activeDays.size

        val avgCal = activeDays.sumOf { it.second.calories } / divisor
        val avgProt = activeDays.map { it.second.proteinG }.sum() / divisor
        val avgCarbs = activeDays.map { it.second.carbsG }.sum() / divisor
        val avgFat = activeDays.map { it.second.fatG }.sum() / divisor
        val avgFiber = activeDays.map { it.second.fiberG }.sum() / divisor
        val avgWater = activeDays.sumOf { it.second.waterMl } / divisor

        if (activeDays.isEmpty()) {
            return WeeklyReport(
                dailySummaries = dailyList,
                avgCalories = 0,
                avgProteinG = 0f,
                avgCarbsG = 0f,
                avgFatG = 0f,
                avgFiberG = 0f,
                avgWaterMl = 0,
                healthyScore = 0,
                insights = listOf("Log your first meal or glass of water to unlock personalized nutrition insights.")
            )
        }

        // 1. Calorie Score (up to 35 points)
        val calDiffRatio = abs(avgCal - state.dailyCalorieGoal).toFloat() / state.dailyCalorieGoal.coerceAtLeast(1)
        val calScore = ((1f - calDiffRatio.coerceIn(0f, 1f)) * 35f).toInt()

        // 2. Macro Balance Score (up to 35 points)
        val totalMacroCals = (avgProt * 4f + avgCarbs * 4f + avgFat * 9f).coerceAtLeast(1f)
        val protPct = (avgProt * 4f / totalMacroCals) * 100f
        val fatPct = (avgFat * 9f / totalMacroCals) * 100f

        var macroScore = 35
        if (protPct < 18f) macroScore -= ((18f - protPct) * 1.2f).toInt()
        if (fatPct > 35f) macroScore -= ((fatPct - 35f) * 1.2f).toInt()
        macroScore = macroScore.coerceIn(5, 35)

        // 3. Fiber Score (up to 15 points, target 28g)
        val fiberScore = ((avgFiber / 28f).coerceIn(0f, 1f) * 15f).toInt()

        // 4. Water Score (up to 15 points)
        val waterScore = ((avgWater.toFloat() / state.dailyWaterGoalMl.coerceAtLeast(1)).coerceIn(0f, 1f) * 15f).toInt()

        val totalScore = (calScore + macroScore + fiberScore + waterScore).coerceIn(0, 100)

        // Actionable Insights Generation
        val insights = mutableListOf<String>()
        if (avgCal > state.dailyCalorieGoal * 1.1) {
            insights.add("Calorie Surplus: Your average intake ($avgCal kcal) is above your ${state.dailyCalorieGoal} kcal target. Try swapping calorie-dense sauces or fried sides for steamed greens.")
        } else if (avgCal < state.dailyCalorieGoal * 0.75) {
            insights.add("Low Energy Intake: You are averaging $avgCal kcal, well below your ${state.dailyCalorieGoal} kcal limit. Consider adding nutrient-dense snacks like Greek yogurt, nuts, or avocado.")
        } else {
            insights.add("On-Target Calories: You are staying within an optimal range of your ${state.dailyCalorieGoal} kcal daily goal.")
        }

        if (protPct < 20f) {
            insights.add("Boost Protein (${protPct.toInt()}% of calories): Increase lean protein sources (chicken breast, fish, tofu, lentils, or eggs) to support satiety and muscle maintenance.")
        } else {
            insights.add("Solid Protein Balance (${protPct.toInt()}% of calories): Your protein intake is well-proportioned.")
        }

        if (fatPct > 35f) {
            insights.add("High Dietary Fat (${fatPct.toInt()}% of calories): Reduce saturated fats and cooking oils; favor complex carbohydrates like quinoa, oats, and legumes.")
        }

        if (avgFiber < 22f) {
            insights.add("Low Fiber (${"%.1f".format(avgFiber)}g/day): Aim for 25–30g daily by adding berries, chia seeds, whole grains, or leafy vegetables to your meals.")
        }

        if (avgWater < state.dailyWaterGoalMl * 0.8) {
            insights.add("Hydration Gap: Averaging ${avgWater}ml vs your ${state.dailyWaterGoalMl}ml target. Drink a 250ml glass of water before each meal.")
        }

        return WeeklyReport(
            dailySummaries = dailyList,
            avgCalories = avgCal,
            avgProteinG = avgProt,
            avgCarbsG = avgCarbs,
            avgFatG = avgFat,
            avgFiberG = avgFiber,
            avgWaterMl = avgWater,
            healthyScore = totalScore,
            insights = insights
        )
    }
}
