package com.local.snatchedos.domain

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
    val focus: String,
    val exercises: List<String>,
    val glp1FatigueSwap: String,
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
        val liftTemplates = getSplitTemplates(sortedLiftDays.size)

        return DayOfWeek.entries.map { day ->
            val liftIdx = sortedLiftDays.indexOf(day)
            val workout = if (liftIdx >= 0) {
                val (focus, exercises, swap) = liftTemplates[liftIdx % liftTemplates.size]
                WorkoutRecommendation(
                    day = day,
                    isLiftDay = true,
                    focus = focus,
                    exercises = exercises,
                    glp1FatigueSwap = swap,
                    cardio = getCardioForDay(isLiftDay = true, focus = focus)
                )
            } else {
                WorkoutRecommendation(
                    day = day,
                    isLiftDay = false,
                    focus = "Active Recovery & Mobility",
                    exercises = listOf(
                        "15 min thoracic, shoulder & hip mobility",
                        "Core stability: 3 x 45s dead bugs & side planks"
                    ),
                    glp1FatigueSwap = "Full rest + 3.5L water & electrolytes",
                    cardio = getCardioForDay(isLiftDay = false, focus = "Recovery")
                )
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

    private fun getCardioForDay(isLiftDay: Boolean, focus: String): CardioRecommendation {
        return when {
            !isLiftDay -> CardioRecommendation(
                title = "PM Zone 2 Fat-Burn Walk",
                durationMinutes = 45,
                details = "Brisk outdoor walk or incline treadmill (120–135 bpm) — target 10,000+ daily steps"
            )
            focus.contains("Lower", ignoreCase = true) || focus.contains("Legs", ignoreCase = true) -> CardioRecommendation(
                title = "PM Low-Impact Recovery Walk",
                durationMinutes = 25,
                details = "Easy flat walk 6+ hrs after lifting to flush soreness without hurting leg growth"
            )
            else -> CardioRecommendation(
                title = "PM Incline Walk / Zone 2 Cycle",
                durationMinutes = 35,
                details = "6–8% incline walk at 5 km/h or steady cycling (6+ hrs after AM lift)"
            )
        }
    }

    private fun getSplitTemplates(daysCount: Int): List<Triple<String, List<String>, String>> {
        val upperVTaper = Triple(
            "Upper A — V-Taper (Back, Delts & Upper Chest)",
            listOf(
                "Weighted Pull-Ups / Wide Lat Pulldown — 4 × 8–10 (RIR 1)",
                "Incline Dumbbell Press — 4 × 8–10 (RIR 1)",
                "Chest-Supported Machine / DB Row — 4 × 10–12",
                "Cable / Dumbbell Lateral Raises — 4 × 12–15",
                "Seated Cable Fly (Upper Chest) — 3 × 12–15",
                "Rear Delt Face Pulls — 3 × 15",
                "Incline Dumbbell Bicep Curls — 3 × 10–12"
            ),
            "Fatigue swap: Drop to 2 working sets per exercise + keep form crisp"
        )
        val lowerQuads = Triple(
            "Lower A — Quads, Glutes & Weighted Abs",
            listOf(
                "Barbell / Hack / Goblet Squat — 4 × 8–10",
                "Romanian Deadlift (RDL) — 4 × 8–10",
                "Bulgarian Split Squat — 3 × 10/leg",
                "Leg Extension — 3 × 12–15",
                "Standing Calf Raises — 4 × 12–15",
                "Cable Crunch / Hanging Leg Raises — 4 × 12–15"
            ),
            "Fatigue swap: Leg press 3×12 + RDL 3×10 + 30m walk"
        )
        val pushHypertrophy = Triple(
            "Push — Chest, Side Delts & Triceps",
            listOf(
                "Flat Dumbbell Bench Press — 4 × 8–10",
                "Seated Dumbbell Overhead Press — 4 × 8–10",
                "Incline Machine Press / Dips — 3 × 10–12",
                "Cable / DB Lateral Raises — 5 × 12–15",
                "Overhead Cable Tricep Extension — 3 × 12",
                "Rope Tricep Pushdowns — 3 × 12–15"
            ),
            "Fatigue swap: 3×10 DB press + 3×15 lateral raises"
        )
        val pullHypertrophy = Triple(
            "Pull — Lat Width, Thickness, Rear Delts & Arms",
            listOf(
                "Neutral-Grip Lat Pulldown — 4 × 8–10",
                "Barbell / Single-Arm DB Row — 4 × 8–10",
                "Straight-Arm Lat Pulldown — 3 × 12–15",
                "Reverse Pec Deck / Rear Delt Fly — 4 × 15",
                "EZ-Bar / Dumbbell Hammer Curls — 3 × 10–12",
                "Preacher / Concentration Curls — 3 × 12"
            ),
            "Fatigue swap: Lat pulldowns 3×12 + cable rows 3×12"
        )
        val lowerPostChain = Triple(
            "Lower B — Hamstrings, Glutes & Core",
            listOf(
                "Trap Bar / Barbell Deadlift — 4 × 6–8",
                "Walking Lunges — 3 × 12/leg",
                "Seated or Lying Leg Curl — 4 × 10–12",
                "Hip Thrust / Back Extension — 3 × 12",
                "Seated Calf Raises — 4 × 15",
                "Ab Wheel / Weighted Plank — 3 sets"
            ),
            "Fatigue swap: Leg curls 3×12 + lunges 2×10 + mobility"
        )
        val fullBodyA = Triple(
            "Full Body A — Heavy Compounds & V-Taper",
            listOf(
                "Squat / Leg Press — 4 × 8–10",
                "Incline Dumbbell Press — 4 × 8–10",
                "Wide Lat Pulldown — 4 × 8–10",
                "Romanian Deadlift — 3 × 10",
                "Dumbbell Lateral Raises — 4 × 15",
                "Hammer Curls + Rope Pushdowns (Superset) — 3 × 12"
            ),
            "Fatigue swap: 2 sets per exercise + 30m incline walk"
        )

        return when {
            daysCount <= 3 -> listOf(fullBodyA, upperVTaper, lowerQuads)
            daysCount == 4 -> listOf(upperVTaper, lowerQuads, pushHypertrophy, lowerPostChain)
            daysCount == 5 -> listOf(upperVTaper, lowerQuads, pushHypertrophy, pullHypertrophy, lowerPostChain)
            else -> listOf(pushHypertrophy, pullHypertrophy, lowerQuads, pushHypertrophy, pullHypertrophy, lowerPostChain, upperVTaper)
        }
    }

    private fun getMealsForDay(weekIndex: Int, day: DayOfWeek, prefs: UserPrefs): List<MealSlotPlan> {
        val daySeed = (weekIndex * 7 + day.ordinal)

        val breakfasts = listOf(
            MealOption("Cholesterol-Buster Protein Oats", 510, 44, 3, 7, listOf("Rolled oats (60g)", "Lactose-free whey isolate (1 scoop)", "Psyllium husk or chia (1 tbsp)", "Blueberries (80g)")),
            MealOption("Egg White & Spinach Omelette + Oats", 490, 45, 3, 5, listOf("Egg whites (200ml) + 1 whole egg", "Baby spinach (60g)", "Rolled oats (50g)", "Strawberries (80g)")),
            MealOption("Cottage Cheese Berry & Chia Bowl", 480, 42, 3, 6, listOf("Lactose-free low-fat cottage cheese (300g)", "Chia seeds (1 tbsp)", "Blueberries (80g)", "Rice cakes (2)")),
            MealOption("Savory Egg White & Turkey/Chicken Rice Scramble", 500, 46, 3, 3, listOf("Egg whites (200ml)", "Lean chicken breast strips (100g)", "Cooked basmati rice (120g)", "Courgette (100g)"))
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
