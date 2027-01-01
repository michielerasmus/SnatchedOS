package com.local.snatchedos.domain

import com.local.snatchedos.data.ExerciseItem
import com.local.snatchedos.data.UserPrefs
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

data class MealOption(
    val name: String,
    val calories: Int,
    val proteinG: Int,
    val satFatG: Int,
    val solubleFiberG: Int,
    val ingredients: List<String>
)

data class MealSlotPlan(
    val slot: String,
    val selected: MealOption,
    val optionsCount: Int,
    val selectedIndex: Int
)

data class CardioRecommendation(
    val title: String,
    val durationMinutes: Int,
    val details: String
)

data class WorkoutRecommendation(
    val day: DayOfWeek,
    val isLiftDay: Boolean,
    val isCustomized: Boolean,
    val focus: String,
    val exercises: List<ExerciseItem>,
    val cardio: CardioRecommendation
)

data class DailyPlan(
    val day: DayOfWeek,
    val workout: WorkoutRecommendation,
    val meals: List<MealSlotPlan>
)

object PlanGenerator {

    fun getCurrentWeekIndex(offset: Int = 0): Int {
        val weekOfYear = LocalDate.now().get(WeekFields.of(Locale.getDefault()).weekOfWeekBasedYear())
        return ((weekOfYear + offset) % 4 + 4) % 4
    }

    fun generateWeeklyPlan(prefs: UserPrefs): List<DailyPlan> {
        val liftDays = prefs.getLiftDays()
        val weekIndex = getCurrentWeekIndex(prefs.getWeekOffset())
        val sortedLiftDays = DayOfWeek.entries.filter { it in liftDays }
        val defaultTemplates = getStarterTemplates(sortedLiftDays.size)

        return DayOfWeek.entries.map { day ->
            val custom = prefs.getCustomWorkout(day)
            val workout = if (custom != null) {
                WorkoutRecommendation(
                    day = day,
                    isLiftDay = day in liftDays || custom.exercises.isNotEmpty(),
                    isCustomized = true,
                    focus = custom.focus,
                    exercises = custom.exercises,
                    cardio = CardioRecommendation(
                        title = custom.cardioTitle,
                        durationMinutes = custom.cardioMinutes,
                        details = custom.cardioDetails.ifBlank { "Custom cardio session" }
                    )
                )
            } else {
                val liftIdx = sortedLiftDays.indexOf(day)
                if (liftIdx >= 0) {
                    val (focus, exercises) = defaultTemplates[liftIdx % defaultTemplates.size]
                    WorkoutRecommendation(
                        day = day,
                        isLiftDay = true,
                        isCustomized = false,
                        focus = focus,
                        exercises = exercises,
                        cardio = getDefaultCardio(isLiftDay = true, focus = focus)
                    )
                } else {
                    WorkoutRecommendation(
                        day = day,
                        isLiftDay = false,
                        isCustomized = false,
                        focus = "Active Recovery & Mobility",
                        exercises = listOf(
                            ExerciseItem("Mobility Flow", "1", "15 min", "Shoulders, hips & thoracic"),
                            ExerciseItem("Core Stability", "3", "45 sec", "Dead bugs & planks")
                        ),
                        cardio = getDefaultCardio(isLiftDay = false, focus = "Recovery")
                    )
                }
            }

            val meals = getMealsForDay(weekIndex, day, prefs)
            DailyPlan(day = day, workout = workout, meals = meals)
        }
    }

    fun generateShoppingList(plan: List<DailyPlan>): List<String> {
        val counts = linkedMapOf<String, Int>()
        plan.forEach { day ->
            day.meals.forEach { slot ->
                slot.selected.ingredients.forEach { ingredient ->
                    counts[ingredient] = (counts[ingredient] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .sortedBy { it.key.lowercase() }
            .map { (item, count) -> if (count > 1) "$item (×$count)" else item }
    }

    private fun getDefaultCardio(isLiftDay: Boolean, focus: String): CardioRecommendation {
        return when {
            !isLiftDay -> CardioRecommendation(
                title = "PM Walk / Zone 2 Cardio",
                durationMinutes = 45,
                details = "Brisk outdoor walk or steady cycling"
            )
            focus.contains("Lower", ignoreCase = true) -> CardioRecommendation(
                title = "PM Easy Recovery Walk",
                durationMinutes = 25,
                details = "Low-impact walk separated from lifting"
            )
            else -> CardioRecommendation(
                title = "PM Incline Walk / Cycle",
                durationMinutes = 35,
                details = "Moderate Zone 2 cardio"
            )
        }
    }

    private fun getStarterTemplates(daysCount: Int): List<Pair<String, List<ExerciseItem>>> {
        val upperA = "Upper A (Starter Template)" to listOf(
            ExerciseItem("Lat Pulldown / Pull-Up", "4", "8-10"),
            ExerciseItem("Incline Dumbbell Press", "4", "8-10"),
            ExerciseItem("Seated Row", "3", "10-12"),
            ExerciseItem("Dumbbell Lateral Raises", "4", "12-15"),
            ExerciseItem("Face Pulls", "3", "15"),
            ExerciseItem("Dumbbell Bicep Curls", "3", "10-12")
        )
        val lowerA = "Lower A (Starter Template)" to listOf(
            ExerciseItem("Squat / Leg Press", "4", "8-10"),
            ExerciseItem("Romanian Deadlift", "3", "8-10"),
            ExerciseItem("Split Squat / Lunge", "3", "10/leg"),
            ExerciseItem("Leg Extension", "3", "12-15"),
            ExerciseItem("Standing Calf Raises", "4", "12-15"),
            ExerciseItem("Hanging Leg Raises", "3", "12-15")
        )
        val push = "Push (Starter Template)" to listOf(
            ExerciseItem("Flat Dumbbell Press", "4", "8-10"),
            ExerciseItem("Overhead Press", "4", "8-10"),
            ExerciseItem("Cable / Machine Fly", "3", "12-15"),
            ExerciseItem("Lateral Raises", "4", "12-15"),
            ExerciseItem("Overhead Tricep Extension", "3", "12"),
            ExerciseItem("Cable Tricep Pushdowns", "3", "12-15")
        )
        val pull = "Pull (Starter Template)" to listOf(
            ExerciseItem("Neutral-Grip Lat Pulldown", "4", "8-10"),
            ExerciseItem("Chest-Supported Row", "4", "8-10"),
            ExerciseItem("Straight-Arm Pulldown", "3", "12-15"),
            ExerciseItem("Rear Delt Fly", "4", "15"),
            ExerciseItem("Hammer Curls", "3", "10-12"),
            ExerciseItem("Preacher / Cable Curls", "3", "12")
        )
        val lowerB = "Lower B (Starter Template)" to listOf(
            ExerciseItem("Deadlift / Trap Bar", "4", "6-8"),
            ExerciseItem("Walking Lunges", "3", "12/leg"),
            ExerciseItem("Seated or Lying Leg Curl", "4", "10-12"),
            ExerciseItem("Hip Thrust / Back Extension", "3", "12"),
            ExerciseItem("Seated Calf Raises", "4", "15"),
            ExerciseItem("Cable Crunch / Plank", "3", "12-15")
        )
        val fullBody = "Full Body (Starter Template)" to listOf(
            ExerciseItem("Squat / Leg Press", "4", "8-10"),
            ExerciseItem("Incline Dumbbell Press", "4", "8-10"),
            ExerciseItem("Wide Lat Pulldown", "4", "8-10"),
            ExerciseItem("Romanian Deadlift", "3", "10"),
            ExerciseItem("Lateral Raises", "4", "15"),
            ExerciseItem("Arms Superset", "3", "12")
        )

        return when {
            daysCount <= 3 -> listOf(fullBody, upperA, lowerA)
            daysCount == 4 -> listOf(upperA, lowerA, push, lowerB)
            daysCount == 5 -> listOf(upperA, lowerA, push, pull, lowerB)
            else -> listOf(push, pull, lowerA, push, pull, lowerB, upperA)
        }
    }

    private fun getMealsForDay(weekIndex: Int, day: DayOfWeek, prefs: UserPrefs): List<MealSlotPlan> {
        val daySeed = (weekIndex * 7 + day.ordinal)

        val breakfasts = listOf(
            MealOption("Cholesterol-Buster Protein Oats", 510, 44, 3, 7, listOf("Rolled oats (60g)", "Lactose-free whey isolate (1 scoop)", "Psyllium husk or chia (1 tbsp)", "Blueberries (80g)")),
            MealOption("Egg White & Spinach Omelette + Oats", 490, 45, 3, 5, listOf("Egg whites (200ml) + 1 whole egg", "Baby spinach (60g)", "Rolled oats (50g)", "Strawberries (80g)")),
            MealOption("Cottage Cheese Berry & Chia Bowl", 480, 42, 3, 6, listOf("Lactose-free low-fat cottage cheese (300g)", "Chia seeds (1 tbsp)", "Blueberries (80g)", "Rice cakes (2)")),
            MealOption("Savory Egg White & Chicken Rice Scramble", 500, 46, 3, 3, listOf("Egg whites (200ml)", "Lean chicken breast strips (100g)", "Cooked basmati rice (120g)", "Courgette (100g)"))
        )

        val lunches = listOf(
            MealOption("Lemon-Herb Chicken, Basmati Rice & Courgette", 650, 56, 3, 3, listOf("Chicken breast (200g)", "Basmati rice (180g cooked)", "Courgette & carrots (150g)", "Olive oil (1 tsp)")),
            MealOption("Extra-Lean Ostrich/Beef Mince & Potato Bowl", 640, 54, 4, 4, listOf("Extra-lean ostrich or beef mince (200g)", "Baby potatoes (250g)", "Green beans (150g)", "Garlic-infused olive oil (1 tsp)")),
            MealOption("Mediterranean Tuna & Quinoa Salad", 610, 52, 2, 4, listOf("Tinned tuna in brine (2 cans)", "Cooked quinoa (180g)", "Cucumber & cherry tomatoes (150g)", "Olive oil & lemon (1 tsp)")),
            MealOption("Paprika Chicken Thighs (Skinless) & Sweet Potato", 660, 52, 4, 4, listOf("Skinless chicken thighs (200g)", "Sweet potato (220g)", "Baby spinach (100g)", "Smoked paprika & lemon"))
        )

        val snacks = listOf(
            MealOption("Cottage Cheese & Boiled Egg Whites", 330, 42, 3, 1, listOf("Lactose-free low-fat cottage cheese (200g)", "3 boiled egg whites", "Cucumber (100g)")),
            MealOption("Clear Whey Isolate & Firm Banana", 310, 40, 1, 3, listOf("Lactose-free whey isolate (1.5 scoops)", "Firm banana (1)", "Psyllium husk (1 tsp)")),
            MealOption("Tinned Sardines/Pilchards on Rice Cakes", 350, 34, 3, 2, listOf("Tinned sardines/pilchards in tomato or brine (1 tin)", "Plain rice cakes (3)", "Cucumber (100g)")),
            MealOption("Lean Biltong (Fat-Trimmed) & Cottage Cheese", 340, 44, 3, 0, listOf("Lean fat-trimmed biltong (60g)", "Lactose-free low-fat cottage cheese (150g)"))
        )

        val dinners = listOf(
            MealOption("Pan-Seared Hake, Sweet Potato & Greens", 690, 48, 3, 4, listOf("Hake fillet (220g)", "Sweet potato (220g)", "Green beans & spinach (150g)", "Garlic-infused olive oil (1 tsp)")),
            MealOption("Garlic-Oil Chicken Stir-Fry (Low-FODMAP)", 710, 54, 3, 3, listOf("Chicken breast (220g)", "Basmati rice (180g cooked)", "Carrots, pak choi & courgette (150g)", "Gluten-free soy sauce & ginger")),
            MealOption("Baked Salmon, Baby Potatoes & Spinach", 740, 48, 5, 4, listOf("Salmon fillet (200g)", "Baby potatoes (220g)", "Baby spinach (120g)", "Lemon & dill")),
            MealOption("Lean Ostrich Steak, Roasted Butternut & Greens", 680, 52, 3, 4, listOf("Ostrich fillet/steak (200g)", "Butternut squash (220g)", "Green beans (150g)", "Olive oil (1 tsp)"))
        )

        fun buildSlot(slot: String, pool: List<MealOption>, offsetShift: Int): MealSlotPlan {
            val baseIndex = (daySeed + offsetShift) % pool.size
            val userSwap = prefs.getMealSwapIndex(weekIndex, day, slot)
            val finalIndex = (baseIndex + userSwap) % pool.size
            return MealSlotPlan(slot, pool[finalIndex], pool.size, finalIndex)
        }

        return listOf(
            buildSlot("Breakfast", breakfasts, 0),
            buildSlot("Lunch", lunches, 1),
            buildSlot("Protein Anchor", snacks, 2),
            buildSlot("Dinner", dinners, 3)
        )
    }
}
