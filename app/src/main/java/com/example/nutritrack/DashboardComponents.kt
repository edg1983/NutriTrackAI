package com.example.nutritrack

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun GamifiedTopBar(
    species: MascotSpecies,
    mascotName: String,
    streakInfo: StreakInfo,
    level: Int,
    onSettingsClick: () -> Unit,
    onMascotClick: () -> Unit
) {
    Surface(
        color = NutriTrackColors.BackgroundCream,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.clickable(onClick = onMascotClick)
            ) {
                MascotMiniBadge(species = species)
                Column {
                    Text(
                        text = "NutriTrack",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary
                    )
                    Text(
                        text = "with $mascotName",
                        style = MaterialTheme.typography.labelSmall,
                        color = NutriTrackColors.TextSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Streak flame pill
                val streakUrgent = !streakInfo.loggedToday
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (streakUrgent) NutriTrackColors.AccentCoralSoft else NutriTrackColors.SurfacePeach,
                    border = BorderStroke(
                        1.dp,
                        if (streakUrgent) NutriTrackColors.StreakOrange.copy(alpha = 0.5f) else NutriTrackColors.BorderSoft
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("🔥", fontSize = 13.sp)
                        Text(
                            text = "${streakInfo.currentStreak}d",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFC2410C)
                        )
                        if (streakUrgent) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(NutriTrackColors.StreakOrange)
                            )
                        }
                    }
                }

                // Level badge
                Surface(
                    shape = RoundedCornerShape(50),
                    color = NutriTrackColors.SurfaceMint,
                    border = BorderStroke(1.dp, NutriTrackColors.PrimaryEmerald.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = NutriTrackColors.XpGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${level}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.PrimaryEmeraldDark
                        )
                    }
                }

                Surface(
                    onClick = onSettingsClick,
                    shape = CircleShape,
                    color = NutriTrackColors.CardWhite,
                    border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = NutriTrackColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveWeekCalendarStrip(
    selectedDate: LocalDate,
    appState: AppStateData,
    onSelectDate: (LocalDate) -> Unit
) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        days.forEach { date ->
            val isSelected = date == selectedDate
            val isToday = date == today
            val summary = NutritionAnalyzer.summarizeDay(date, appState.meals, appState.waterLogs)
            val hasMeals = appState.meals.any { it.dateIso == date.toString() }
            val overGoal = summary.calories > (appState.dailyCalorieGoal * 1.1f)

            val dotColor = when {
                !hasMeals -> Color.Transparent
                overGoal -> NutriTrackColors.AccentCoral
                else -> NutriTrackColors.PrimaryEmeraldBright
            }

            Surface(
                onClick = { onSelectDate(date) },
                shape = RoundedCornerShape(18.dp),
                color = when {
                    isSelected -> NutriTrackColors.TextPrimary
                    isToday -> NutriTrackColors.SurfaceMint
                    else -> NutriTrackColors.CardWhite
                },
                border = BorderStroke(
                    width = if (isSelected) 0.dp else 1.dp,
                    color = when {
                        isSelected -> Color.Transparent
                        isToday -> NutriTrackColors.PrimaryEmerald.copy(alpha = 0.35f)
                        else -> NutriTrackColors.BorderSoft
                    }
                ),
                shadowElevation = if (isSelected) 3.dp else 0.dp,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.White.copy(alpha = 0.78f) else NutriTrackColors.TextSecondary
                    )
                    Text(
                        text = date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isSelected) Color.White else NutriTrackColors.TextPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasMeals) {
                                    if (isSelected && !overGoal) NutriTrackColors.PrimaryEmeraldBright else dotColor
                                } else {
                                    if (isSelected) Color.White.copy(alpha = 0.25f) else NutriTrackColors.BorderSoft
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun CaloriesLeftAndMacrosCard(
    summary: NutrientSummary,
    calorieGoal: Int,
    onEditGoalClick: () -> Unit
) {
    val safeGoal = calorieGoal.coerceAtLeast(1)
    val targets = NutritionAnalyzer.computeMacroTargets(safeGoal)
    val rawProgress = summary.calories.toFloat() / safeGoal
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceIn(0f, 1f),
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "cal_ring"
    )
    val diff = calorieGoal - summary.calories
    val isOver = diff < 0

    val ringColors = when {
        isOver -> listOf(NutriTrackColors.HeartPink, NutriTrackColors.AccentCoral)
        rawProgress >= 0.85f -> listOf(NutriTrackColors.XpGold, NutriTrackColors.PrimaryEmeraldBright)
        else -> listOf(NutriTrackColors.PrimaryEmeraldBright, Color(0xFF34D399))
    }

    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Big Circular "Calories Left" Ring
                Box(
                    modifier = Modifier.size(146.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 15.dp.toPx()
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                        drawArc(
                            color = NutriTrackColors.SurfaceWarmMuted,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (animatedProgress > 0.005f) {
                            drawArc(
                                brush = Brush.sweepGradient(ringColors),
                                startAngle = -90f,
                                sweepAngle = animatedProgress * 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${abs(diff)}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isOver) NutriTrackColors.HeartPink else NutriTrackColors.TextPrimary
                        )
                        Text(
                            text = if (isOver) "kcal over" else "kcal left",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOver) NutriTrackColors.HeartPink else NutriTrackColors.TextSecondary
                        )
                    }
                }

                // Side stats column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily Energy",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.TextPrimary
                        )
                        Surface(
                            onClick = onEditGoalClick,
                            shape = RoundedCornerShape(50),
                            color = NutriTrackColors.SurfaceWarmMuted
                        ) {
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NutriTrackColors.PrimaryEmeraldDark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    EnergyStatMiniRow(
                        dotColor = NutriTrackColors.PrimaryEmeraldBright,
                        label = "Eaten",
                        value = "${summary.calories} kcal"
                    )
                    EnergyStatMiniRow(
                        dotColor = NutriTrackColors.XpGold,
                        label = "Goal",
                        value = "$calorieGoal kcal"
                    )
                    val pct = (rawProgress * 100f).roundToInt()
                    EnergyStatMiniRow(
                        dotColor = if (isOver) NutriTrackColors.HeartPink else NutriTrackColors.WaterCyan,
                        label = "Progress",
                        value = "$pct%"
                    )
                }
            }

            HorizontalDivider(color = NutriTrackColors.BorderSoft)

            // 2x2 Macro Bento Progress Grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MacroProgressTile(
                        label = "Protein",
                        consumedG = summary.proteinG.roundToInt(),
                        targetG = targets.proteinG,
                        color = NutriTrackColors.MacroProtein,
                        modifier = Modifier.weight(1f)
                    )
                    MacroProgressTile(
                        label = "Carbs",
                        consumedG = summary.carbsG.roundToInt(),
                        targetG = targets.carbsG,
                        color = NutriTrackColors.MacroCarbs,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MacroProgressTile(
                        label = "Fat",
                        consumedG = summary.fatG.roundToInt(),
                        targetG = targets.fatG,
                        color = NutriTrackColors.MacroFat,
                        modifier = Modifier.weight(1f)
                    )
                    MacroProgressTile(
                        label = "Fiber",
                        consumedG = summary.fiberG.roundToInt(),
                        targetG = targets.fiberG,
                        color = NutriTrackColors.MacroFiber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EnergyStatMiniRow(
    dotColor: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = NutriTrackColors.TextSecondary,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = NutriTrackColors.TextPrimary
        )
    }
}

@Composable
private fun MacroProgressTile(
    label: String,
    consumedG: Int,
    targetG: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = (consumedG.toFloat() / targetG.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "macro_$label"
    )
    val left = (targetG - consumedG).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = color.copy(alpha = 0.085f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                Text(
                    text = if (consumedG >= targetG) "Goal hit!" else "${left}g left",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NutriTrackColors.TextSecondary
                )
            }
            Text(
                text = "${consumedG}g / ${targetG}g",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.ExtraBold,
                color = NutriTrackColors.TextPrimary
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = color,
                trackColor = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
fun VisualHydrationCard(
    waterMl: Int,
    waterGoalMl: Int,
    onSetWaterMl: (Int) -> Unit,
    onAddWater: (Int) -> Unit
) {
    val safeGoal = waterGoalMl.coerceAtLeast(250)
    val glassCount = 8
    val mlPerGlass = safeGoal / glassCount.toFloat()
    val pct = ((waterMl.toFloat() / safeGoal) * 100f).roundToInt()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NutriTrackColors.SurfaceSky),
        border = BorderStroke(1.dp, NutriTrackColors.WaterCyan.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NutriTrackColors.WaterCyan.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.WaterDrop,
                                contentDescription = null,
                                tint = NutriTrackColors.WaterCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Hydration Tracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.TextPrimary
                        )
                        Text(
                            text = "$waterMl / $safeGoal ml",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF0369A1),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = NutriTrackColors.CardWhite
                ) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.WaterCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Interactive 8 animated water glasses
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(glassCount) { idx ->
                    val targetFill = ((waterMl - idx * mlPerGlass) / mlPerGlass).coerceIn(0f, 1f)
                    val animatedFill by animateFloatAsState(
                        targetValue = targetFill,
                        animationSpec = tween(420),
                        label = "glass_$idx"
                    )
                    WaterGlassIcon(
                        fillFraction = animatedFill,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .padding(horizontal = 2.dp)
                            .clickable {
                                val nextAmount = ((idx + 1) * mlPerGlass).roundToInt()
                                onSetWaterMl(nextAmount)
                            }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onAddWater(250) },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.WaterCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+250ml", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onAddWater(500) },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.2.dp, NutriTrackColors.WaterCyan),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0369A1)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+500ml", fontWeight = FontWeight.Bold)
                }
                Surface(
                    onClick = { onAddWater(-250) },
                    shape = CircleShape,
                    color = NutriTrackColors.CardWhite,
                    border = BorderStroke(1.dp, NutriTrackColors.WaterCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Subtract 250ml",
                            tint = Color(0xFF0369A1),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterGlassIcon(
    fillFraction: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val topLeftX = size.width * 0.14f
        val topRightX = size.width * 0.86f
        val bottomLeftX = size.width * 0.24f
        val bottomRightX = size.width * 0.76f
        val topY = size.height * 0.12f
        val bottomY = size.height * 0.90f
        val glassH = bottomY - topY

        val glassPath = Path().apply {
            moveTo(topLeftX, topY)
            lineTo(topRightX, topY)
            lineTo(bottomRightX, bottomY)
            lineTo(bottomLeftX, bottomY)
            close()
        }

        drawPath(glassPath, color = Color.White.copy(alpha = 0.85f))

        if (fillFraction > 0.02f) {
            val waterTopY = bottomY - glassH * fillFraction.coerceIn(0f, 1f)
            val interpLeft = bottomLeftX + (topLeftX - bottomLeftX) * fillFraction
            val interpRight = bottomRightX + (topRightX - bottomRightX) * fillFraction
            val waterPath = Path().apply {
                moveTo(interpLeft, waterTopY)
                lineTo(interpRight, waterTopY)
                lineTo(bottomRightX, bottomY)
                lineTo(bottomLeftX, bottomY)
                close()
            }
            drawPath(
                waterPath,
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF38BDF8), NutriTrackColors.WaterCyan),
                    startY = waterTopY,
                    endY = bottomY
                )
            )
            // Tiny gloss highlight
            drawLine(
                color = Color.White.copy(alpha = 0.5f),
                start = Offset(interpLeft + 4f, waterTopY + 5f),
                end = Offset(bottomLeftX + 5f, bottomY - 5f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        drawPath(
            glassPath,
            color = NutriTrackColors.WaterCyan.copy(alpha = 0.55f),
            style = Stroke(width = 2.2f)
        )
    }
}

@Composable
fun MealSlotSectionCard(
    slot: MealSlot,
    meals: List<MealEntry>,
    calorieGoal: Int,
    onAddForSlot: (MealSlot) -> Unit,
    onDeleteMeal: (String) -> Unit
) {
    val slotTint = when (slot) {
        MealSlot.BREAKFAST -> NutriTrackColors.SurfacePeach
        MealSlot.LUNCH -> NutriTrackColors.SurfaceMint
        MealSlot.DINNER -> NutriTrackColors.SurfaceLavender
        MealSlot.SNACK -> NutriTrackColors.SurfaceBerry
    }
    val slotAccent = when (slot) {
        MealSlot.BREAKFAST -> NutriTrackColors.AccentCoral
        MealSlot.LUNCH -> NutriTrackColors.PrimaryEmerald
        MealSlot.DINNER -> NutriTrackColors.MacroFat
        MealSlot.SNACK -> NutriTrackColors.HeartPink
    }

    val totalSlotCals = meals.sumOf { it.calories }
    val targetSlotCals = (calorieGoal * slot.suggestedShare).roundToInt()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(slotTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(slot.emoji, fontSize = 20.sp)
                    }
                    Column {
                        Text(
                            text = slot.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.TextPrimary
                        )
                        Text(
                            text = if (meals.isEmpty()) "Target ~$targetSlotCals kcal" else "$totalSlotCals kcal • ${meals.size} item${if (meals.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (meals.isEmpty()) NutriTrackColors.TextSecondary else slotAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    onClick = { onAddForSlot(slot) },
                    shape = RoundedCornerShape(50),
                    color = slotTint,
                    border = BorderStroke(1.dp, slotAccent.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Add ${slot.label}",
                            tint = slotAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = slotAccent
                        )
                    }
                }
            }

            if (meals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(slotTint.copy(alpha = 0.55f))
                        .border(1.dp, slotAccent.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .clickable { onAddForSlot(slot) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Nothing logged for ${slot.label.lowercase()} yet — tap to snap or add a meal!",
                        style = MaterialTheme.typography.bodySmall,
                        color = NutriTrackColors.TextSecondary
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    meals.forEach { meal ->
                        InsightfulMealCard(
                            meal = meal,
                            onDelete = { onDeleteMeal(meal.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InsightfulMealCard(
    meal: MealEntry,
    onDelete: () -> Unit
) {
    val score = meal.resolvedHealthScore()
    val scoreColor = healthScoreColor(score)
    val scoreLabel = NutritionAnalyzer.healthScoreLabel(score)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = NutriTrackColors.BackgroundCream.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = meal.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = NutriTrackColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = scoreColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "★ $score • $scoreLabel",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = scoreColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = meal.quantityDescription,
                            style = MaterialTheme.typography.labelSmall,
                            color = NutriTrackColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${meal.calories} kcal",
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary,
                        style = MaterialTheme.typography.titleSmall
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove meal",
                            tint = NutriTrackColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Color-coded macro chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactMacroChip("P ${meal.proteinGrams.toInt()}g", NutriTrackColors.MacroProtein)
                CompactMacroChip("C ${meal.carbsGrams.toInt()}g", NutriTrackColors.MacroCarbs)
                CompactMacroChip("F ${meal.fatGrams.toInt()}g", NutriTrackColors.MacroFat)
                CompactMacroChip("Fib ${meal.fiberGrams.toInt()}g", NutriTrackColors.MacroFiber)
            }

            if (meal.ingredients.isNotEmpty()) {
                Text(
                    text = meal.ingredients.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = NutriTrackColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (meal.aiNotes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NutriTrackColors.CardWhite
                ) {
                    Text(
                        text = "💡 ${meal.aiNotes}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NutriTrackColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CompactMacroChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun HealthScoreBadge(score: Int, modifier: Modifier = Modifier) {
    val color = healthScoreColor(score)
    val label = NutritionAnalyzer.healthScoreLabel(score)
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Text(
            text = "★ $score/100 • $label",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
