package app.liftmatrix.core.domain.settings

import app.liftmatrix.core.db.createTestDatabase
import app.liftmatrix.core.prefs.UnitSystem
import kotlin.test.Test
import kotlin.test.assertEquals

/** The welcome dialog's unit system also sets the built-in measurement units (FR-101, Detail §10, §14). */
class WelcomeSetupTest {
    private val db = createTestDatabase()

    private fun unitOf(key: String): Long =
        db.measurementQueries.selectMeasurementByBuiltinKey(key).executeAsOne().unit_id

    @Test
    fun imperialGivesPoundsAndInches() {
        WelcomeSetup.applyMeasurementUnits(db, UnitSystem.IMPERIAL)
        assertEquals(3L, unitOf("bodyweight"), "lbs")
        assertEquals(5L, unitOf("waist"), "in")
        assertEquals(5L, unitOf("calf_left"), "in")
        assertEquals(6L, unitOf("body_fat"), "body fat stays %")
    }

    @Test
    fun metricGivesKilogramsAndCentimetres() {
        WelcomeSetup.applyMeasurementUnits(db, UnitSystem.IMPERIAL)
        WelcomeSetup.applyMeasurementUnits(db, UnitSystem.METRIC)
        assertEquals(2L, unitOf("bodyweight"), "kg")
        assertEquals(4L, unitOf("neck"), "cm")
        assertEquals(6L, unitOf("body_fat"))
    }

    @Test
    fun customMeasurementsAreLeftAlone() {
        db.measurementQueries.insertSeedMeasurement("Grip", null, 2, true)
        WelcomeSetup.applyMeasurementUnits(db, UnitSystem.IMPERIAL)
        val grip = db.measurementQueries.selectMeasurements().executeAsList().first { it.name == "Grip" }
        assertEquals(2L, grip.unit_id)
    }
}
