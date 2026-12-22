package com.example.nutritrack

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class LogInputMode(val label: String, val emoji: String) {
    PHOTO("Photo", "📸"),
    TEXT("Text", "✍️"),
    BARCODE("Barcode", "🏷️"),
    HISTORY("History", "⚡")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = StorageRepository(applicationContext)
        val geminiService = GeminiNutritionService()
        val openFoodFactsService = OpenFoodFactsService()

        setContent {
            NutriTrackTheme {
                NutriTrackApp(
                    repository = repository,
                    geminiService = geminiService,
                    openFoodFactsService = openFoodFactsService
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutriTrackApp(
    repository: StorageRepository,
    geminiService: GeminiNutritionService,
    openFoodFactsService: OpenFoodFactsService
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var appState by remember { mutableStateOf(repository.loadState()) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Today, 1 = Log Meal, 2 = Insights
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var activeLogMode by remember { mutableStateOf(LogInputMode.PHOTO) }
    var pendingMealSlot by remember { mutableStateOf(MealSlot.defaultForHour(LocalTime.now().hour)) }
    var showQuickLogSheet by remember { mutableStateOf(false) }
    var showGoalSettingsDialog by remember { mutableStateOf(false) }
    var celebrationXp by remember { mutableStateOf<Int?>(null) }

    // Draft Meal for "Review & Adjust" Modal
    var pendingReviewMeal by remember { mutableStateOf<AiMealEstimate?>(null) }

    // State for "Suggest Meal Recipe"
    var isGeneratingRecipe by remember { mutableStateOf(false) }
    var suggestedRecipe by remember { mutableStateOf<RecipeSuggestion?>(null) }

    fun updateState(transform: (AppStateData) -> AppStateData) {
        val updated = transform(appState)
        appState = updated
        repository.saveState(updated)
    }

    fun triggerRecipeSuggestion() {
        val summary = NutritionAnalyzer.summarizeDay(selectedDate, appState.meals, appState.waterLogs)
        isGeneratingRecipe = true
        scope.launch {
            val result = geminiService.suggestMealRecipe(
                apiKey = appState.customApiKey,
                consumedCalories = summary.calories,
                targetCalories = appState.dailyCalorieGoal,
                consumedProtein = summary.proteinG,
                consumedCarbs = summary.carbsG,
                consumedFat = summary.fatG,
                consumedFiber = summary.fiberG
            )
            isGeneratingRecipe = false
            result.onSuccess { recipe ->
                suggestedRecipe = recipe
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: "Recipe suggestion failed.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val mascotStatus = remember(appState, selectedDate, celebrationXp) {
        NutritionAnalyzer.evaluateMascotStatus(
            state = appState,
            selectedDate = selectedDate,
            isCelebrating = celebrationXp != null
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = NutriTrackColors.BackgroundCream,
            topBar = {
                if (selectedTab == 1) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = NutriTrackColors.BackgroundCream
                        ),
                        navigationIcon = {
                            IconButton(onClick = { selectedTab = 0 }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Today",
                                    tint = NutriTrackColors.TextPrimary
                                )
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Log ${pendingMealSlot.emoji} ${pendingMealSlot.label}",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = NutriTrackColors.TextPrimary
                                )
                            }
                        },
                        actions = {
                            TextButton(onClick = { showQuickLogSheet = true }) {
                                Text(
                                    "Change Slot",
                                    fontWeight = FontWeight.Bold,
                                    color = NutriTrackColors.PrimaryEmerald
                                )
                            }
                        }
                    )
                } else {
                    GamifiedTopBar(
                        species = appState.mascotSpecies,
                        mascotName = appState.effectiveMascotName(),
                        streakInfo = mascotStatus.streakInfo,
                        level = mascotStatus.level,
                        onSettingsClick = { showGoalSettingsDialog = true },
                        onMascotClick = { showGoalSettingsDialog = true }
                    )
                }
            },
            bottomBar = {
                NutriTrackBottomBar(
                    selectedTab = selectedTab,
                    onSelectToday = { selectedTab = 0 },
                    onSelectInsights = { selectedTab = 2 },
                    onCenterPlusClick = {
                        pendingMealSlot = MealSlot.defaultForHour(LocalTime.now().hour)
                        showQuickLogSheet = true
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> TodayDashboardScreen(
                        appState = appState,
                        selectedDate = selectedDate,
                        mascotStatus = mascotStatus,
                        onSelectDate = { selectedDate = it },
                        onAddWater = { deltaMl ->
                            val dayKey = selectedDate.toString()
                            val current = appState.waterLogs[dayKey] ?: 0
                            val next = (current + deltaMl).coerceAtLeast(0)
                            updateState {
                                it.copy(waterLogs = it.waterLogs + (dayKey to next))
                            }
                        },
                        onSetWaterMl = { exactMl ->
                            val dayKey = selectedDate.toString()
                            updateState {
                                it.copy(waterLogs = it.waterLogs + (dayKey to exactMl.coerceAtLeast(0)))
                            }
                        },
                        onDeleteMeal = { mealId ->
                            updateState {
                                it.copy(meals = it.meals.filterNot { m -> m.id == mealId })
                            }
                        },
                        onOpenGoalDialog = { showGoalSettingsDialog = true },
                        onOpenQuickLogForSlot = { slot ->
                            pendingMealSlot = slot
                            showQuickLogSheet = true
                        },
                        onSuggestRecipeClick = { triggerRecipeSuggestion() }
                    )

                    1 -> LogMealScreen(
                        apiKey = appState.customApiKey,
                        activeMode = activeLogMode,
                        onModeChange = { activeLogMode = it },
                        selectedDate = selectedDate,
                        targetSlot = pendingMealSlot,
                        previousMeals = appState.meals,
                        customBarcodes = appState.customBarcodes,
                        geminiService = geminiService,
                        openFoodFactsService = openFoodFactsService,
                        onAiEstimateReady = { estimate ->
                            pendingReviewMeal = estimate
                        },
                        onSaveCustomBarcode = { newCustomBarcode ->
                            updateState {
                                it.copy(customBarcodes = it.customBarcodes + newCustomBarcode)
                            }
                            Toast.makeText(
                                context,
                                "Saved '${newCustomBarcode.name}' to local barcode database!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onError = { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    )

                    2 -> WeeklyReportScreen(appState = appState)
                }
            }
        }

        // Confetti & +XP celebration overlay on meal save
        MealLoggedCelebrationOverlay(
            visible = celebrationXp != null,
            xpGained = celebrationXp ?: 25,
            mascotName = appState.effectiveMascotName(),
            onDismiss = { celebrationXp = null }
        )
    }

    if (showQuickLogSheet) {
        QuickLogBottomSheet(
            species = appState.mascotSpecies,
            mascotName = appState.effectiveMascotName(),
            selectedSlot = pendingMealSlot,
            onSelectSlot = { pendingMealSlot = it },
            onChooseMode = { mode ->
                activeLogMode = mode
                showQuickLogSheet = false
                selectedTab = 1
            },
            onSuggestRecipe = {
                showQuickLogSheet = false
                triggerRecipeSuggestion()
            },
            onDismiss = { showQuickLogSheet = false }
        )
    }

    if (isGeneratingRecipe) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = NutriTrackColors.CardWhite,
            title = { Text("AI Chef at Work", fontWeight = FontWeight.ExtraBold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(8.dp)
                ) {
                    CircularProgressIndicator(color = NutriTrackColors.PrimaryEmerald)
                    Text("Analyzing intake and crafting a personalized recipe...")
                }
            },
            confirmButton = {}
        )
    }

    suggestedRecipe?.let { recipe ->
        RecipeSuggestionDialog(
            recipe = recipe,
            onDismiss = { suggestedRecipe = null },
            onLogRecipe = { estimate ->
                suggestedRecipe = null
                pendingReviewMeal = estimate
            }
        )
    }

    // Activity result launchers for JSON Backup & Restore
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val backupJson = repository.exportBackupJson(appState)
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(backupJson.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Backup exported successfully!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val jsonText = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: ""
                val result = repository.importBackupJson(jsonText)
                result.onSuccess { restoredState ->
                    updateState { restoredState }
                    Toast.makeText(
                        context,
                        "Restored ${restoredState.meals.size} meals and ${restoredState.customBarcodes.size} custom barcodes!",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Invalid backup JSON file: ${err.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Import failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    pendingReviewMeal?.let { draft ->
        ReviewAndAdjustDialog(
            initialEstimate = draft,
            initialSlot = pendingMealSlot,
            targetDate = selectedDate,
            apiKey = appState.customApiKey,
            geminiService = geminiService,
            onDismiss = { pendingReviewMeal = null },
            onConfirmSave = { finalEntry ->
                val dayKey = finalEntry.dateIso
                val isFirstMealOfDay = appState.meals.none { it.dateIso == dayKey }
                val earnedXp = if (isFirstMealOfDay) 40 else 25
                updateState {
                    it.copy(
                        meals = listOf(finalEntry) + it.meals,
                        totalXp = it.totalXp + earnedXp
                    )
                }
                pendingReviewMeal = null
                selectedTab = 0
                celebrationXp = earnedXp
            }
        )
    }

    if (showGoalSettingsDialog) {
        GoalAndApiSettingsDialog(
            currentState = appState,
            onDismiss = { showGoalSettingsDialog = false },
            onSave = { newCalGoal, newWaterGoal, newApiKey, newSpecies, newPetName ->
                updateState {
                    it.copy(
                        dailyCalorieGoal = newCalGoal,
                        dailyWaterGoalMl = newWaterGoal,
                        customApiKey = newApiKey,
                        mascotSpecies = newSpecies,
                        mascotName = newPetName
                    )
                }
                showGoalSettingsDialog = false
            },
            onExportBackup = {
                exportLauncher.launch("NutriTrack_Backup_${LocalDate.now()}.json")
            },
            onImportBackup = {
                importLauncher.launch(arrayOf("application/json", "*/*"))
            }
        )
    }
}

@Composable
private fun NutriTrackBottomBar(
    selectedTab: Int,
    onSelectToday: () -> Unit,
    onSelectInsights: () -> Unit,
    onCenterPlusClick: () -> Unit
) {
    Surface(
        color = NutriTrackColors.CardWhite,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BottomNavTabItem(
                label = "Today",
                icon = Icons.Default.Home,
                selected = selectedTab == 0,
                onClick = onSelectToday
            )

            // Prominent center '+' quick-log button
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(8.dp, CircleShape, ambientColor = NutriTrackColors.AccentCoral)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(NutriTrackColors.AccentCoral, Color(0xFFFF8C42))
                        )
                    )
                    .clickable(onClick = onCenterPlusClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Quick Log Meal",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            BottomNavTabItem(
                label = "Insights",
                icon = Icons.Default.Insights,
                selected = selectedTab == 2,
                onClick = onSelectInsights
            )
        }
    }
}

@Composable
private fun BottomNavTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activeColor = NutriTrackColors.PrimaryEmerald
    val inactiveColor = NutriTrackColors.TextSecondary

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (selected) NutriTrackColors.SurfaceMint else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else inactiveColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) activeColor else inactiveColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickLogBottomSheet(
    species: MascotSpecies,
    mascotName: String,
    selectedSlot: MealSlot,
    onSelectSlot: (MealSlot) -> Unit,
    onChooseMode: (LogInputMode) -> Unit,
    onSuggestRecipe: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NutriTrackColors.BackgroundCream,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MascotMiniBadge(species = species)
                Column {
                    Text(
                        text = "Feed $mascotName!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary
                    )
                    Text(
                        text = "Pick a meal slot and how you'd like to log it:",
                        style = MaterialTheme.typography.bodySmall,
                        color = NutriTrackColors.TextSecondary
                    )
                }
            }

            // Meal Slot Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MealSlot.entries.forEach { slot ->
                    FilterChip(
                        selected = slot == selectedSlot,
                        onClick = { onSelectSlot(slot) },
                        label = {
                            Text(
                                "${slot.emoji} ${slot.label}",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NutriTrackColors.TextPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = NutriTrackColors.CardWhite
                        )
                    )
                }
            }

            // 2x2 Quick Action Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickLogTile(
                    emoji = "📸",
                    title = "Snap Photo",
                    subtitle = "AI Vision scan",
                    bgColor = NutriTrackColors.SurfaceMint,
                    accentColor = NutriTrackColors.PrimaryEmerald,
                    modifier = Modifier.weight(1f),
                    onClick = { onChooseMode(LogInputMode.PHOTO) }
                )
                QuickLogTile(
                    emoji = "✍️",
                    title = "Describe Meal",
                    subtitle = "Type dish & qty",
                    bgColor = NutriTrackColors.SurfacePeach,
                    accentColor = NutriTrackColors.AccentCoral,
                    modifier = Modifier.weight(1f),
                    onClick = { onChooseMode(LogInputMode.TEXT) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickLogTile(
                    emoji = "🏷️",
                    title = "Scan Barcode",
                    subtitle = "OpenFoodFacts",
                    bgColor = NutriTrackColors.SurfaceSky,
                    accentColor = NutriTrackColors.WaterCyan,
                    modifier = Modifier.weight(1f),
                    onClick = { onChooseMode(LogInputMode.BARCODE) }
                )
                QuickLogTile(
                    emoji = "⚡",
                    title = "From History",
                    subtitle = "One-tap re-log",
                    bgColor = NutriTrackColors.SurfaceLavender,
                    accentColor = NutriTrackColors.MacroFat,
                    modifier = Modifier.weight(1f),
                    onClick = { onChooseMode(LogInputMode.HISTORY) }
                )
            }

            // Full-width AI Chef Recipe CTA
            Surface(
                onClick = onSuggestRecipe,
                shape = RoundedCornerShape(20.dp),
                color = NutriTrackColors.SurfaceBerry,
                border = BorderStroke(1.dp, NutriTrackColors.HeartPink.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("✨", fontSize = 22.sp)
                        Column {
                            Text(
                                text = "AI Chef Recipe Idea",
                                fontWeight = FontWeight.ExtraBold,
                                color = NutriTrackColors.TextPrimary
                            )
                            Text(
                                text = "Tailored to your remaining calories & macros",
                                style = MaterialTheme.typography.labelSmall,
                                color = NutriTrackColors.TextSecondary
                            )
                        }
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = NutriTrackColors.HeartPink
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickLogTile(
    emoji: String,
    title: String,
    subtitle: String,
    bgColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(emoji, fontSize = 26.sp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = NutriTrackColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun TodayDashboardScreen(
    appState: AppStateData,
    selectedDate: LocalDate,
    mascotStatus: MascotStatus,
    onSelectDate: (LocalDate) -> Unit,
    onAddWater: (Int) -> Unit,
    onSetWaterMl: (Int) -> Unit,
    onDeleteMeal: (String) -> Unit,
    onOpenGoalDialog: () -> Unit,
    onOpenQuickLogForSlot: (MealSlot) -> Unit,
    onSuggestRecipeClick: () -> Unit
) {
    val summary = remember(appState, selectedDate) {
        NutritionAnalyzer.summarizeDay(selectedDate, appState.meals, appState.waterLogs)
    }
    val dayMeals = remember(appState, selectedDate) {
        appState.meals.filter { it.dateIso == selectedDate.toString() }
    }
    val mealsBySlot = remember(dayMeals) {
        dayMeals.groupBy { it.resolvedSlot() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            InteractiveWeekCalendarStrip(
                selectedDate = selectedDate,
                appState = appState,
                onSelectDate = onSelectDate
            )
        }

        item {
            MascotCompanionCard(
                species = appState.mascotSpecies,
                status = mascotStatus,
                onCtaClick = { slot -> onOpenQuickLogForSlot(slot) },
                onSwitchPetClick = onOpenGoalDialog
            )
        }

        item {
            CaloriesLeftAndMacrosCard(
                summary = summary,
                calorieGoal = appState.dailyCalorieGoal,
                onEditGoalClick = onOpenGoalDialog
            )
        }

        item {
            VisualHydrationCard(
                waterMl = summary.waterMl,
                waterGoalMl = appState.dailyWaterGoalMl,
                onSetWaterMl = onSetWaterMl,
                onAddWater = onAddWater
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedDate == LocalDate.now()) "Today's Meals" else "Meals • ${selectedDate.dayOfMonth} ${selectedDate.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = NutriTrackColors.TextPrimary
                )
                Text(
                    text = "${dayMeals.size} logged",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = NutriTrackColors.TextSecondary
                )
            }
        }

        items(MealSlot.entries, key = { it.name }) { slot ->
            MealSlotSectionCard(
                slot = slot,
                meals = mealsBySlot[slot].orEmpty(),
                calorieGoal = appState.dailyCalorieGoal,
                onAddForSlot = onOpenQuickLogForSlot,
                onDeleteMeal = onDeleteMeal
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NutriTrackColors.SurfacePeach),
                border = BorderStroke(1.dp, NutriTrackColors.AccentCoral.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "✨ Need Meal Inspiration?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Ask AI Chef for a recipe tailored to fill your remaining calories and macro targets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NutriTrackColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onSuggestRecipeClick,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.AccentCoral),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Suggest Meal Recipe", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun MacroPill(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NutriTrackColors.TextSecondary)
        Surface(
            color = color.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Text(
                text = value,
                color = color,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun LogMealScreen(
    apiKey: String,
    activeMode: LogInputMode,
    onModeChange: (LogInputMode) -> Unit,
    selectedDate: LocalDate,
    targetSlot: MealSlot,
    previousMeals: List<MealEntry>,
    customBarcodes: List<CustomBarcodeItem>,
    geminiService: GeminiNutritionService,
    openFoodFactsService: OpenFoodFactsService,
    onAiEstimateReady: (AiMealEstimate) -> Unit,
    onSaveCustomBarcode: (CustomBarcodeItem) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mealText by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("1 portion (approx 300g)") }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoHint by remember { mutableStateOf("") }

    var consumedGramsInput by remember { mutableStateOf("100") }
    var manualBarcodeInput by remember { mutableStateOf("") }
    var lastScannedBarcode by remember { mutableStateOf<String?>(null) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var pendingCustomBarcodeModal by remember { mutableStateOf<String?>(null) }

    val barcodeScanner = remember(context) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_QR_CODE
            )
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options)
    }

    fun fetchBarcodeNutrition(barcodeValue: String) {
        val cleanBarcode = barcodeValue.trim()
        if (cleanBarcode.isBlank()) {
            onError("Please enter or scan a valid barcode.")
            return
        }
        val grams = consumedGramsInput.toFloatOrNull()?.coerceIn(1f, 5000f) ?: 100f

        val localMatch = customBarcodes.find { it.barcode.equals(cleanBarcode, ignoreCase = true) }
        if (localMatch != null) {
            onAiEstimateReady(localMatch.toAiMealEstimate(grams))
            return
        }

        isAnalyzing = true
        scope.launch {
            val result = openFoodFactsService.lookupBarcode(cleanBarcode, grams)
            isAnalyzing = false
            result.onSuccess { estimate ->
                onAiEstimateReady(estimate)
            }.onFailure {
                pendingCustomBarcodeModal = cleanBarcode
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) capturedBitmap = bitmap
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraLauncher.launch()
        else onError("Camera permission is required to capture meal photos.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Date & slot context pill
        Surface(
            shape = RoundedCornerShape(50),
            color = NutriTrackColors.SurfaceMint,
            border = BorderStroke(1.dp, NutriTrackColors.PrimaryEmerald.copy(alpha = 0.2f))
        ) {
            Text(
                text = "Saving to ${targetSlot.emoji} ${targetSlot.label} • ${if (selectedDate == LocalDate.now()) "Today" else selectedDate.toString()}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = NutriTrackColors.PrimaryEmeraldDark,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        // Sleek Segmented Mode Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(NutriTrackColors.CardWhite)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LogInputMode.entries.forEach { mode ->
                val isSelected = mode == activeMode
                Surface(
                    onClick = { onModeChange(mode) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) NutriTrackColors.TextPrimary else Color.Transparent,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(mode.emoji, fontSize = 15.sp)
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else NutriTrackColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        when (activeMode) {
            LogInputMode.PHOTO -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                    border = BorderStroke(1.dp, NutriTrackColors.BorderSoft)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            "📸 Snap Meal Photo (AI Vision)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Take a clear photo of your plate and Gemini AI will detect ingredients, portions, and macros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NutriTrackColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        if (capturedBitmap != null) {
                            Image(
                                bitmap = capturedBitmap!!.asImageBitmap(),
                                contentDescription = "Captured Meal",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(NutriTrackColors.SurfaceMint)
                                    .clickable {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) cameraLauncher.launch()
                                        else permissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = NutriTrackColors.PrimaryEmerald,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.CameraAlt,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "Tap to Take Meal Photo",
                                        fontWeight = FontWeight.Bold,
                                        color = NutriTrackColors.PrimaryEmeraldDark
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = photoHint,
                            onValueChange = { photoHint = it },
                            label = { Text("Optional context (e.g., 'half portion, olive oil')") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) cameraLauncher.launch()
                                    else permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (capturedBitmap == null) "Take Photo" else "Retake")
                            }

                            Button(
                                onClick = {
                                    val bmp = capturedBitmap ?: return@Button
                                    isAnalyzing = true
                                    scope.launch {
                                        val res = geminiService.analyzePhotoMeal(apiKey, bmp, photoHint)
                                        isAnalyzing = false
                                        res.onSuccess { onAiEstimateReady(it) }
                                            .onFailure { onError(it.localizedMessage ?: "Vision analysis failed") }
                                    }
                                },
                                enabled = capturedBitmap != null && !isAnalyzing,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.PrimaryEmerald),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isAnalyzing) "Scanning..." else "Analyze Photo")
                            }
                        }
                    }
                }
            }

            LogInputMode.TEXT -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                    border = BorderStroke(1.dp, NutriTrackColors.BorderSoft)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            "✍️ Describe Meal & Quantity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Write what you ate in plain English and let AI break down calories, macros, and ingredients.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NutriTrackColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = mealText,
                            onValueChange = { mealText = it },
                            label = { Text("Meal name or description") },
                            placeholder = { Text("e.g., Grilled salmon with quinoa and broccoli") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text("Quantity (in grams or portions)") },
                            placeholder = { Text("e.g., 350 grams or 1.5 portions") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                if (mealText.isBlank()) {
                                    onError("Please enter a meal description first.")
                                    return@Button
                                }
                                isAnalyzing = true
                                scope.launch {
                                    val res = geminiService.analyzeTextMeal(apiKey, mealText, quantityText)
                                    isAnalyzing = false
                                    res.onSuccess { onAiEstimateReady(it) }
                                        .onFailure { onError(it.localizedMessage ?: "AI analysis failed") }
                                }
                            },
                            enabled = !isAnalyzing,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.AccentCoral),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isAnalyzing) "Analyzing..." else "Analyze Meal with AI")
                        }
                    }
                }
            }

            LogInputMode.BARCODE -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                    border = BorderStroke(1.dp, NutriTrackColors.BorderSoft)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            "🏷️ Scan Barcode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Searches OpenFoodFacts and your local custom barcode DB, scaling 100g values to your portion.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NutriTrackColors.TextSecondary
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = consumedGramsInput,
                            onValueChange = { consumedGramsInput = it },
                            label = { Text("Consumed Portion Weight (grams)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                barcodeScanner.startScan()
                                    .addOnSuccessListener { barcode ->
                                        val rawValue = barcode.rawValue
                                        if (!rawValue.isNullOrBlank()) {
                                            lastScannedBarcode = rawValue
                                            manualBarcodeInput = rawValue
                                            fetchBarcodeNutrition(rawValue)
                                        } else {
                                            onError("Could not read barcode digits.")
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        onError("Barcode scan canceled or failed: ${e.localizedMessage}")
                                    }
                            },
                            enabled = !isAnalyzing,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.WaterCyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isAnalyzing) "Looking up Product..." else "Scan Product Barcode")
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualBarcodeInput,
                                onValueChange = { manualBarcodeInput = it },
                                label = { Text("Or enter EAN/UPC barcode") },
                                placeholder = { Text("e.g., 8076800195057") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            OutlinedButton(
                                onClick = { fetchBarcodeNutrition(manualBarcodeInput) },
                                enabled = manualBarcodeInput.isNotBlank() && !isAnalyzing,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Lookup")
                            }
                        }

                        lastScannedBarcode?.let { code ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Last scanned code: $code",
                                style = MaterialTheme.typography.labelSmall,
                                color = NutriTrackColors.WaterCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            LogInputMode.HISTORY -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                    border = BorderStroke(1.dp, NutriTrackColors.BorderSoft)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            "⚡ Quick Log from History",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Re-log recent favorites or search past meals to tweak portions and save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NutriTrackColors.TextSecondary
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        var searchQuery by remember { mutableStateOf("") }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            label = { Text("Search previous meals...") },
                            placeholder = { Text("e.g. Oats, Chicken Salad, Pasta...") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val filteredMeals = remember(previousMeals, searchQuery) {
                            val sorted = previousMeals.sortedByDescending { it.timestamp }
                            val distinct = mutableListOf<MealEntry>()
                            val seen = mutableSetOf<String>()
                            for (m in sorted) {
                                val key = m.name.trim().lowercase()
                                if (seen.add(key)) distinct.add(m)
                            }
                            if (searchQuery.isBlank()) {
                                distinct.take(15)
                            } else {
                                distinct.filter {
                                    it.name.contains(searchQuery, ignoreCase = true) ||
                                        it.ingredients.any { ing -> ing.contains(searchQuery, ignoreCase = true) }
                                }
                            }
                        }

                        if (previousMeals.isEmpty()) {
                            Text(
                                "No previous meals logged yet. Snap or describe a meal to build your history!",
                                style = MaterialTheme.typography.bodySmall,
                                color = NutriTrackColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else if (filteredMeals.isEmpty()) {
                            Text(
                                "No previous meals found matching '$searchQuery'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            if (searchQuery.isBlank()) {
                                Text(
                                    "Recent Favorites:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NutriTrackColors.MacroFat
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    items(filteredMeals.take(8)) { meal ->
                                        Surface(
                                            onClick = {
                                                onAiEstimateReady(
                                                    AiMealEstimate(
                                                        mealName = meal.name,
                                                        estimatedQuantity = meal.quantityDescription,
                                                        ingredients = meal.ingredients.ifEmpty { listOf(meal.name) },
                                                        calories = meal.calories,
                                                        proteinGrams = meal.proteinGrams,
                                                        carbsGrams = meal.carbsGrams,
                                                        fatGrams = meal.fatGrams,
                                                        fiberGrams = meal.fiberGrams,
                                                        healthTip = "Re-logged from history (${meal.quantityDescription})."
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = NutriTrackColors.SurfaceLavender
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .widthIn(max = 170.dp)
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    meal.name,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${meal.calories} kcal • ★${meal.resolvedHealthScore()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NutriTrackColors.MacroFat,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredMeals.forEach { meal ->
                                    Surface(
                                        onClick = {
                                            onAiEstimateReady(
                                                AiMealEstimate(
                                                    mealName = meal.name,
                                                    estimatedQuantity = meal.quantityDescription,
                                                    ingredients = meal.ingredients.ifEmpty { listOf(meal.name) },
                                                    calories = meal.calories,
                                                    proteinGrams = meal.proteinGrams,
                                                    carbsGrams = meal.carbsGrams,
                                                    fatGrams = meal.fatGrams,
                                                    fiberGrams = meal.fiberGrams,
                                                    healthTip = "Re-logged from history (${meal.quantityDescription})."
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = NutriTrackColors.BackgroundCream,
                                        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    meal.name,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Text(
                                                    "${meal.calories} kcal • ${meal.quantityDescription}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = NutriTrackColors.TextSecondary
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = NutriTrackColors.SurfaceMint,
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Add,
                                                        contentDescription = "Log Meal",
                                                        tint = NutriTrackColors.PrimaryEmerald,
                                                        modifier = Modifier.size(18.dp)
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
        }
    }

    pendingCustomBarcodeModal?.let { unknownBarcode ->
        CreateCustomBarcodeDialog(
            barcode = unknownBarcode,
            defaultGrams = consumedGramsInput.toFloatOrNull()?.coerceIn(1f, 5000f) ?: 100f,
            onDismiss = { pendingCustomBarcodeModal = null },
            onSave = { newItem ->
                onSaveCustomBarcode(newItem)
                val grams = consumedGramsInput.toFloatOrNull()?.coerceIn(1f, 5000f) ?: 100f
                onAiEstimateReady(newItem.toAiMealEstimate(grams))
                pendingCustomBarcodeModal = null
            }
        )
    }
}

@Composable
fun ReviewAndAdjustDialog(
    initialEstimate: AiMealEstimate,
    initialSlot: MealSlot,
    targetDate: LocalDate,
    apiKey: String,
    geminiService: GeminiNutritionService,
    onDismiss: () -> Unit,
    onConfirmSave: (MealEntry) -> Unit
) {
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(initialEstimate.mealName) }
    var quantityText by remember { mutableStateOf(initialEstimate.estimatedQuantity) }
    var ingredientsText by remember { mutableStateOf(initialEstimate.ingredients.joinToString(", ")) }
    var selectedSlot by remember { mutableStateOf(initialSlot) }

    val baseCalories = remember(initialEstimate) { initialEstimate.calories }
    val baseProtein = remember(initialEstimate) { initialEstimate.proteinGrams }
    val baseCarbs = remember(initialEstimate) { initialEstimate.carbsGrams }
    val baseFat = remember(initialEstimate) { initialEstimate.fatGrams }
    val baseFiber = remember(initialEstimate) { initialEstimate.fiberGrams }

    var portionMultiplier by remember { mutableFloatStateOf(1.0f) }
    var componentsList by remember { mutableStateOf(initialEstimate.components) }

    var caloriesStr by remember { mutableStateOf(initialEstimate.calories.toString()) }
    var proteinStr by remember { mutableStateOf(initialEstimate.proteinGrams.toString()) }
    var carbsStr by remember { mutableStateOf(initialEstimate.carbsGrams.toString()) }
    var fatStr by remember { mutableStateOf(initialEstimate.fatGrams.toString()) }
    var fiberStr by remember { mutableStateOf(initialEstimate.fiberGrams.toString()) }

    var editingComponentIndex by remember { mutableStateOf<Int?>(null) }
    var componentAdjustPrompt by remember { mutableStateOf("") }
    var isAnalyzingComponent by remember { mutableStateOf(false) }

    val liveScore = NutritionAnalyzer.computeMealHealthScore(
        calories = caloriesStr.toIntOrNull() ?: 0,
        proteinG = proteinStr.toFloatOrNull() ?: 0f,
        carbsG = carbsStr.toFloatOrNull() ?: 0f,
        fatG = fatStr.toFloatOrNull() ?: 0f,
        fiberG = fiberStr.toFloatOrNull() ?: 0f
    )

    fun applyScale(scale: Float) {
        portionMultiplier = scale.coerceIn(0.1f, 10.0f)
        if (componentsList.isNotEmpty()) {
            val scaledComponents = initialEstimate.components.map { comp ->
                comp.copy(
                    calories = kotlin.math.round(comp.calories * scale).toInt(),
                    proteinGrams = kotlin.math.round(comp.proteinGrams * scale * 10f) / 10f,
                    carbsGrams = kotlin.math.round(comp.carbsGrams * scale * 10f) / 10f,
                    fatGrams = kotlin.math.round(comp.fatGrams * scale * 10f) / 10f,
                    fiberGrams = kotlin.math.round(comp.fiberGrams * scale * 10f) / 10f
                )
            }
            componentsList = scaledComponents
        }
        caloriesStr = kotlin.math.round(baseCalories * scale).toInt().toString()
        proteinStr = (kotlin.math.round(baseProtein * scale * 10f) / 10f).toString()
        carbsStr = (kotlin.math.round(baseCarbs * scale * 10f) / 10f).toString()
        fatStr = (kotlin.math.round(baseFat * scale * 10f) / 10f).toString()
        fiberStr = (kotlin.math.round(baseFiber * scale * 10f) / 10f).toString()
    }

    fun recalculateFromComponents() {
        if (componentsList.isNotEmpty()) {
            caloriesStr = componentsList.sumOf { it.calories }.toString()
            proteinStr = (kotlin.math.round(componentsList.sumOf { it.proteinGrams.toDouble() } * 10) / 10f).toString()
            carbsStr = (kotlin.math.round(componentsList.sumOf { it.carbsGrams.toDouble() } * 10) / 10f).toString()
            fatStr = (kotlin.math.round(componentsList.sumOf { it.fatGrams.toDouble() } * 10) / 10f).toString()
            fiberStr = (kotlin.math.round(componentsList.sumOf { it.fiberGrams.toDouble() } * 10) / 10f).toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriTrackColors.CardWhite,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Review & Save Meal", fontWeight = FontWeight.ExtraBold)
                HealthScoreBadge(score = liveScore)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Meal slot chip selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MealSlot.entries.forEach { slot ->
                        FilterChip(
                            selected = slot == selectedSlot,
                            onClick = { selectedSlot = slot },
                            label = { Text("${slot.emoji} ${slot.label}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NutriTrackColors.TextPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Meal Name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NutriTrackColors.SurfaceMint
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Adjust Portion Scale:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NutriTrackColors.PrimaryEmeraldDark
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { scale ->
                                FilterChip(
                                    selected = abs(portionMultiplier - scale) < 0.05f,
                                    onClick = {
                                        applyScale(scale)
                                        quantityText = if (scale == 1.0f) initialEstimate.estimatedQuantity else "${scale}x (${initialEstimate.estimatedQuantity})"
                                    },
                                    label = { Text("${scale}x", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text("Quantity Description") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

                if (componentsList.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = NutriTrackColors.BackgroundCream
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Detected Components (${componentsList.size}):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NutriTrackColors.PrimaryEmeraldDark
                                )
                                Text(
                                    "Tap to edit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NutriTrackColors.TextSecondary
                                )
                            }

                            componentsList.forEachIndexed { index, comp ->
                                Surface(
                                    onClick = {
                                        editingComponentIndex = index
                                        componentAdjustPrompt = comp.quantityDescription
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = NutriTrackColors.CardWhite
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(comp.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text("${comp.quantityDescription} • ${comp.calories} kcal", style = MaterialTheme.typography.bodySmall, color = NutriTrackColors.TextSecondary)
                                            Text("P: ${comp.proteinGrams}g | C: ${comp.carbsGrams}g | F: ${comp.fatGrams}g", style = MaterialTheme.typography.labelSmall, color = NutriTrackColors.PrimaryEmerald)
                                        }
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = "Adjust Component",
                                            tint = NutriTrackColors.PrimaryEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = ingredientsText,
                    onValueChange = { ingredientsText = it },
                    label = { Text("Detected Ingredients (comma-separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = caloriesStr,
                        onValueChange = { caloriesStr = it },
                        label = { Text("Calories") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = proteinStr,
                        onValueChange = { proteinStr = it },
                        label = { Text("Protein (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbsStr,
                        onValueChange = { carbsStr = it },
                        label = { Text("Carbs (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = fatStr,
                        onValueChange = { fatStr = it },
                        label = { Text("Fat (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = fiberStr,
                        onValueChange = { fiberStr = it },
                        label = { Text("Fiber (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cal = caloriesStr.toIntOrNull() ?: 0
                    val prot = proteinStr.toFloatOrNull() ?: 0f
                    val carbs = carbsStr.toFloatOrNull() ?: 0f
                    val fat = fatStr.toFloatOrNull() ?: 0f
                    val fiber = fiberStr.toFloatOrNull() ?: 0f
                    val entry = MealEntry(
                        dateIso = targetDate.toString(),
                        name = name.ifBlank { "Logged Meal" },
                        quantityDescription = quantityText.ifBlank { "1 portion" },
                        ingredients = ingredientsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        calories = cal,
                        proteinGrams = prot,
                        carbsGrams = carbs,
                        fatGrams = fat,
                        fiberGrams = fiber,
                        aiNotes = initialEstimate.healthTip,
                        mealSlot = selectedSlot,
                        mealSlotAssigned = true,
                        healthScore = NutritionAnalyzer.computeMealHealthScore(cal, prot, carbs, fat, fiber)
                    )
                    onConfirmSave(entry)
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.PrimaryEmerald)
            ) {
                Text("Save Meal", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    editingComponentIndex?.let { index ->
        val targetComp = componentsList.getOrNull(index) ?: return@let
        AlertDialog(
            onDismissRequest = { editingComponentIndex = null },
            containerColor = NutriTrackColors.CardWhite,
            title = { Text("Adjust '${targetComp.name}'", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Describe your adjustment (e.g., '180g steamed carrots with butter'):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = componentAdjustPrompt,
                        onValueChange = { componentAdjustPrompt = it },
                        label = { Text("Component adjustment") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (componentAdjustPrompt.isBlank()) return@Button
                        isAnalyzingComponent = true
                        scope.launch {
                            val res = geminiService.analyzeComponentText(
                                apiKey = apiKey,
                                componentName = targetComp.name,
                                descriptionInput = componentAdjustPrompt
                            )
                            isAnalyzingComponent = false
                            res.onSuccess { updatedComp ->
                                val updatedList = componentsList.toMutableList()
                                updatedList[index] = updatedComp
                                componentsList = updatedList
                                recalculateFromComponents()
                                editingComponentIndex = null
                            }
                        }
                    },
                    enabled = !isAnalyzingComponent && componentAdjustPrompt.isNotBlank(),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isAnalyzingComponent) "Analyzing..." else "AI Re-Analyze")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingComponentIndex = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun WeeklyReportScreen(appState: AppStateData) {
    val report = remember(appState) {
        NutritionAnalyzer.generateWeeklyReport(appState)
    }
    val streakInfo = remember(appState.meals) {
        NutritionAnalyzer.calculateStreaks(appState.meals)
    }
    val scoreColor = healthScoreColor(report.healthyScore)
    val animatedScore by animateFloatAsState(
        targetValue = (report.healthyScore / 100f).coerceIn(0f, 1f),
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "weekly_score"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Weekly Healthy Score Card
        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(NutriTrackColors.SurfaceMint, NutriTrackColors.SurfaceSky)
                            )
                        )
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 11.dp.toPx()
                            val sz = Size(size.width - strokePx, size.height - strokePx)
                            val tl = Offset(strokePx / 2f, strokePx / 2f)
                            drawArc(
                                color = Color.White.copy(alpha = 0.8f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = tl,
                                size = sz,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            if (animatedScore > 0.01f) {
                                drawArc(
                                    color = scoreColor,
                                    startAngle = -90f,
                                    sweepAngle = animatedScore * 360f,
                                    useCenter = false,
                                    topLeft = tl,
                                    size = sz,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${report.healthyScore}",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Black,
                                color = NutriTrackColors.TextPrimary
                            )
                            Text(
                                text = "/ 100",
                                style = MaterialTheme.typography.labelSmall,
                                color = NutriTrackColors.TextSecondary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Weekly Healthy Score",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.TextPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MascotMiniBadge(species = appState.mascotSpecies, modifier = Modifier.size(30.dp))
                            Text(
                                text = when {
                                    report.healthyScore >= 80 -> "${appState.effectiveMascotName()} is SO proud of you!"
                                    report.healthyScore >= 55 -> "Great balance—tiny tweaks boost it higher!"
                                    report.healthyScore > 0 -> "Let's build momentum together!"
                                    else -> "Log a meal to unlock your score!"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NutriTrackColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 4-Tile Consistency & Streak Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InsightStatCard("🔥", "Current Streak", "${streakInfo.currentStreak} days", NutriTrackColors.SurfacePeach, Modifier.weight(1f))
                    InsightStatCard("🏆", "Best Streak", "${streakInfo.bestStreak} days", NutriTrackColors.SurfaceBerry, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InsightStatCard("📅", "Active Days", "${streakInfo.activeDaysLast7} / 7", NutriTrackColors.SurfaceMint, Modifier.weight(1f))
                    InsightStatCard("💧", "Avg Water", "${report.avgWaterMl} ml", NutriTrackColors.SurfaceSky, Modifier.weight(1f))
                }
            }
        }

        // Macro Calorie Split Bar Card
        item {
            val totalMacroCals = (report.avgProteinG * 4f + report.avgCarbsG * 4f + report.avgFatG * 9f).coerceAtLeast(1f)
            val protPct = ((report.avgProteinG * 4f / totalMacroCals) * 100f).roundToInt()
            val carbPct = ((report.avgCarbsG * 4f / totalMacroCals) * 100f).roundToInt()
            val fatPct = (100 - protPct - carbPct).coerceAtLeast(0)

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Macro Energy Split",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(NutriTrackColors.SurfaceWarmMuted)
                    ) {
                        if (report.avgCalories > 0) {
                            if (protPct > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(protPct.toFloat())
                                        .fillMaxHeight()
                                        .background(NutriTrackColors.MacroProtein)
                                )
                            }
                            if (carbPct > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(carbPct.toFloat())
                                        .fillMaxHeight()
                                        .background(NutriTrackColors.MacroCarbs)
                                )
                            }
                            if (fatPct > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(fatPct.toFloat())
                                        .fillMaxHeight()
                                        .background(NutriTrackColors.MacroFat)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MacroPill("Protein $protPct%", "${report.avgProteinG.toInt()}g", NutriTrackColors.MacroProtein)
                        MacroPill("Carbs $carbPct%", "${report.avgCarbsG.toInt()}g", NutriTrackColors.MacroCarbs)
                        MacroPill("Fat $fatPct%", "${report.avgFatG.toInt()}g", NutriTrackColors.MacroFat)
                        MacroPill("Fiber", "${report.avgFiberG.toInt()}g", NutriTrackColors.MacroFiber)
                    }
                }
            }
        }

        // Colorful 7-Day Calorie Trend Chart
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "7-Day Calorie Trend",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NutriTrackColors.TextPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = NutriTrackColors.SurfacePeach
                        ) {
                            Text(
                                "Goal ${appState.dailyCalorieGoal}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NutriTrackColors.AccentCoral,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    val maxCal = maxOf(
                        appState.dailyCalorieGoal,
                        report.dailySummaries.maxOfOrNull { it.second.calories } ?: 1
                    ).coerceAtLeast(1)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    ) {
                        val slotW = size.width / report.dailySummaries.size
                        val barWidth = slotW * 0.52f
                        val goalY = size.height * (1f - (appState.dailyCalorieGoal.toFloat() / maxCal))

                        drawLine(
                            color = NutriTrackColors.XpGold,
                            start = Offset(0f, goalY),
                            end = Offset(size.width, goalY),
                            strokeWidth = 4f
                        )

                        report.dailySummaries.forEachIndexed { index, (_, summary) ->
                            val x = index * slotW + (slotW - barWidth) / 2f
                            // Track bar
                            drawRoundRect(
                                color = NutriTrackColors.SurfaceWarmMuted,
                                topLeft = Offset(x, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = CornerRadius(14f, 14f)
                            )
                            val ratio = (summary.calories.toFloat() / maxCal).coerceIn(0f, 1f)
                            val barHeight = size.height * ratio
                            if (barHeight > 0f) {
                                val barColor = if (summary.calories > appState.dailyCalorieGoal) {
                                    NutriTrackColors.HeartPink
                                } else {
                                    NutriTrackColors.PrimaryEmeraldBright
                                }
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - barHeight),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(14f, 14f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        report.dailySummaries.forEach { (date, sum) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NutriTrackColors.TextPrimary
                                )
                                Text(
                                    "${sum.calories}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = NutriTrackColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Actionable Insights
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NutriTrackColors.CardWhite),
                border = BorderStroke(1.dp, NutriTrackColors.BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Smart Coach Insights",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = NutriTrackColors.TextPrimary
                    )
                    report.insights.forEach { insight ->
                        val isPositive = insight.startsWith("On-Target") || insight.startsWith("Solid")
                        val isHydration = insight.startsWith("Hydration")
                        val bg = when {
                            isPositive -> NutriTrackColors.SurfaceMint
                            isHydration -> NutriTrackColors.SurfaceSky
                            else -> NutriTrackColors.SurfacePeach
                        }
                        val tint = when {
                            isPositive -> NutriTrackColors.PrimaryEmerald
                            isHydration -> NutriTrackColors.WaterCyan
                            else -> NutriTrackColors.AccentCoral
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isPositive -> Icons.Default.CheckCircle
                                        isHydration -> Icons.Default.WaterDrop
                                        else -> Icons.Default.Lightbulb
                                    },
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    insight,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NutriTrackColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatCard(
    emoji: String,
    label: String,
    value: String,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(emoji, fontSize = 20.sp)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = NutriTrackColors.TextPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = NutriTrackColors.TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun GoalAndApiSettingsDialog(
    currentState: AppStateData,
    onDismiss: () -> Unit,
    onSave: (Int, Int, String, MascotSpecies, String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    var calGoal by remember { mutableStateOf(currentState.dailyCalorieGoal.toString()) }
    var waterGoal by remember { mutableStateOf(currentState.dailyWaterGoalMl.toString()) }
    var apiKey by remember { mutableStateOf(currentState.customApiKey) }
    var selectedSpecies by remember { mutableStateOf(currentState.mascotSpecies) }
    var petNickname by remember { mutableStateOf(currentState.mascotName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriTrackColors.CardWhite,
        title = { Text("Companion, Goals & Backup", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Choose Your Companion",
                    style = MaterialTheme.typography.titleSmall,
                    color = NutriTrackColors.PrimaryEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MascotSpecies.entries.forEach { sp ->
                        val isSelected = sp == selectedSpecies
                        Surface(
                            onClick = { selectedSpecies = sp },
                            shape = RoundedCornerShape(18.dp),
                            color = if (isSelected) NutriTrackColors.SurfaceMint else NutriTrackColors.BackgroundCream,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) NutriTrackColors.PrimaryEmerald else NutriTrackColors.BorderSoft
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                MascotMiniBadge(species = sp, modifier = Modifier.size(44.dp))
                                Text(
                                    text = sp.speciesLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = NutriTrackColors.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = petNickname,
                    onValueChange = { petNickname = it },
                    label = { Text("Companion Nickname") },
                    placeholder = { Text(selectedSpecies.defaultName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                HorizontalDivider(color = NutriTrackColors.BorderSoft)

                Text(
                    "Daily Targets",
                    style = MaterialTheme.typography.titleSmall,
                    color = NutriTrackColors.PrimaryEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
                OutlinedTextField(
                    value = calGoal,
                    onValueChange = { calGoal = it },
                    label = { Text("Daily Max Calorie Goal (kcal)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = waterGoal,
                    onValueChange = { waterGoal = it },
                    label = { Text("Daily Water Goal (ml)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                HorizontalDivider(color = NutriTrackColors.BorderSoft)

                Text(
                    "Data Backup & Restore",
                    style = MaterialTheme.typography.titleSmall,
                    color = NutriTrackColors.PrimaryEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "Saved: ${currentState.meals.size} meals, ${currentState.customBarcodes.size} custom barcodes, ${currentState.totalXp} XP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NutriTrackColors.TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup")
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                }

                Text(
                    text = "NutriTrack AI v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NutriTrackColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        calGoal.toIntOrNull()?.coerceIn(800, 10000) ?: 2000,
                        waterGoal.toIntOrNull()?.coerceIn(500, 10000) ?: 2500,
                        apiKey.trim(),
                        selectedSpecies,
                        petNickname.trim()
                    )
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.PrimaryEmerald)
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun CreateCustomBarcodeDialog(
    barcode: String,
    defaultGrams: Float,
    onDismiss: () -> Unit,
    onSave: (CustomBarcodeItem) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var caloriesStr by remember { mutableStateOf("") }
    var proteinStr by remember { mutableStateOf("") }
    var carbsStr by remember { mutableStateOf("") }
    var fatStr by remember { mutableStateOf("") }
    var fiberStr by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriTrackColors.CardWhite,
        title = {
            Column {
                Text("Unknown Barcode: $barcode", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Product not found in OpenFoodFacts. Enter 100g values below (scales to ${defaultGrams.toInt()}g):",
                    style = MaterialTheme.typography.labelSmall,
                    color = NutriTrackColors.TextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Food Title / Name *") },
                    placeholder = { Text("e.g. Protein Bar") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Brand Name (Optional)") },
                    placeholder = { Text("e.g. FitBrand") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Text(
                    "Nutritional Values per 100g:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = NutriTrackColors.PrimaryEmerald
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = caloriesStr,
                        onValueChange = { caloriesStr = it },
                        label = { Text("Calories *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = proteinStr,
                        onValueChange = { proteinStr = it },
                        label = { Text("Protein (g) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbsStr,
                        onValueChange = { carbsStr = it },
                        label = { Text("Carbs (g) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = fatStr,
                        onValueChange = { fatStr = it },
                        label = { Text("Fat (g) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                OutlinedTextField(
                    value = fiberStr,
                    onValueChange = { fiberStr = it },
                    label = { Text("Fiber (g) (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                errorMessage?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        errorMessage = "Please enter a food title."
                        return@Button
                    }
                    val cal = caloriesStr.toIntOrNull()
                    val prot = proteinStr.toFloatOrNull()
                    val carbs = carbsStr.toFloatOrNull()
                    val fat = fatStr.toFloatOrNull()
                    val fiber = fiberStr.toFloatOrNull() ?: 0f

                    if (cal == null || cal < 0 || prot == null || prot < 0f || carbs == null || carbs < 0f || fat == null || fat < 0f) {
                        errorMessage = "Please enter valid numbers for 100g calories and main macros."
                        return@Button
                    }

                    onSave(
                        CustomBarcodeItem(
                            barcode = barcode,
                            name = title.trim(),
                            brand = brand.trim(),
                            caloriesPer100g = cal,
                            proteinPer100g = prot,
                            carbsPer100g = carbs,
                            fatPer100g = fat,
                            fiberPer100g = fiber
                        )
                    )
                },
                shape = RoundedCornerShape(50)
            ) {
                Text("Save & Log")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RecipeSuggestionDialog(
    recipe: RecipeSuggestion,
    onDismiss: () -> Unit,
    onLogRecipe: (AiMealEstimate) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NutriTrackColors.CardWhite,
        title = {
            Column {
                Text(recipe.recipeTitle, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = NutriTrackColors.PrimaryEmerald
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        recipe.prepAndCookTime,
                        style = MaterialTheme.typography.labelMedium,
                        color = NutriTrackColors.PrimaryEmerald
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NutriTrackColors.SurfaceMint
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = NutriTrackColors.PrimaryEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            recipe.summaryAndRationale,
                            style = MaterialTheme.typography.bodySmall,
                            color = NutriTrackColors.TextPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MacroPill("Cal", "${recipe.calories}", NutriTrackColors.PrimaryEmerald)
                    MacroPill("Protein", "${recipe.proteinGrams.toInt()}g", NutriTrackColors.MacroProtein)
                    MacroPill("Carbs", "${recipe.carbsGrams.toInt()}g", NutriTrackColors.MacroCarbs)
                    MacroPill("Fat", "${recipe.fatGrams.toInt()}g", NutriTrackColors.MacroFat)
                }

                Text("Ingredients:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NutriTrackColors.PrimaryEmeraldDark)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recipe.ingredientsList.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("• ", fontWeight = FontWeight.Bold, color = NutriTrackColors.PrimaryEmerald)
                            Text(item, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Text("Instructions:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NutriTrackColors.PrimaryEmeraldDark)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recipe.instructions.forEachIndexed { idx, step ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text("${idx + 1}. ", fontWeight = FontWeight.Bold, color = NutriTrackColors.PrimaryEmerald)
                            Text(step, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val estimate = AiMealEstimate(
                        mealName = recipe.recipeTitle,
                        estimatedQuantity = "1 serving (${recipe.prepAndCookTime})",
                        ingredients = recipe.ingredientsList,
                        calories = recipe.calories,
                        proteinGrams = recipe.proteinGrams,
                        carbsGrams = recipe.carbsGrams,
                        fatGrams = recipe.fatGrams,
                        fiberGrams = recipe.fiberGrams,
                        healthTip = recipe.summaryAndRationale
                    )
                    onLogRecipe(estimate)
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = NutriTrackColors.PrimaryEmerald)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Log This Meal", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
