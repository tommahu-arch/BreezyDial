package dev.tommahu.breezydial.model

/** App-owned weather condition. Breezy's weatherCode strings are mapped to this in data/breezy. */
enum class Condition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, HAZE, RAIN, SNOW, SLEET, HAIL, THUNDER, WIND, UNKNOWN }

/**
 * One outer-ring slot for the hour clockHour:00 to clockHour+1:00 (0..23, device time zone). The dial uses
 * clockHour % 12 and the wedge spans from that hour mark to the next, like the sector between two marks on a
 * watch, so the hour hand is inside the wedge of the current hour.
 */
data class HourSlot(
    val clockHour: Int,
    val condition: Condition,
    val isDaylight: Boolean,
    val tempC: Double?,
)

data class PressurePoint(val timeMillis: Long, val hpa: Double)

/** Precipitation total of the hour starting at [timeMillis]; [mm] is null when Breezy has no value for it. */
data class PrecipHour(val timeMillis: Long, val mm: Double?)

/** Everything the renderer needs. Temperatures in °C, pressure in hPa, precipitation in mm. */
data class DialData(
    val locationName: String,
    /** Time the data was generated for; the centre date is drawn from this. */
    val nowMillis: Long,
    /** When Breezy last refreshed its data, for "updated HH:mm". */
    val refreshTimeMillis: Long?,
    val nowTempC: Double?,
    val nowCondition: Condition,
    val nowText: String?,
    val nowIsDaylight: Boolean,
    val nowPressureHpa: Double?,
    /** Clock hour (0..23) of the first ring position, so missing hours can be drawn as placeholders. */
    val ringStartHour: Int,
    /** Up to 12 slots: the current hour and the 11 after it, one per clock position; may be fewer if Breezy has gaps. */
    val slots: List<HourSlot>,
    /** Hourly pressure for the next 24 h; may be empty or sparse. */
    val pressure: List<PressurePoint>,
    /** The 24 hours up to and including the current one, oldest first. */
    val pastPrecip: List<PrecipHour> = emptyList(),
)
