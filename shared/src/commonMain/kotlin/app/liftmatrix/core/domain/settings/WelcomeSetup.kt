package app.liftmatrix.core.domain.settings

import app.liftmatrix.core.prefs.UnitSystem
import app.liftmatrix.db.LiftMatrixDb

/**
 * The first-launch welcome dialog's unit system also sets the built-in measurement units (FR-101, Detail §10, §14):
 * Metric gives kg and cm, Imperial gives lbs and in. Body Fat stays in %; custom measurements are left alone.
 */
object WelcomeSetup {
    private const val KG = 2L
    private const val LBS = 3L
    private const val CM = 4L
    private const val INCHES = 5L

    private const val BODYWEIGHT = "bodyweight"
    private val GIRTHS = listOf(
        "neck", "shoulders", "chest", "waist", "hips", "upper_arm_right", "upper_arm_left", "forearm_right",
        "forearm_left", "thigh_right", "thigh_left", "calf_right", "calf_left",
    )

    fun applyMeasurementUnits(database: LiftMatrixDb, unitSystem: UnitSystem) {
        val imperial = unitSystem == UnitSystem.IMPERIAL
        val queries = database.measurementQueries
        database.transaction {
            fun set(key: String, unitId: Long) {
                queries.selectMeasurementByBuiltinKey(key).executeAsOneOrNull()?.let {
                    queries.updateMeasurementUnit(unitId = unitId, id = it._id)
                }
            }
            set(BODYWEIGHT, if (imperial) LBS else KG)
            GIRTHS.forEach { set(it, if (imperial) INCHES else CM) }
        }
    }
}
