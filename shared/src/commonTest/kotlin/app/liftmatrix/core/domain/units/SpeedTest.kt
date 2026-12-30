package app.liftmatrix.core.domain.units

import app.liftmatrix.core.model.DistanceUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Speed and pace (Detail §8): km/h, or mph for feet and miles; pace = 60 / speed as mm:ss, 2 decimals. */
class SpeedTest {
    @Test
    fun metresPerSecond() {
        assertEquals(5_000.0 / 1_500, Speed.metresPerSecond(5_000.0, 1_500))
        assertNull(Speed.metresPerSecond(5_000.0, 0))
        assertNull(Speed.metresPerSecond(0.0, 600))
    }

    @Test
    fun kilometresPerHourForMetricUnits() {
        val speed = Speed.forDisplay(Speed.metresPerSecond(5_000.0, 1_500)!!, DistanceUnit.KILOMETRES)
        assertEquals(Speed.Unit.KMH, speed.unit)
        assertEquals(12.0, speed.value)
        assertEquals("5:00", speed.pace)
    }

    @Test
    fun milesPerHourForFeetAndMiles() {
        val speed = Speed.forDisplay(Speed.metresPerSecond(1_609.344, 480)!!, DistanceUnit.MILES)
        assertEquals(Speed.Unit.MPH, speed.unit)
        assertEquals(7.5, speed.value)
        assertEquals("8:00", speed.pace)
        assertEquals(Speed.Unit.MPH, Speed.forDisplay(3.0, DistanceUnit.FEET).unit)
    }

    @Test
    fun speedRoundsToTwoDecimalsAndPaceToWholeSeconds() {
        val speed = Speed.forDisplay(Speed.metresPerSecond(3_000.0, 1_000)!!, DistanceUnit.METRES)
        assertEquals(10.8, speed.value)
        assertEquals("5:33", speed.pace)
    }
}
