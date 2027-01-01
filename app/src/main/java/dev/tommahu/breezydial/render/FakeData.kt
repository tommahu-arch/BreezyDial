package dev.tommahu.breezydial.render

import dev.tommahu.breezydial.model.Condition
import dev.tommahu.breezydial.model.DialData
import dev.tommahu.breezydial.model.HourSlot
import dev.tommahu.breezydial.model.PrecipHour
import dev.tommahu.breezydial.model.PressurePoint
import java.util.Calendar
import kotlin.math.sin

/** Deterministic sample data for previews; [gaps] drops slots to exercise the "fewer than 12" path. */
object FakeData {
    fun sample(nowMillis: Long = System.currentTimeMillis(), gaps: Boolean = false): DialData {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val startHour = cal.get(Calendar.HOUR_OF_DAY)
        val conditions = listOf(
            Condition.CLEAR, Condition.PARTLY_CLOUDY, Condition.CLOUDY, Condition.FOG, Condition.HAZE, Condition.RAIN,
            Condition.THUNDER, Condition.SNOW, Condition.SLEET, Condition.HAIL, Condition.WIND, Condition.UNKNOWN,
        )
        var slots = (0 until 12).map { i ->
            val h = (startHour + i) % 24
            HourSlot(h, conditions[i], isDaylight = h in 7..19, tempC = 14.0 + 6 * sin(i / 3.0) - 1.4)
        }
        if (gaps) slots = slots.filterIndexed { i, _ -> i % 3 != 2 }
        val base = nowMillis - nowMillis % 3_600_000L
        val pressure = (0..24).map { PressurePoint(base + it * 3_600_000L, 1016.0 - it * 0.35 + 2 * sin(it / 4.0)) }
        val rain = listOf(0.0, 0.0, 0.2, 0.6, 1.4, 2.8, 1.9, 0.7, 0.0, 0.0, 0.3, 1.1)
        val pastPrecip = (rain + rain).mapIndexed { i, mm -> PrecipHour(base - (23 - i) * 3_600_000L, mm) }
        return DialData(
            locationName = "Sampleville",
            nowMillis = nowMillis,
            refreshTimeMillis = nowMillis - 25 * 60_000L,
            nowTempC = 12.6,
            nowCondition = Condition.PARTLY_CLOUDY,
            nowText = "Partly cloudy with a long description",
            nowIsDaylight = true,
            nowPressureHpa = pressure.first().hpa,
            ringStartHour = startHour % 24,
            slots = slots,
            pressure = pressure,
            pastPrecip = pastPrecip,
        )
    }
}
