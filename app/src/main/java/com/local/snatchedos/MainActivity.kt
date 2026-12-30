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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.local.snatchedos.data.*
import com.local.snatchedos.domain.DailyPlan
import com.local.snatchedos.domain.PlanGenerator
import com.local.snatchedos.health.HealthConnectManager
import com.local.snatchedos.workers.AccountabilityWorker
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AccountabilityWorker.scheduleDailyCheck(this)
        setContent {
            val colorScheme = darkColorScheme(
                primary = Color(0xFF38BDF8),
                secondary = Color(0xFF34D399),
                background = Color(0xFF0F172A),
                surface = Color(0xFF1E293B),
                surfaceVariant = Color(0xFF273449),
                onBackground = Color(0xFFF8FAFC),
                onSurface = Color(0xFFF8FAFC)
            )
            MaterialTheme(colorScheme = colorScheme) {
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
    val prefs = remember { UserPrefs(context) }
    val healthManager = remember { HealthConnectManager(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var healthConnected by remember { mutableStateOf(false) }
    var todaySteps by remember { mutableLongStateOf(0L) }
    var workoutSynced by remember { mutableStateOf(false) }
    var planVersion by remember { mutableIntStateOf(0) }

    val weeklyPlan = remember(planVersion) { PlanGenerator.generateWeeklyPlan(prefs) }
    val weekIndex = remember(planVersion) { PlanGenerator.getCurrentWeekIndex(prefs.getWeekOffset()) }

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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = { Text("SnatchedOS", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp) },
                actions = {
                    if (!healthConnected && healthManager.isAvailable()) {
                        TextButton(onClick = {
                            healthPermissionLauncher.launch(healthManager.requiredPermissions)
                        }) { Text("Link Health", fontWeight = FontWeight.Bold) }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Today") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.DateRange, null) }, label = { Text("Plan") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.ShoppingCart, null) }, label = { Text("Shop") })
                NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Icon(Icons.Default.Straighten, null) }, label = { Text("Metrics") })
                NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 }, icon = { Icon(Icons.Default.MedicalServices, null) }, label = { Text("GLP-1") })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> TodayScreen(db, prefs, healthManager, healthConnected, todaySteps, workoutSynced, weeklyPlan, weekIndex) { planVersion++ }
                1 -> WeeklyPlanScreen(prefs, weeklyPlan, weekIndex) { planVersion++ }
                2 -> ShoppingListScreen(prefs, weeklyPlan, weekIndex)
                3 -> MetricsScreen(db, healthManager, healthConnected)
                4 -> Glp1Screen(db)
            }
        }
    }
}

@Composable
fun TodayScreen(
    db: SnatchedDao,
    prefs: UserPrefs,
    health: HealthConnectManager,
    healthConnected: Boolean,
    steps: Long,
    workoutDone: Boolean,
    weeklyPlan: List<DailyPlan>,
    weekIndex: Int,
    onPlanChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    val todayPlan = weeklyPlan.first { it.day == today.dayOfWeek }
    val foodLogs by db.getFoodForDate(today.toString()).collectAsState(initial = emptyList())

    val totalProtein = foodLogs.sumOf { it.proteinG }
    val totalCals = foodLogs.sumOf { it.calories }
    val totalWater = foodLogs.sumOf { it.waterMl }
    val calTarget = if (todayPlan.workout.isLiftDay) 2400 else 2100

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Daily Targets Progress Card
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} Dashboard", fontSize = 20.sp, fontWeight = FontWeight.Bold)

                    MacroBar("Protein (Muscle Priority)", totalProtein, 180, "g", Color(0xFF38BDF8))
                    MacroBar("Calories", totalCals, calTarget, "kcal", Color(0xFF34D399))
                    MacroBar("Hydration", totalWater, 3500, "ml", Color(0xFF60A5FA))

                    Text("Today's Steps: $steps", fontSize = 14.sp, color = Color(0xFFCBD5E1))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                db.insertFood(FoodLogEntry(dateIso = today.toString(), mealSlot = "Drink", description = "Water + Electrolytes", calories = 0, proteinG = 0, satFatG = 0, solubleFiberG = 0, waterMl = 500))
                                if (healthConnected) health.writeWater(500.0)
                            }
                        }
                    ) { Text("+ 500 ml Water (Syncs to Health)") }
                }
            }
        }

        // 2. AM Lifting Card
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AM SESSION — LIFTING", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(todayPlan.workout.focus, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    todayPlan.workout.exercises.forEach { ex ->
                        Text("• $ex", fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Text(todayPlan.workout.glp1FatigueSwap, fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Spacer(Modifier.height(4.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !workoutDone,
                        onClick = {
                            scope.launch {
                                db.upsertWorkout(WorkoutLogEntry(dateIso = today.toString(), title = todayPlan.workout.focus, completed = true, durationMinutes = 60))
                                if (healthConnected) health.writeWorkout(todayPlan.workout.focus, 60)
                            }
                        }
                    ) { Text(if (workoutDone) "Lifting Session Verified ✓" else "Log 60m Lift & Post to Health") }
                }
            }
        }

        // 3. PM Cardio Card
        item {
            val cardio = todayPlan.workout.cardio
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("PM SESSION — FAT-BURN CARDIO", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    Text("${cardio.title} (${cardio.durationMinutes} min)", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(cardio.details, fontSize = 14.sp, color = Color(0xFFCBD5E1))
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                if (healthConnected) health.writeWorkout(cardio.title, cardio.durationMinutes.toLong(), ExerciseSessionRecord.EXERCISE_TYPE_WALKING)
                            }
                        }
                    ) { Text("Log ${cardio.durationMinutes}m Cardio & Sync") }
                }
            }
        }

        // 4. Editable Daily Meals
        item {
            Text("TODAY'S MEALS (Week ${weekIndex + 1} Rotation)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
        }

        items(todayPlan.meals) { mealSlot ->
            val meal = mealSlot.selected
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(mealSlot.slot.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = {
                            prefs.cycleMealSwap(weekIndex, today.dayOfWeek, mealSlot.slot, mealSlot.optionsCount)
                            onPlanChanged()
                        }) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Swap Meal")
                        }
                    }
                    Text(meal.name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${meal.calories} kcal  •  ${meal.proteinG}g Protein  •  ${meal.satFatG}g Sat Fat  •  ${meal.solubleFiberG}g Sol Fiber", fontSize = 13.sp, color = Color(0xFFCBD5E1))
                    Text("Ingredients: ${meal.ingredients.joinToString(", ")}", fontSize = 13.sp, color = Color(0xFF94A3B8))
                    Spacer(Modifier.height(4.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                db.insertFood(FoodLogEntry(dateIso = today.toString(), mealSlot = mealSlot.slot, description = meal.name, calories = meal.calories, proteinG = meal.proteinG, satFatG = meal.satFatG, solubleFiberG = meal.solubleFiberG))
                                if (healthConnected) health.writeMeal(meal.name, mealSlot.slot, meal.calories.toDouble(), meal.proteinG.toDouble(), meal.satFatG.toDouble(), meal.solubleFiberG.toDouble())
                            }
                        }
                    ) { Text("Log Meal & Sync") }
                }
            }
        }
    }
}

@Composable
fun MacroBar(label: String, current: Int, target: Int, unit: String, barColor: Color) {
    val progress = (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text("$current / $target $unit", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = barColor,
            trackColor = Color(0xFF334155)
        )
    }
}

@Composable
fun WeeklyPlanScreen(prefs: UserPrefs, weeklyPlan: List<DailyPlan>, weekIndex: Int, onPlanChanged: () -> Unit) {
    var selectedDays by remember { mutableStateOf(prefs.getLiftDays()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set Your Lifting Days", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Tap the days you can lift this week. Workouts & cardio auto-adjust.", fontSize = 13.sp, color = Color(0xFFCBD5E1))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            val isSelected = day in selectedDays
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF334155),
                                    contentColor = if (isSelected) Color(0xFF0F172A) else Color.White
                                ),
                                onClick = {
                                    val updated = selectedDays.toMutableSet()
                                    if (isSelected && updated.size > 1) updated.remove(day) else updated.add(day)
                                    selectedDays = updated
                                    prefs.setLiftDays(updated)
                                    onPlanChanged()
                                }
                            ) {
                                Text(day.name.take(1), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Meal Rotation: Week ${weekIndex + 1} of 4", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(onClick = {
                            prefs.setWeekOffset(prefs.getWeekOffset() + 1)
                            onPlanChanged()
                        }) { Text("Switch Menu") }
                    }
                }
            }
        }

        items(weeklyPlan) { dayPlan ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(dayPlan.day.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("AM: ${dayPlan.workout.focus}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("PM: ${dayPlan.workout.cardio.title} (${dayPlan.workout.cardio.durationMinutes}m)", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFF334155))
                    dayPlan.meals.forEach { slot ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${slot.slot}: ${slot.selected.name}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                prefs.cycleMealSwap(weekIndex, dayPlan.day, slot.slot, slot.optionsCount)
                                onPlanChanged()
                            }) { Text("Swap", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShoppingListScreen(prefs: UserPrefs, weeklyPlan: List<DailyPlan>, weekIndex: Int) {
    val itemsList = remember(weeklyPlan) { PlanGenerator.generateShoppingList(weeklyPlan) }
    var checkedItems by remember(weekIndex) { mutableStateOf(prefs.getCheckedGroceries(weekIndex)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Weekly Shopping List", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Updates automatically when you swap meals", fontSize = 13.sp, color = Color(0xFF94A3B8))
                }
                TextButton(onClick = {
                    prefs.clearCheckedGroceries(weekIndex)
                    checkedItems = emptySet()
                }) { Text("Uncheck All") }
            }
        }

        items(itemsList) { item ->
            val isChecked = item in checkedItems
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { checkedItems = prefs.toggleGrocery(weekIndex, item) }
                    )
                    Text(
                        text = item,
                        fontSize = 15.sp,
                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (isChecked) Color(0xFF64748B) else MaterialTheme.colorScheme.onSurface
                    )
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Body Metrics & V-Taper", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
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
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text("${m.dateIso}: ${m.weightKg} kg${m.waistCm?.let { " • Waist: ${it}cm" } ?: ""}$vTaper", modifier = Modifier.padding(14.dp), fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun Glp1Screen(db: SnatchedDao) {
    val scope = rememberCoroutineScope()
    val latest by db.getLatestShot().collectAsState(initial = null)
    var dose by remember { mutableStateOf("2.5") }
    var notes by remember { mutableStateOf("None") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("GLP-1 Shot Tracker", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Weekly reminder scheduled for Tuesday nights after 6:00 PM.", fontSize = 13.sp, color = Color(0xFF94A3B8))
        latest?.let {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text("Last shot: ${it.dateIso} (${it.doseMg} mg) — ${it.sideEffects}", modifier = Modifier.padding(14.dp), fontSize = 15.sp)
            }
        }
        OutlinedTextField(value = dose, onValueChange = { dose = it }, label = { Text("Dose (mg)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Side Effects / Gut Notes") }, modifier = Modifier.fillMaxWidth())
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                db.insertShot(Glp1ShotEntry(dateIso = LocalDate.now().toString(), doseMg = dose.toFloatOrNull() ?: 0f, sideEffects = notes))
            }
        }) { Text("Log Shot Day") }
    }
}
