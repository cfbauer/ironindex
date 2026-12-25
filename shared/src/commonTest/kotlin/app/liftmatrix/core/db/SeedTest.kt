package app.liftmatrix.core.db

import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.db.LiftMatrixDb
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A new database holds exactly the rows in docs/seed-data.md (Detail §3.4). */
class SeedTest {
    private lateinit var db: LiftMatrixDb

    @BeforeTest
    fun setUp() {
        db = createTestDatabase()
    }

    @Test
    fun elevenCategoriesWithTheirIdsColoursAndKeys() {
        val expected = listOf(
            Triple("Shoulders", "shoulders", 0xFF8E44AD),
            Triple("Triceps", "triceps", 0xFF27AE60),
            Triple("Biceps", "biceps", 0xFFF39C12),
            Triple("Chest", "chest", 0xFFC0392B),
            Triple("Back", "back", 0xFF2980B9),
            Triple("Quads", "quads", 0xFF54B2B6),
            Triple("Hamstrings", "hamstrings", 0xFF16A085),
            Triple("Glutes", "glutes", 0xFFE67E22),
            Triple("Calves", "calves", 0xFF8D6E63),
            Triple("Abs", "abs", 0xFFF1C40F),
            Triple("Cardio", "cardio", 0xFF607D8B),
        )
        val categories = db.categoryQueries.selectAllManual().executeAsList()
        assertEquals(expected.size, categories.size)
        categories.forEachIndexed { index, category ->
            val (name, key, colour) = expected[index]
            assertEquals(index + 1L, category._id, name)
            assertEquals(name, category.name)
            assertEquals(key, category.builtin_key)
            assertEquals(colour.toInt(), category.colour, "$name colour is signed ARGB with alpha FF")
            assertEquals(0, category.sort_order)
        }
    }

    @Test
    fun oneHundredAndTwoExercisesInSeedOrder() {
        val exercises = db.exerciseQueries.selectAll().executeAsList().sortedBy { it._id }
        assertEquals(102, exercises.size)
        assertEquals((1L..102L).toList(), exercises.map { it._id })
        assertEquals(102, exercises.map { it.name }.toSet().size, "names are unique")

        val byType = exercises.groupingBy { ExerciseType.fromId(it.exercise_type_id) }.eachCount()
        assertEquals(
            mapOf(
                ExerciseType.WEIGHT_AND_REPS to 89,
                ExerciseType.DISTANCE_AND_TIME to 8,
                ExerciseType.WEIGHT_AND_DISTANCE to 1,
                ExerciseType.REPS to 2,
                ExerciseType.TIME to 2,
            ),
            byType,
        )

        val perCategory = exercises.groupingBy { it.category_id }.eachCount()
        assertEquals(
            mapOf(
                1L to 16, 2L to 10, 3L to 10, 4L to 11, 5L to 17, 6L to 8,
                7L to 5, 8L to 3, 9L to 4, 10L to 9, 11L to 9,
            ),
            perCategory,
        )
    }

    @Test
    fun exercisesHaveKeysAndDefaultColumns() {
        val exercises = db.exerciseQueries.selectAll().executeAsList()
        exercises.forEach { exercise ->
            assertEquals(snakeCase(exercise.name), exercise.builtin_key, exercise.name)
            assertNull(exercise.notes)
            assertNull(exercise.weight_increment)
            assertNull(exercise.default_graph_id)
            assertNull(exercise.default_rest_time)
            assertEquals(0, exercise.weight_unit_id)
            assertEquals(false, exercise.is_favourite)
        }
    }

    @Test
    fun spotCheckExercises() {
        fun check(id: Long, name: String, key: String, categoryId: Long, type: ExerciseType) {
            val exercise = db.exerciseQueries.selectById(id).executeAsOne()
            assertEquals(name, exercise.name)
            assertEquals(key, exercise.builtin_key)
            assertEquals(categoryId, exercise.category_id)
            assertEquals(type.id, exercise.exercise_type_id)
        }
        check(1, "Barbell Overhead Press", "barbell_overhead_press", 1, ExerciseType.WEIGHT_AND_REPS)
        check(28, "EZ Bar Curl", "ez_bar_curl", 3, ExerciseType.WEIGHT_AND_REPS)
        check(37, "Barbell Flat Bench Press", "barbell_flat_bench_press", 4, ExerciseType.WEIGHT_AND_REPS)
        check(50, "Barbell Sumo Deadlift", "barbell_sumo_deadlift", 5, ExerciseType.WEIGHT_AND_REPS)
        check(
            72, "Dumbbell Rear Leg Elevated Split Squat", "dumbbell_rear_leg_elevated_split_squat", 6,
            ExerciseType.WEIGHT_AND_REPS,
        )
        check(80, "Cable Glute Kickback", "cable_glute_kickback", 8, ExerciseType.WEIGHT_AND_REPS)
        check(90, "Hanging Knee Raise", "hanging_knee_raise", 10, ExerciseType.REPS)
        check(91, "Hanging Leg Raise", "hanging_leg_raise", 10, ExerciseType.REPS)
        check(92, "Plank", "plank", 10, ExerciseType.TIME)
        check(93, "Side Plank", "side_plank", 10, ExerciseType.TIME)
        check(94, "Cycling", "cycling", 11, ExerciseType.DISTANCE_AND_TIME)
        check(101, "Elliptical Trainer", "elliptical_trainer", 11, ExerciseType.DISTANCE_AND_TIME)
        check(102, "Sled Drag", "sled_drag", 11, ExerciseType.WEIGHT_AND_DISTANCE)
    }

    @Test
    fun sixMeasurementUnits() {
        val units = db.measurementQueries.selectUnits().executeAsList()
        assertEquals(
            listOf(
                Triple(0, "", ""),
                Triple(1, "Kilograms", "kg"),
                Triple(1, "Pounds", "lbs"),
                Triple(2, "Centimetres", "cm"),
                Triple(2, "Inches", "in"),
                Triple(3, "Percent", "%"),
            ),
            units.map { Triple(it.type, it.long_name, it.short_name) },
        )
        assertEquals((1L..6L).toList(), units.map { it._id })
    }

    @Test
    fun fifteenMeasurementsWithKeysSeededMetric() {
        val expected = listOf(
            Triple("Bodyweight", "bodyweight", 2L),
            Triple("Body Fat", "body_fat", 6L),
            Triple("Neck", "neck", 4L),
            Triple("Shoulders", "shoulders", 4L),
            Triple("Chest", "chest", 4L),
            Triple("Waist", "waist", 4L),
            Triple("Hips", "hips", 4L),
            Triple("Upper Arm (Right)", "upper_arm_right", 4L),
            Triple("Upper Arm (Left)", "upper_arm_left", 4L),
            Triple("Forearm (Right)", "forearm_right", 4L),
            Triple("Forearm (Left)", "forearm_left", 4L),
            Triple("Thigh (Right)", "thigh_right", 4L),
            Triple("Thigh (Left)", "thigh_left", 4L),
            Triple("Calf (Right)", "calf_right", 4L),
            Triple("Calf (Left)", "calf_left", 4L),
        )
        val measurements = db.measurementQueries.selectMeasurements().executeAsList()
        assertEquals(expected.size, measurements.size)
        measurements.forEachIndexed { index, measurement ->
            val (name, key, unitId) = expected[index]
            assertEquals(index + 1L, measurement._id)
            assertEquals(name, measurement.name)
            assertEquals(key, measurement.builtin_key)
            assertEquals(unitId, measurement.unit_id, name)
            assertEquals(index < 2, measurement.enabled, "$name enabled")
            assertEquals(false, measurement.custom)
            assertEquals(0, measurement.goal_type)
            assertEquals(0, measurement.sort_order)
        }
    }

    @Test
    fun barsPerUnitWithEzCurlAndTrapBarPresets() {
        fun exerciseId(key: String) = db.exerciseQueries.selectByBuiltinKey(key).executeAsOne()._id
        val ez = listOf("ez_bar_curl", "ez_bar_skullcrusher", "ez_bar_preacher_curl").map(::exerciseId)
        val trap = exerciseId("trap_bar_deadlift")
        val expected = buildSet {
            add(Triple(0L, 0, 20.0))
            add(Triple(0L, 1, 45.0))
            ez.forEach { add(Triple(it, 0, 10.0)); add(Triple(it, 1, 25.0)) }
            add(Triple(trap, 0, 25.0))
            add(Triple(trap, 1, 55.0))
        }
        val bars = db.barbellQueries.selectAll().executeAsList().map { Triple(it.exercise_id, it.unit, it.weight) }
        assertEquals(10, bars.size)
        assertEquals(expected, bars.toSet())
    }

    @Test
    fun platesPerUnit() {
        val kg = db.plateQueries.selectForUnit(0).executeAsList()
        assertEquals(
            listOf(50.0, 25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 1.0, 0.5, 0.25),
            kg.map { it.weight },
        )
        assertEquals(
            listOf(false, true, true, true, true, true, true, true, false, false, false),
            kg.map { it.enabled },
        )
        val kg20 = kg.first { it.weight == 20.0 }
        assertEquals(0xFF2980B9.toInt(), kg20.colour)
        assertEquals(1.0, kg20.width_ratio)
        assertEquals(1.0, kg20.height_ratio)
        val kg05 = kg.first { it.weight == 0.5 }
        assertEquals(0.15, kg05.width_ratio)
        assertEquals(0.2, kg05.height_ratio)

        val lbs = db.plateQueries.selectForUnit(1).executeAsList()
        assertEquals(
            listOf(100.0, 55.0, 45.0, 35.0, 25.0, 10.0, 5.0, 2.5, 1.25, 1.0, 0.5, 0.25),
            lbs.map { it.weight },
        )
        assertEquals(
            listOf(false, false, true, true, true, true, true, true, true, false, false, false),
            lbs.map { it.enabled },
        )
        val lb025 = lbs.first { it.weight == 0.25 }
        assertEquals(0.1, lb025.width_ratio)
        assertEquals(0.1, lb025.height_ratio)

        (kg + lbs).forEach { assertEquals(20, it.count) }
        val grey = 0xFF7F8C8D.toInt()
        assertTrue(kg.filter { it.weight <= 2.5 }.all { it.colour == grey }, "small kg plates are grey")
        assertTrue(lbs.filter { it.weight <= 5.0 }.all { it.colour == grey }, "small lb plates are grey")
    }

    @Test
    fun noUserDataIsSeeded() {
        assertEquals(0L, db.trainingLogQueries.datesWithSets().executeAsList().size.toLong())
        assertTrue(db.routineQueries.selectRoutines().executeAsList().isEmpty())
        assertTrue(db.repMaxGridFavouriteQueries.selectAll().executeAsList().isEmpty())
        assertTrue(db.exerciseGraphFavouriteQueries.selectAll().executeAsList().isEmpty())
    }

    @Test
    fun schemaVersionAndForeignKeys() {
        val driver = createTestDriver()
        assertEquals(1L, DatabaseFactory.userVersion(driver))
        assertTrue(DatabaseFactory.foreignKeysEnabled(driver))
    }

    private fun snakeCase(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
}
