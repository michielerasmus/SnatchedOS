package com.local.snatchedos

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.local.snatchedos.data.*
import com.local.snatchedos.domain.PlanGenerator
import com.local.snatchedos.health.HealthConnectManager
import com.local.snatchedos.workers.AccountabilityWorker
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccountabilityWorker.scheduleDailyCheck(this)
        setContent {
            MaterialTheme {
                SnatchedApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnatchedApp() {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context).dao() }
    val healthManager = remember { HealthConnectManager(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var healthConnected by remember { mutableStateOf(false) }
    var todaySteps by remember { mutableLongStateOf(0L) }
    var workoutSynced by remember { mutableStateOf(false) }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        healthConnected = granted.containsAll(healthManager.requiredPermissions)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (healthManager.isAvailable() && healthManager.hasAllPermissions()) {
            healthConnected = true
            val snap = healthManager.readTodayActivity()
            todaySteps = snap.totalSteps
            workoutSynced = snap.workoutCompleted
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SnatchedOS", fontWeight = FontWeight.Bold) },
                actions = {
                    if (!healthConnected && healthManager.isAvailable()) {
                        TextButton(onClick = {
                            healthPermissionLauncher.launch(healthManager.requiredPermissions)
                        }) { Text("Link Health") }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Today") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.DateRange, null) }, label = { Text("Week") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.Straighten, null) }, label = { Text("Metrics") })
                NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Icon(Icons.Default.MedicalServices, null) }, label = { Text("GLP-1") })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> TodayScreen(db, healthManager, healthConnected, todaySteps, workoutSynced)
                1 -> WeeklyPlanScreen()
                2 -> MetricsScreen(db, healthManager, healthConnected)
                3 -> Glp1Screen(db)
            }
        }
    }
}

@Composable
fun TodayScreen(
    db: SnatchedDao,
    health: HealthConnectManager,
    healthConnected: Boolean,
    steps: Long,
    workoutDone: Boolean
) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    val todayPlan = remember { PlanGenerator.generateWeeklyPlan().first { it.day == today.dayOfWeek } }
    val foodLogs by db.getFoodForDate(today.toString()).collectAsState(initial = emptyList())

    val totalProtein = foodLogs.sumOf { it.proteinG }
    val totalCals = foodLogs.sumOf { it.calories }
    val totalWater = foodLogs.sumOf { it.waterMl }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Daily Targets (102.5 kg)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Protein: $totalProtein / 175 g  •  Calories: $totalCals / 2400 kcal")
                    Text("Water: $totalWater / 3500 ml  •  Steps: $steps")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        scope.launch {
                            db.insertFood(FoodLogEntry(dateIso = today.toString(), mealSlot = "Drink", description = "Water + Electrolytes", calories = 0, proteinG = 0, satFatG = 0, solubleFiberG = 0, waterMl = 500))
                            if (healthConnected) health.writeWater(500.0)
                        }
                    }) { Text("+500 ml Water (Syncs to Health)") }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Today's Workout: ${todayPlan.workout.focus}", fontWeight = FontWeight.Bold)
                    todayPlan.workout.exercises.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = !workoutDone,
                        onClick = {
                            scope.launch {
                                db.upsertWorkout(WorkoutLogEntry(dateIso = today.toString(), title = todayPlan.workout.focus, completed = true, durationMinutes = 50))
                                if (healthConnected) health.writeWorkout(todayPlan.workout.focus, 50)
                            }
                        }
                    ) { Text(if (workoutDone) "Workout Verified ✓" else "Log 50m Lift & Post to Health") }
                }
            }
        }

        items(todayPlan.meals) { meal ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("${meal.slot}: ${meal.name}", fontWeight = FontWeight.Bold)
                    Text("${meal.calories} kcal • ${meal.proteinG}g P • ${meal.satFatG}g SatFat • ${meal.solubleFiberG}g SolFiber", style = MaterialTheme.typography.bodySmall)
                    Text("Swaps: ${meal.substitutions.entries.joinToString { "${it.key} → ${it.value}" }}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            db.insertFood(FoodLogEntry(dateIso = today.toString(), mealSlot = meal.slot, description = meal.name, calories = meal.calories, proteinG = meal.proteinG, satFatG = meal.satFatG, solubleFiberG = meal.solubleFiberG))
                            if (healthConnected) health.writeMeal(meal.name, meal.slot, meal.calories.toDouble(), meal.proteinG.toDouble(), meal.satFatG.toDouble(), meal.solubleFiberG.toDouble())
                        }
                    }) { Text("Log Meal & Sync") }
                }
            }
        }
    }
}

@Composable
fun WeeklyPlanScreen() {
    val week = remember { PlanGenerator.generateWeeklyPlan() }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Monday – Sunday Blueprint", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(week) { day ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("${day.day.name} — ${day.workout.focus}", fontWeight = FontWeight.Bold)
                    Text("Shot-day swap: ${day.workout.glp1FatigueSwap}", style = MaterialTheme.typography.bodySmall)
                    Text("Meals: ${day.meals.joinToString(" | ") { it.name }}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun MetricsScreen(db: SnatchedDao, health: HealthConnectManager, healthConnected: Boolean) {
    val scope = rememberCoroutineScope()
    val history by db.getAllMetrics().collectAsState(initial = emptyList())
    var weight by remember { mutableStateOf("102.5") }
    var waist by remember { mutableStateOf("") }
    var shoulders by remember { mutableStateOf("") }
    var bodyFat by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Body Metrics & V-Taper", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item { OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Weight (kg)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = waist, onValueChange = { waist = it }, label = { Text("Waist (cm)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = shoulders, onValueChange = { shoulders = it }, label = { Text("Shoulders (cm)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = bodyFat, onValueChange = { bodyFat = it }, label = { Text("Body Fat % (optional)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = muscle, onValueChange = { muscle = it }, label = { Text("Muscle Mass kg (optional)") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                val w = weight.toFloatOrNull() ?: return@Button
                scope.launch {
                    db.insertMetric(BodyMetricEntry(dateIso = LocalDate.now().toString(), weightKg = w, waistCm = waist.toFloatOrNull(), shouldersCm = shoulders.toFloatOrNull(), bodyFatPercent = bodyFat.toFloatOrNull(), muscleMassKg = muscle.toFloatOrNull()))
                    if (healthConnected) health.writeBodyMetrics(w.toDouble(), bodyFat.toDoubleOrNull(), muscle.toDoubleOrNull())
                }
            }) { Text("Save & Sync to Health Connect") }
        }
        items(history) { m ->
            val vTaper = m.shoulderToWaistRatio()?.let { " • V-Taper: %.2f".format(it) } ?: ""
            Text("${m.dateIso}: ${m.weightKg} kg${m.waistCm?.let { " • Waist: ${it}cm" } ?: ""}$vTaper")
        }
    }
}

@Composable
fun Glp1Screen(db: SnatchedDao) {
    val scope = rememberCoroutineScope()
    val latest by db.getLatestShot().collectAsState(initial = null)
    var dose by remember { mutableStateOf("2.5") }
    var notes by remember { mutableStateOf("None") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GLP-1 Shot Tracker", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        latest?.let { Text("Last shot: ${it.dateIso} (${it.doseMg} mg) — ${it.sideEffects}") }
        OutlinedTextField(value = dose, onValueChange = { dose = it }, label = { Text("Dose (mg)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Side Effects / Gut Notes") }, modifier = Modifier.fillMaxWidth())
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                db.insertShot(Glp1ShotEntry(dateIso = LocalDate.now().toString(), doseMg = dose.toFloatOrNull() ?: 0f, sideEffects = notes))
            }
        }) { Text("Log Shot Day") }
    }
}
