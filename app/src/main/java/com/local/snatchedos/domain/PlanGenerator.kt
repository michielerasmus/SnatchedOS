package com.local.snatchedos.domain

import java.time.DayOfWeek

data class MealRecommendation(
    val slot: String,
    val name: String,
    val calories: Int,
    val proteinG: Int,
    val satFatG: Int,
    val solubleFiberG: Int,
    val ingredients: List<String>,
    val substitutions: Map<String, String>
)

data class WorkoutRecommendation(
    val day: DayOfWeek,
    val focus: String,
    val exercises: List<String>,
    val glp1FatigueSwap: String
)

data class DailyPlan(
    val day: DayOfWeek,
    val workout: WorkoutRecommendation,
    val meals: List<MealRecommendation>
)

object PlanGenerator {

    fun generateWeeklyPlan(): List<DailyPlan> {
        return DayOfWeek.entries.map { day ->
            DailyPlan(
                day = day,
                workout = getWorkoutForDay(day),
                meals = getMealsForDay(day)
            )
        }
    }

    private fun getWorkoutForDay(day: DayOfWeek): WorkoutRecommendation = when (day) {
        DayOfWeek.MONDAY -> WorkoutRecommendation(
            day, "Upper A — V-Taper (Back & Shoulders)",
            listOf(
                "Weighted Pull-Ups / Lat Pulldown — 4 x 8–10",
                "Incline Dumbbell Press — 4 x 8–10",
                "Seated Cable Row — 3 x 10–12",
                "Dumbbell Lateral Raises — 4 x 12–15",
                "Face Pulls — 3 x 15"
            ),
            "Shot-day swap: 30 min incline walk + 2 light sets per exercise"
        )
        DayOfWeek.TUESDAY -> WorkoutRecommendation(
            day, "Lower A — Quads & Core",
            listOf(
                "Goblet / Barbell Squat — 4 x 8–10",
                "Romanian Deadlift — 3 x 10",
                "Bulgarian Split Squat — 3 x 10/leg",
                "Standing Calf Raises — 3 x 15",
                "Hanging Knee Raises / Plank — 3 sets"
            ),
            "Shot-day swap: 45 min brisk outdoor walk + mobility"
        )
        DayOfWeek.WEDNESDAY -> WorkoutRecommendation(
            day, "Push — Chest, Delts & Triceps",
            listOf(
                "Flat Dumbbell Bench Press — 4 x 8–10",
                "Overhead Dumbbell Press — 4 x 8–10",
                "Cable / Band Chest Fly — 3 x 12–15",
                "Lateral Raises — 4 x 15",
                "Overhead Tricep Extension — 3 x 12"
            ),
            "Shot-day swap: Push-ups (3 sets) + 30 min walk"
        )
        DayOfWeek.THURSDAY -> WorkoutRecommendation(
            day, "Pull — Lats, Rear Delts & Biceps",
            listOf(
                "Chest-Supported Row — 4 x 8–10",
                "Single-Arm Lat Pulldown — 3 x 10–12",
                "Rear Delt Fly — 4 x 15",
                "Hammer Curls — 3 x 12",
                "Incline Dumbbell Curls — 3 x 12"
            ),
            "Shot-day swap: Banded rows + 30 min walk"
        )
        DayOfWeek.FRIDAY -> WorkoutRecommendation(
            day, "Lower B — Hamstrings, Glutes & Conditioning",
            listOf(
                "Trap Bar / Barbell Deadlift — 4 x 6–8",
                "Walking Lunges — 3 x 12/leg",
                "Leg Curl — 3 x 12–15",
                "Ab Wheel / Dead Bugs — 3 x 12",
                "15 min Zone 2 incline walk"
            ),
            "Shot-day swap: 40 min Zone 2 walk + stretching"
        )
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> WorkoutRecommendation(
            day, "Active Recovery & Steps",
            listOf("8,000–10,000 steps outdoor walk", "15 min hip & thoracic mobility"),
            "Full rest + hydration focus"
        )
    }

    private fun getMealsForDay(day: DayOfWeek): List<MealRecommendation> {
        val isRestDay = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
        return listOf(
            MealRecommendation(
                slot = "Breakfast",
                name = "Cholesterol-Buster Protein Oats",
                calories = 520, proteinG = 42, satFatG = 3, solubleFiberG = 7,
                ingredients = listOf("60g rolled oats", "1 scoop whey isolate (lactose-free)", "1 tbsp psyllium husk or chia", "80g blueberries"),
                substitutions = mapOf(
                    "Whey isolate" to "250g lactose-free low-fat cottage cheese",
                    "Blueberries" to "1 firm banana or strawberries (IBS-safe)",
                    "Rolled oats" to "Quinoa flakes"
                )
            ),
            MealRecommendation(
                slot = "Lunch",
                name = "Lemon-Herb Chicken, Rice & Courgette Bowl",
                calories = if (isRestDay) 580 else 680, proteinG = 55, satFatG = 3, solubleFiberG = 3,
                ingredients = listOf("200g chicken breast", "180g cooked basmati rice", "150g courgette & carrots", "1 tsp olive oil, lemon, oregano"),
                substitutions = mapOf(
                    "Chicken breast" to "Tinned sardines/pilchards or extra-lean ostrich/beef mince",
                    "Basmati rice" to "Boiled baby potatoes",
                    "Courgette" to "Spinach or green beans (low-FODMAP)"
                )
            ),
            MealRecommendation(
                slot = "Afternoon Protein Anchor",
                name = "Cottage Cheese & Egg White Power Bowl",
                calories = 340, proteinG = 40, satFatG = 3, solubleFiberG = 1,
                ingredients = listOf("200g lactose-free low-fat cottage cheese", "150ml liquid egg whites (or 3 egg whites + 1 whole egg)", "Cucumber & cherry tomatoes"),
                substitutions = mapOf(
                    "Cottage cheese" to "Tinned tuna in brine (drained)",
                    "Egg whites" to "1 scoop clear whey isolate"
                )
            ),
            MealRecommendation(
                slot = "Dinner",
                name = "Pan-Seared Hake / Lean Mince with Sweet Potato & Greens",
                calories = if (isRestDay) 640 else 780, proteinG = 45, satFatG = 4, solubleFiberG = 4,
                ingredients = listOf("220g hake fillet (or 180g lean beef/ostrich mince)", "200g baked sweet potato", "150g green beans & spinach", "1 tsp garlic-infused olive oil (IBS-safe)"),
                substitutions = mapOf(
                    "Hake fillet" to "Skinless chicken thighs or salmon (1–2x/week)",
                    "Sweet potato" to "White rice or mashed butternut",
                    "Garlic-infused oil" to "Plain olive oil + chives"
                )
            )
        )
    }
}
