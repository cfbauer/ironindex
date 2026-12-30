package app.liftmatrix.core.domain.records

import app.liftmatrix.core.domain.records.RecordsFixture.Companion.BENCH
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.DUMBBELL_BENCH
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.HANGING_LEG_RAISE
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.OUTDOOR_RUNNING
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.PLANK
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.SLED_DRAG
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.SQUAT
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.TREADMILL
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.day
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.testing.readTestResource
import kotlinx.datetime.LocalDate
import kotlin.math.roundToLong
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Personal-record recompute (Detail §12, SC-005): against the hand-worked reference data set, after deletes, moves and
 * exercise type changes, and against an independent brute-force calculation on random data.
 */
class RecomputeTest {
    private val f = RecordsFixture()

    @Test
    fun recomputeMatchesTheReferenceDataSet() {
        val ids = insertReference()
        f.recompute.all()
        assertFlags(ids) { it.pr }
    }

    @Test
    fun loggingTheReferenceSetsOneByOneMatchesIt() {
        prepareReferenceTypes()
        // Pending sets are planned, not logged: they are written last so no save fills them.
        val (pending, logged) = reference.partition { it.pending }
        val ids = logged.associate { row -> row.label to f.save(row.exerciseId, row.date, row.values) } +
            pending.associate { row -> row.label to f.insert(row.exerciseId, row.date, row.values, pending = true) }
        assertFlags(ids) { it.pr }
    }

    @Test
    fun afterDeletesMovesAndTypeChangesTheFlagsMatchTheReference() {
        val ids = insertReference()
        f.recompute.all()

        f.lifecycle.delete(ids.getValue("b7"))
        f.lifecycle.delete(ids.getValue("c3"))
        f.move(ids.getValue("p3"), day(11, 5))
        f.move(ids.getValue("s2"), day(11, 10))
        f.typeChange.apply(OUTDOOR_RUNNING, ExerciseType.DISTANCE_AND_TIME)
        f.typeChange.apply(TREADMILL, ExerciseType.DISTANCE)
        f.typeChange.apply(SLED_DRAG, ExerciseType.WEIGHT)

        assertFlags(ids.filterKeys { it != "b7" && it != "c3" }) { it.prAfter!! }
        EXERCISES.values.forEach { exerciseId ->
            val sets = f.trainingLog.exerciseHistory(exerciseId)
            val expected = Oracle.flags(sets, f.typeOf(exerciseId))
            assertEquals(expected, f.flagged(exerciseId), "exercise $exerciseId agrees with the oracle")
        }
    }

    @Test
    fun recomputeClearsFlagsThatShouldNotBeThere() {
        val pending = f.insert(BENCH, day(11, 1), SetValues(100.0, 5), pending = true)
        val noRecords = f.insert(TREADMILL, day(11, 1), SetValues(distance = 5.0, durationSeconds = 1800))
        val beaten = f.insert(BENCH, day(11, 2), SetValues(90.0, 5))
        val best = f.insert(BENCH, day(11, 3), SetValues(95.0, 5))
        listOf(pending, noRecords, beaten).forEach { f.markRecord(it) }

        f.recompute.all()

        assertEquals(setOf(best), f.flagged(BENCH))
        assertEquals(emptySet(), f.flagged(TREADMILL))
    }

    @Test
    fun recomputeAllReportsProgressPerExerciseEvenWithTrackingOff() {
        f.tracking = false
        val set = f.insert(BENCH, day(11, 1), SetValues(100.0, 5))
        val progress = mutableListOf<Pair<Int, Int>>()

        f.recompute.all { done, total -> progress += done to total }

        val total = f.database.exerciseQueries.countAll().executeAsOne().toInt()
        assertEquals((1..total).map { it to total }, progress)
        assertTrue(f.isRecord(set), "Calculate Personal Records is explicit, so it runs with tracking off")
    }

    @Test
    fun recomputingAnExerciseIsAtomic() {
        val ids = (1..4).map { f.insert(BENCH, day(11, it), SetValues(100.0 + it, 6 - it)) }
        ids.forEach { f.markRecord(it, isRecord = false) }
        f.harness.assertAtomic { f.recompute.exercise(BENCH) }
        assertEquals(ids.toSet(), f.flagged(BENCH))
    }

    @Test
    fun recomputeAndDetectionAgreeWithAnIndependentCalculation() {
        RECORD_TYPES.forEach { type ->
            repeat(RANDOM_RUNS) { seed ->
                val sets = randomSets(type, Random(seed))
                val expected = Oracle.flags(sets, type)
                assertEquals(expected, Recompute.flags(sets, type), "recompute, $type, seed $seed")
                assertEquals(expected, replayDetection(sets, type), "detection, $type, seed $seed")
            }
        }
    }

    // Reference data

    /** One CSV row, a field per column. */
    @Suppress("LongParameterList")
    private class Row(
        val label: String,
        val exerciseId: Long,
        val date: LocalDate,
        val values: SetValues,
        val pending: Boolean,
        val pr: Boolean,
        val prAfter: Boolean?,
    )

    private val reference: List<Row> by lazy {
        readTestResource("records/reference.csv").lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .drop(1)
            .map { line ->
                val c = line.split(",")
                Row(
                    label = c[0],
                    exerciseId = EXERCISES.getValue(c[1]),
                    date = LocalDate.parse(c[2]),
                    values = SetValues(
                        metricWeight = c[3].toDouble(),
                        reps = c[4].toInt(),
                        distance = c[5].toDouble(),
                        distanceUnit = DistanceUnit.fromId(c[6].toInt()),
                        durationSeconds = c[7].toLong(),
                    ),
                    pending = c[8] == "1",
                    pr = c[9] == "1",
                    prAfter = if (c[10] == "-") null else c[10] == "1",
                )
            }
    }

    private fun prepareReferenceTypes() {
        f.setType(DUMBBELL_BENCH, ExerciseType.WEIGHT)
        f.setType(OUTDOOR_RUNNING, ExerciseType.DISTANCE)
    }

    /** Every reference row written straight to the table, unflagged; returns label → id. */
    private fun insertReference(): Map<String, Long> {
        prepareReferenceTypes()
        return reference.associate { row -> row.label to f.insert(row.exerciseId, row.date, row.values, row.pending) }
    }

    private fun assertFlags(ids: Map<String, Long>, expected: (Row) -> Boolean) {
        val rows = reference.associateBy { it.label }
        val wrong = ids.filter { (label, id) -> f.isRecord(id) != expected(rows.getValue(label)) }.keys
        assertTrue(wrong.isEmpty(), "rows with the wrong flag: $wrong")
    }

    // Random data

    private fun randomSets(type: ExerciseType, random: Random): List<LoggedSet> =
        (1..random.nextInt(1, MAX_RANDOM_SETS)).map { id ->
            val unit = if (random.nextBoolean()) DistanceUnit.METRES else DistanceUnit.KILOMETRES
            val metres = random.nextInt(0, 20) * 250.0
            val values = SetValues(
                metricWeight = random.nextInt(0, 12) * 2.5,
                reps = random.nextInt(0, 9),
                distance = if (unit == DistanceUnit.METRES) metres else metres / 1000,
                distanceUnit = unit,
                durationSeconds = random.nextLong(0, 10) * 15,
            ).keepingFieldsOf(type)
            LoggedSet(
                id = id.toLong(),
                exerciseId = BENCH,
                date = day(11, random.nextInt(1, 8)),
                values = values,
                isPending = random.nextInt(10) == 0,
            )
        }

    /** Detection applied set by set in id order, as if each were logged in turn (dates may go backwards). */
    private fun replayDetection(sets: List<LoggedSet>, type: ExerciseType): Set<Long> {
        val flagged = mutableSetOf<Long>()
        sets.forEachIndexed { index, candidate ->
            val others = sets.take(index).map { it.copy(isPersonalRecord = it.id in flagged) }
            val detection = PersonalRecords.detect(candidate, others, type)
            if (detection.isRecord) {
                flagged += candidate.id
                flagged -= detection.cleared
            }
        }
        return flagged
    }

    /**
     * The §12 rules read literally, set against every other set, with no sorting or walking: a set is a record when
     * no other eligible set beats or ties it with a claim at least as good.
     */
    private object Oracle {
        fun flags(sets: List<LoggedSet>, type: ExerciseType): Set<Long> {
            val eligible = sets.filter { eligible(it, type) }
            return eligible.filter { set ->
                eligible.none { other -> other.id != set.id && beats(other, set, type) }
            }.map { it.id }.toSet()
        }

        private fun eligible(set: LoggedSet, type: ExerciseType): Boolean {
            val v = set.values
            return !set.isPending && when (type) {
                ExerciseType.WEIGHT_AND_REPS -> v.metricWeight > 0 && v.reps > 0
                ExerciseType.WEIGHT -> v.metricWeight > 0
                ExerciseType.REPS -> v.reps > 0
                ExerciseType.DISTANCE -> v.distance > 0
                ExerciseType.TIME -> v.durationSeconds > 0
                else -> false
            }
        }

        /** [other] keeps [set] from being a record. */
        private fun beats(other: LoggedSet, set: LoggedSet, type: ExerciseType): Boolean {
            val earlier = other.date < set.date || (other.date == set.date && other.id < set.id)
            return if (type == ExerciseType.WEIGHT_AND_REPS) {
                val w = cents(other.values.metricWeight).compareTo(cents(set.values.metricWeight))
                other.values.reps >= set.values.reps &&
                    (w > 0 || (w == 0 && (other.values.reps > set.values.reps || earlier)))
            } else {
                val s = score(other, type).compareTo(score(set, type))
                s > 0 || (s == 0 && earlier)
            }
        }

        private fun score(set: LoggedSet, type: ExerciseType): Long = when (type) {
            ExerciseType.WEIGHT -> cents(set.values.metricWeight)
            ExerciseType.REPS -> set.values.reps.toLong()
            ExerciseType.DISTANCE -> cents(set.values.distance * set.values.distanceUnit.metres)
            else -> set.values.durationSeconds
        }

        private fun cents(value: Double): Long = (value * 100).roundToLong()
    }

    private companion object {
        val EXERCISES = mapOf(
            "bench" to BENCH,
            "squat" to SQUAT,
            "carry" to DUMBBELL_BENCH,
            "legraise" to HANGING_LEG_RAISE,
            "run" to OUTDOOR_RUNNING,
            "plank" to PLANK,
            "treadmill" to TREADMILL,
            "sled" to SLED_DRAG,
        )
        val RECORD_TYPES = listOf(
            ExerciseType.WEIGHT_AND_REPS,
            ExerciseType.WEIGHT,
            ExerciseType.REPS,
            ExerciseType.DISTANCE,
            ExerciseType.TIME,
        )
        const val RANDOM_RUNS = 300
        const val MAX_RANDOM_SETS = 40
    }
}
