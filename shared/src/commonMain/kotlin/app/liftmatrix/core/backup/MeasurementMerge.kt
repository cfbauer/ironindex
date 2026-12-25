package app.liftmatrix.core.backup

import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.db.LiftMatrixDb

/**
 * Body measurements and their records for *Add workouts* (Detail §13.2 *Add*): built-in measurements match by
 * `builtin_key`, others by exact name, and only with a unit of the same type. Records take the live measurement's
 * unit and skip one already logged at the same date, time and value.
 */
internal class MeasurementMerge(database: LiftMatrixDb, private val tally: Tally, private val progress: Progress) {
    private val queries = database.measurementQueries
    private val units = queries.selectUnits().executeAsList()
        .map { LiveUnit(it._id, it.type, it.long_name) }.toMutableList()
    private val measurements = queries.selectMeasurements().executeAsList()
        .map { LiveMeasurement(it._id, it.name, it.builtin_key, it.unit_id) }.sortedBy { it.id }.toMutableList()

    /** Per live measurement, the records it has: date, time and value in hundredths. */
    private val recorded = HashMap<Long, MutableSet<Triple<String, String, Long>>>()

    fun add(source: MergeSource) {
        val staged = source.measurements.associateBy { it.id }
        val live = source.measurements.associate { measurement ->
            measurement.id to measurement(measurement, source).also { progress.step() }
        }
        source.forEachRecord { record ->
            add(record, fromUnit = staged.getValue(record.measurementId).unitId, live.getValue(record.measurementId))
            progress.step()
        }
    }

    /** The matching live measurement; else, when the match's unit has another type, a numbered one; else a new one. */
    private fun measurement(staged: StagedMeasurement, source: MergeSource): LiveMeasurement {
        val type = source.units.getValue(staged.unitId).type
        val candidate = staged.builtinKey?.let { key -> measurements.firstOrNull { it.builtinKey == key } }
            ?: measurements.firstOrNull { it.name == staged.name }
        val match = candidate?.takeIf { unitType(it.unitId) == type }
            ?: if (candidate != null) numbered(staged, type) else null
        return match ?: create(staged, source.units.getValue(staged.unitId))
    }

    private fun numbered(staged: StagedMeasurement, type: Int): LiveMeasurement? =
        measurements.filter { unitType(it.unitId) == type }
            .mapNotNull { row -> NumberedName.numberOf(row.name, staged.name)?.let { number -> number to row } }
            .minByOrNull { it.first }?.second

    private fun unitType(unitId: Long): Int? = units.firstOrNull { it.id == unitId }?.type

    /**
     * A new measurement with its unit, goal and enabled flag. It keeps its `builtin_key` only when no live row has
     * it; otherwise it is a custom one.
     */
    private fun create(staged: StagedMeasurement, unit: StagedUnit): LiveMeasurement {
        val names = measurements.map { it.name }
        val name = if (staged.name in names) NumberedName.firstFree(staged.name, names) else staged.name
        val key = staged.builtinKey?.takeIf { key -> measurements.none { it.builtinKey == key } }
        val unitId = unit(unit)
        queries.insertMeasurement(
            name = name,
            builtin_key = key,
            unit_id = unitId,
            goal_type = staged.goalType,
            goal_value = staged.goalValue,
            custom = key == null || staged.custom,
            enabled = staged.enabled,
            sort_order = queries.nextMeasurementSortOrder().executeAsOne().toInt(),
        )
        val created = LiveMeasurement(queries.lastInsertedId().executeAsOne(), name, key, unitId)
        measurements += created
        return created
    }

    /** A live unit of the same name and type, else a new one. */
    private fun unit(staged: StagedUnit): Long =
        units.firstOrNull { it.longName == staged.longName && it.type == staged.type }?.id ?: run {
            queries.insertUnit(staged.type, staged.longName, staged.shortName)
            queries.lastInsertedId().executeAsOne().also { id -> units += LiveUnit(id, staged.type, staged.longName) }
        }

    private fun add(record: StagedRecord, fromUnit: Long, target: LiveMeasurement) {
        val value = convert(record.value, fromUnit, target.unitId)
            ?.let { converted -> Units.roundForStorage(converted).takeIf { it > 0 } ?: converted }
            ?: record.value
        val logged = recorded.getOrPut(target.id) {
            queries.selectRecords(target.id).executeAsList()
                .map { Triple(it.date, it.time, Units.hundredths(it.value_)) }.toMutableSet()
        }
        if (logged.add(Triple(record.date, record.time, Units.hundredths(value)))) {
            queries.insertRecord(target.id, record.date, record.time, value, record.comment)
            tally.measurementRecordsAdded++
        }
    }

    private data class LiveUnit(val id: Long, val type: Int, val longName: String)

    private data class LiveMeasurement(val id: Long, val name: String, val builtinKey: String?, val unitId: Long)

    private companion object {
        // The seeded units (seed-data.md) have the same ids in every Lift Matrix database and every converted FitNotes
        // backup: 2 kg, 3 lbs, 4 cm, 5 in.
        const val KG = 2L
        const val LBS = 3L
        const val CM = 4L
        const val INCHES = 5L

        /** [value] in the staged unit [from] as a value in the live unit [to] (Detail §10), or null to keep it. */
        fun convert(value: Double, from: Long, to: Long): Double? = when (from to to) {
            KG to LBS -> Units.kgToLbs(value)
            LBS to KG -> Units.lbsToKg(value)
            CM to INCHES -> value * Units.INCHES_PER_CM
            INCHES to CM -> value / Units.INCHES_PER_CM
            else -> null
        }
    }
}
