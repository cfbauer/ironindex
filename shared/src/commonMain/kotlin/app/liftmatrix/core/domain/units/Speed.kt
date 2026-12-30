package app.liftmatrix.core.domain.units

import app.liftmatrix.core.model.DistanceUnit
import kotlin.math.roundToLong

/**
 * Speed and pace for distance-and-time sets (Detail §8): speed in mph when the distance unit is feet or miles,
 * otherwise km/h, rounded to 2 decimals; pace = 60 / speed, shown as `m:ss` per mile or kilometre.
 */
object Speed {
    enum class Unit { KMH, MPH }

    /** [value] in [unit]; [pace] in minutes and seconds per mile (mph) or kilometre (km/h). */
    data class Display(val value: Double, val unit: Unit, val pace: String)

    private const val KMH_PER_MPS = 3.6
    private const val MPH_PER_MPS = 3_600.0 / 1_609.344
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600.0

    /** Metres per second, or null when distance or time is missing. */
    fun metresPerSecond(distanceMetres: Double, seconds: Long): Double? =
        if (distanceMetres > 0.0 && seconds > 0) distanceMetres / seconds else null

    fun forDisplay(metresPerSecond: Double, unit: DistanceUnit): Display {
        val imperial = unit == DistanceUnit.FEET || unit == DistanceUnit.MILES
        val exact = metresPerSecond * if (imperial) MPH_PER_MPS else KMH_PER_MPS
        val paceSeconds = (SECONDS_PER_HOUR / exact).roundToLong()
        val paceRemainder = (paceSeconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')
        val pace = "${paceSeconds / SECONDS_PER_MINUTE}:$paceRemainder"
        return Display(Units.roundForStorage(exact), if (imperial) Unit.MPH else Unit.KMH, pace)
    }
}
