package app.liftmatrix.core.db

import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.ExerciseType.DISTANCE_AND_TIME
import app.liftmatrix.core.model.ExerciseType.REPS
import app.liftmatrix.core.model.ExerciseType.TIME
import app.liftmatrix.core.model.ExerciseType.WEIGHT_AND_DISTANCE
import app.liftmatrix.core.model.ExerciseType.WEIGHT_AND_REPS
import app.liftmatrix.core.model.PlateUnit
import app.liftmatrix.db.LiftMatrixDb

/**
 * Built-in rows for a new database, exactly as docs/seed-data.md lists them.
 *
 * Runs only from [DatabaseFactory.Schema] when a database is created, never in a migration or restore (data-model.md,
 * Migration policy). Everything is inserted in one transaction, in list order, so `AUTOINCREMENT` ids follow the
 * lists: categories 1–11, exercises 1–102, measurement units 1–6, measurements 1–15.
 */
internal object Seed {
    fun populate(database: LiftMatrixDb) {
        database.transaction {
            seedCategoriesAndExercises(database)
            seedMeasurements(database)
            seedBars(database)
            seedPlates(database)
        }
    }

    /** Names of the built-in measurements, in seed order (a FitNotes import matches them, Detail §13.5). */
    val measurementNames: List<String> get() = MEASUREMENTS.map { it.first }

    /** Stable key for a built-in name: lower snake case (`EZ Bar Curl` → `ez_bar_curl`, seed-data.md). */
    fun builtinKey(name: String): String = name.lowercase().replace(NON_ALPHANUMERIC, "_").trim('_')

    private fun seedCategoriesAndExercises(database: LiftMatrixDb) {
        CATEGORIES.forEachIndexed { index, category ->
            database.categoryQueries.insert(category.name, builtinKey(category.name), category.colour, 0)
            val categoryId = index + 1L
            category.exercises.forEach { (name, type) ->
                database.exerciseQueries.insertSeed(name, builtinKey(name), categoryId, type.id)
            }
        }
    }

    private fun seedMeasurements(database: LiftMatrixDb) {
        MEASUREMENT_UNITS.forEach { (type, longName, shortName) ->
            database.measurementQueries.insertUnit(type, longName, shortName)
        }
        MEASUREMENTS.forEachIndexed { index, (name, unitId) ->
            database.measurementQueries.insertSeedMeasurement(
                name = name,
                builtin_key = builtinKey(name),
                unit_id = unitId,
                enabled = index < ENABLED_MEASUREMENTS,
            )
        }
    }

    private fun seedBars(database: LiftMatrixDb) {
        fun exerciseId(name: String): Long =
            database.exerciseQueries.selectByBuiltinKey(builtinKey(name)).executeAsOne()._id

        database.barbellQueries.insert(DEFAULT_BAR_KG, PlateUnit.KG.id, DEFAULT_BAR_EXERCISE)
        database.barbellQueries.insert(DEFAULT_BAR_LBS, PlateUnit.LBS.id, DEFAULT_BAR_EXERCISE)
        EZ_CURL_BAR_EXERCISES.forEach { name ->
            database.barbellQueries.insert(EZ_BAR_KG, PlateUnit.KG.id, exerciseId(name))
            database.barbellQueries.insert(EZ_BAR_LBS, PlateUnit.LBS.id, exerciseId(name))
        }
        database.barbellQueries.insert(TRAP_BAR_KG, PlateUnit.KG.id, exerciseId(TRAP_BAR_EXERCISE))
        database.barbellQueries.insert(TRAP_BAR_LBS, PlateUnit.LBS.id, exerciseId(TRAP_BAR_EXERCISE))
    }

    private fun seedPlates(database: LiftMatrixDb) {
        (KG_PLATES.map { it to PlateUnit.KG } + LB_PLATES.map { it to PlateUnit.LBS }).forEach { (plate, unit) ->
            database.plateQueries.insert(
                weight = plate.weight,
                unit = unit.id,
                count = PLATE_COUNT,
                enabled = plate.enabled,
                colour = plate.colour,
                width_ratio = plate.widthRatio,
                height_ratio = plate.heightRatio,
            )
        }
    }

    private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")

    private class SeedCategory(val name: String, val colour: Int, val exercises: List<Pair<String, ExerciseType>>)

    private class SeedPlate(
        val weight: Double,
        val enabled: Boolean,
        val colour: Int,
        val widthRatio: Double,
        val heightRatio: Double,
    )

    private fun wr(vararg names: String): List<Pair<String, ExerciseType>> = names.map { it to WEIGHT_AND_REPS }

    private fun argb(rgb: Long): Int = (OPAQUE or rgb).toInt()

    private val CATEGORIES: List<SeedCategory> = listOf(
        SeedCategory(
            "Shoulders", argb(0x8E44AD),
            wr(
                "Barbell Overhead Press", "Dumbbell Seated Shoulder Press", "Dumbbell Lateral Raise",
                "Dumbbell Front Raise", "Barbell Push Press", "Barbell Behind The Neck Press", "Machine Shoulder Press",
                "Dumbbell Seated Lateral Raise", "Machine Lateral Raise", "Dumbbell Rear Delt Raise",
                "Machine Rear Delt Fly", "Dumbbell Arnold Press", "Dumbbell One Arm Standing Press", "Cable Face Pull",
                "Log Press", "Smith Machine Overhead Press",
            ),
        ),
        SeedCategory(
            "Triceps", argb(0x27AE60),
            wr(
                "Barbell Close Grip Bench Press", "Cable V Bar Pushdown", "Parallel Bar Triceps Dip",
                "Barbell Lying Triceps Extension", "Cable Rope Pushdown", "Cable Overhead Triceps Extension",
                "EZ Bar Skullcrusher", "Dumbbell Overhead Triceps Extension", "Ring Dip",
                "Smith Machine Close Grip Bench Press",
            ),
        ),
        SeedCategory(
            "Biceps", argb(0xF39C12),
            wr(
                "Barbell Curl", "EZ Bar Curl", "Dumbbell Curl", "Dumbbell Seated Incline Curl", "Machine Curl",
                "Dumbbell Hammer Curl", "Cable Curl", "EZ Bar Preacher Curl", "Dumbbell Concentration Curl",
                "Dumbbell Preacher Curl",
            ),
        ),
        SeedCategory(
            "Chest", argb(0xC0392B),
            wr(
                "Barbell Flat Bench Press", "Dumbbell Flat Bench Press", "Barbell Incline Bench Press",
                "Barbell Decline Bench Press", "Dumbbell Incline Bench Press", "Dumbbell Flat Fly",
                "Dumbbell Incline Fly", "Cable Crossover", "Machine Incline Chest Press",
                "Machine Decline Chest Press", "Machine Fly",
            ),
        ),
        SeedCategory(
            "Back", argb(0x2980B9),
            wr(
                "Barbell Deadlift", "Trap Bar Deadlift", "Barbell Sumo Deadlift", "Pull Up", "Chin Up",
                "Neutral Grip Chin Up", "Dumbbell Row", "Barbell Row", "Barbell Pendlay Row", "Cable Lat Pulldown",
                "Machine Row", "Cable Seated Row", "T Bar Row", "Barbell Shrug", "Cable Straight Arm Pushdown",
                "Barbell Rack Pull", "Barbell Good Morning",
            ),
        ),
        SeedCategory(
            "Quads", argb(0x54B2B6),
            wr(
                "Barbell Squat", "Barbell Front Squat", "Machine Leg Press", "Machine Hack Squat",
                "Machine Leg Extension", "Dumbbell Walking Lunge", "Dumbbell Standing Lunge",
                "Dumbbell Rear Leg Elevated Split Squat",
            ),
        ),
        SeedCategory(
            "Hamstrings", argb(0x16A085),
            wr(
                "Barbell Romanian Deadlift", "Barbell Stiff Legged Deadlift", "Machine Seated Leg Curl",
                "Machine Lying Leg Curl", "Glute Ham Raise",
            ),
        ),
        SeedCategory(
            "Glutes", argb(0xE67E22),
            wr("Barbell Glute Bridge", "Kettlebell Swing", "Cable Glute Kickback"),
        ),
        SeedCategory(
            "Calves", argb(0x8D6E63),
            wr(
                "Machine Standing Calf Raise", "Machine Seated Calf Raise", "Machine Donkey Calf Raise",
                "Barbell Calf Raise",
            ),
        ),
        SeedCategory(
            "Abs", argb(0xF1C40F),
            wr("Ab Wheel Rollout", "Cable Crunch", "Crunch", "Machine Crunch", "Decline Crunch") +
                listOf(
                    "Hanging Knee Raise" to REPS,
                    "Hanging Leg Raise" to REPS,
                    "Plank" to TIME,
                    "Side Plank" to TIME,
                ),
        ),
        SeedCategory(
            "Cardio", argb(0x607D8B),
            listOf(
                "Cycling", "Walking", "Rowing Machine", "Stationary Bike", "Swimming", "Treadmill Running",
                "Outdoor Running", "Elliptical Trainer",
            ).map { it to DISTANCE_AND_TIME } + ("Sled Drag" to WEIGHT_AND_DISTANCE),
        ),
    )

    /** (type, long name, short name): ids 1 none, 2 kg, 3 lbs, 4 cm, 5 in, 6 %. */
    private val MEASUREMENT_UNITS: List<Triple<Int, String, String>> = listOf(
        Triple(0, "", ""),
        Triple(1, "Kilograms", "kg"),
        Triple(1, "Pounds", "lbs"),
        Triple(2, "Centimetres", "cm"),
        Triple(2, "Inches", "in"),
        Triple(3, "Percent", "%"),
    )

    private const val UNIT_KG = 2L
    private const val UNIT_CM = 4L
    private const val UNIT_PERCENT = 6L

    /** Seeded metric; the welcome dialog's unit system switches them (seed-data.md). Bodyweight and Body Fat on. */
    private val MEASUREMENTS: List<Pair<String, Long>> = listOf("Bodyweight" to UNIT_KG, "Body Fat" to UNIT_PERCENT) +
        listOf(
            "Neck", "Shoulders", "Chest", "Waist", "Hips", "Upper Arm (Right)", "Upper Arm (Left)",
            "Forearm (Right)", "Forearm (Left)", "Thigh (Right)", "Thigh (Left)", "Calf (Right)", "Calf (Left)",
        ).map { it to UNIT_CM }

    private const val ENABLED_MEASUREMENTS = 2

    private const val DEFAULT_BAR_EXERCISE = 0L
    private const val DEFAULT_BAR_KG = 20.0
    private const val DEFAULT_BAR_LBS = 45.0
    private const val EZ_BAR_KG = 10.0
    private const val EZ_BAR_LBS = 25.0
    private const val TRAP_BAR_KG = 25.0
    private const val TRAP_BAR_LBS = 55.0
    private val EZ_CURL_BAR_EXERCISES = listOf("EZ Bar Curl", "EZ Bar Skullcrusher", "EZ Bar Preacher Curl")
    private const val TRAP_BAR_EXERCISE = "Trap Bar Deadlift"

    private const val PLATE_COUNT = 20
    private const val OPAQUE = 0xFF000000
    private val GREY = argb(0x7F8C8D)

    private val KG_PLATES: List<SeedPlate> = listOf(
        SeedPlate(50.0, false, argb(0x2C3E50), 1.5, 1.0),
        SeedPlate(25.0, true, argb(0xC0392B), 1.2, 1.0),
        SeedPlate(20.0, true, argb(0x2980B9), 1.0, 1.0),
        SeedPlate(15.0, true, argb(0xF39C12), 0.75, 1.0),
        SeedPlate(10.0, true, argb(0x27AE60), 0.75, 1.0),
        SeedPlate(5.0, true, argb(0xE74C3C), 0.5, 0.5),
        SeedPlate(2.5, true, GREY, 0.35, 0.35),
        SeedPlate(1.25, true, GREY, 0.25, 0.25),
        SeedPlate(1.0, false, GREY, 0.25, 0.25),
        SeedPlate(0.5, false, GREY, 0.15, 0.2),
        SeedPlate(0.25, false, GREY, 0.15, 0.15),
    )

    private val LB_PLATES: List<SeedPlate> = listOf(
        SeedPlate(100.0, false, argb(0x2C3E50), 1.5, 1.0),
        SeedPlate(55.0, false, argb(0xC0392B), 1.2, 1.0),
        SeedPlate(45.0, true, argb(0x2980B9), 1.0, 1.0),
        SeedPlate(35.0, true, argb(0xF39C12), 0.75, 1.0),
        SeedPlate(25.0, true, argb(0x27AE60), 0.75, 1.0),
        SeedPlate(10.0, true, argb(0xE74C3C), 0.5, 0.5),
        SeedPlate(5.0, true, GREY, 0.35, 0.35),
        SeedPlate(2.5, true, GREY, 0.25, 0.25),
        SeedPlate(1.25, true, GREY, 0.2, 0.2),
        SeedPlate(1.0, false, GREY, 0.2, 0.2),
        SeedPlate(0.5, false, GREY, 0.15, 0.15),
        SeedPlate(0.25, false, GREY, 0.1, 0.1),
    )
}
