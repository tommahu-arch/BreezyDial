package dev.tommahu.breezydial.data.breezy

import dev.tommahu.breezydial.model.Condition
import dev.tommahu.breezydial.model.DialData
import dev.tommahu.breezydial.model.HourSlot
import dev.tommahu.breezydial.model.PrecipHour
import dev.tommahu.breezydial.model.PressurePoint
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * Maps Breezy's weather JSON (see BreezyWeather / BreezyHourly / BreezyCurrent in the data-sharing
 * library) to the app-owned [DialData]. Uses the platform org.json. Every field is optional.
 * Expects temperatureUnit=c, pressureUnit=hpa and precipitationUnit=mm (set in [BreezyClient.getWeatherJson]); values in
 * any other unit are dropped rather than drawn wrong.
 */
object BreezyWeatherParser {
    private const val HOUR = 3_600_000L

    fun parse(
        json: String,
        locationName: String,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
    ): DialData {
        val root = JSONObject(json)
        val current = root.optJSONObject("current")
        val nextHour = startOfNextHour(nowMillis, zone)
        val thisHour = nextHour - HOUR

        val hourly = root.optJSONArray("hourly")
        val entries = buildList {
            if (hourly != null) for (i in 0 until hourly.length()) hourly.optJSONObject(i)?.let(::add)
        }.filter { it.has("date") }.sortedBy { it.getLong("date") }

        val slots = entries
            // Current hour first, so the slot the hour hand is at (or just leaving) is "now" and the other
            // 11 follow clockwise. Each of the 12 clock positions gets exactly one slot.
            .filter { it.getLong("date") in thisHour until thisHour + 12 * HOUR }
            .map { h ->
                val date = h.getLong("date")
                HourSlot(
                    clockHour = Calendar.getInstance(zone).apply { timeInMillis = date }.get(Calendar.HOUR_OF_DAY),
                    condition = conditionOf(h.optString("weatherCode")),
                    isDaylight = h.optBoolean("isDaylight", true),
                    tempC = unitValue(h.optJSONObject("temperature")?.optJSONObject("temperature"), "c"),
                )
            }

        val pressure = entries
            .filter { it.getLong("date") in thisHour..nowMillis + 24 * HOUR }
            .mapNotNull { h ->
                unitValue(h.optJSONObject("pressure"), "hpa")?.let { PressurePoint(h.getLong("date"), it) }
            }

        val byDate = entries.associateBy { it.getLong("date") }
        val pastPrecip = (23 downTo 0).map { back ->
            val t = thisHour - back * HOUR
            PrecipHour(t, unitValue(byDate[t]?.optJSONObject("precipitation")?.optJSONObject("total"), "mm"))
        }

        val nowHourly = entries.firstOrNull { it.getLong("date") == thisHour }

        return DialData(
            locationName = locationName,
            nowMillis = nowMillis,
            refreshTimeMillis = root.optLong("refreshTime", 0L).takeIf { it > 0 },
            nowTempC = unitValue(current?.optJSONObject("temperature")?.optJSONObject("temperature"), "c"),
            nowCondition = conditionOf(current?.optString("weatherCode").orEmpty()),
            nowText = current?.optString("weatherText")?.takeIf { it.isNotBlank() },
            nowIsDaylight = nowHourly?.optBoolean("isDaylight", true) ?: true,
            nowPressureHpa = unitValue(current?.optJSONObject("pressure"), "hpa"),
            ringStartHour = Calendar.getInstance(zone).apply { timeInMillis = thisHour }.get(Calendar.HOUR_OF_DAY),
            slots = slots,
            pressure = pressure,
            pastPrecip = pastPrecip,
        )
    }

    /** BreezyUnit -> value, only when the unit is the one we asked for. */
    private fun unitValue(unit: JSONObject?, expected: String): Double? {
        if (unit == null || unit.isNull("value")) return null
        if (!unit.optString("unit").equals(expected, ignoreCase = true)) return null
        return unit.optDouble("value").takeUnless { it.isNaN() }
    }

    private fun startOfNextHour(now: Long, zone: TimeZone): Long = Calendar.getInstance(zone).apply {
        timeInMillis = now
        set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.HOUR_OF_DAY, 1)
    }.timeInMillis

    /** Breezy WeatherCode ids (lowercase) to our enum. Unknown ids degrade to UNKNOWN. */
    private fun conditionOf(code: String): Condition = when (code.lowercase()) {
        "clear" -> Condition.CLEAR
        "partly_cloudy" -> Condition.PARTLY_CLOUDY
        "cloudy" -> Condition.CLOUDY
        "fog" -> Condition.FOG
        "haze" -> Condition.HAZE
        "rain" -> Condition.RAIN
        "snow" -> Condition.SNOW
        "sleet" -> Condition.SLEET
        "hail" -> Condition.HAIL
        "thunder", "thunderstorm" -> Condition.THUNDER
        "wind" -> Condition.WIND
        else -> Condition.UNKNOWN
    }
}
