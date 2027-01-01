package dev.tommahu.breezydial.model

import org.json.JSONObject

/** Outline of a layer. [width] is a fraction of the dial radius (0 = none); [color] is ARGB, so its alpha is the opacity. */
data class Border(val width: Float = 0f, val color: Int = 0xFFFFFFFF.toInt())

/** One filled shape of the dial. [fill] is ARGB, alpha 0 = no fill. [pattern]: show the dial-wide pattern on it. */
data class Layer(val fill: Int = 0, val pattern: Boolean = false, val border: Border = Border())

/**
 * The weather ring. [sliced]: each hour is its own wedge, [gapDeg] apart; otherwise one continuous ring.
 * Separators are lines on the hour boundaries. [nightTint] (ARGB) is laid over the wedges of night hours.
 * [ghost] colours hours with no data.
 */
data class WeatherRing(
    val layer: Layer = Layer(),
    val sliced: Boolean = true,
    val gapDeg: Float = 2.4f,
    val separatorWidth: Float = 0f,
    val separatorColor: Int = 0,
    val nightTint: Int = 0,
    val ghost: Int = 0x22FFFFFF,
)

/** The dial-wide triangle pattern: [strength] 0..1 (how much lighter/darker the facets are), [cells] across the dial. */
data class PatternStyle(val strength: Float = 0.5f, val cells: Int = 9)

/**
 * Everything about the dial except the icons: a background disc under three rings (the mark ring with the numerals
 * and ticks, the weather ring, and the centre disc), one pattern shared by all of them, and the text colours.
 */
data class Backdrop(
    val background: Layer,
    val marks: Layer,
    val weather: WeatherRing,
    val centre: Layer,
    val pattern: PatternStyle = PatternStyle(),
    val text: Int,
    val textNight: Int,
    val textDim: Int,
    /** Hour numerals and tick marks. */
    val bezel: Int,
    /** Pressure graph. */
    val spark: Int,
) {
    fun toJson(): String = JSONObject().apply {
        put("background", layerJson(background)); put("marks", layerJson(marks)); put("centre", layerJson(centre))
        put("weather", JSONObject().apply {
            put("layer", layerJson(weather.layer)); put("sliced", weather.sliced); put("gapDeg", weather.gapDeg.toDouble())
            put("sepWidth", weather.separatorWidth.toDouble()); put("sepColor", weather.separatorColor)
            put("nightTint", weather.nightTint); put("ghost", weather.ghost)
        })
        put("pattern", JSONObject().put("strength", pattern.strength.toDouble()).put("cells", pattern.cells))
        put("text", text); put("textNight", textNight); put("textDim", textDim); put("bezel", bezel); put("spark", spark)
    }.toString()

    companion object {
        /** Null if [s] is missing or unreadable, so the caller falls back to the theme's backdrop. */
        fun fromJson(s: String?): Backdrop? = try {
            s?.let {
                val o = JSONObject(it)
                val w = o.getJSONObject("weather")
                val p = o.getJSONObject("pattern")
                Backdrop(
                    background = o.getJSONObject("background").layer(), marks = o.getJSONObject("marks").layer(),
                    weather = WeatherRing(
                        layer = w.getJSONObject("layer").layer(), sliced = w.getBoolean("sliced"),
                        gapDeg = w.getDouble("gapDeg").toFloat(), separatorWidth = w.getDouble("sepWidth").toFloat(),
                        separatorColor = w.getInt("sepColor"), nightTint = w.getInt("nightTint"), ghost = w.getInt("ghost"),
                    ),
                    centre = o.getJSONObject("centre").layer(),
                    pattern = PatternStyle(p.getDouble("strength").toFloat(), p.getInt("cells")),
                    text = o.getInt("text"), textNight = o.getInt("textNight"), textDim = o.getInt("textDim"),
                    bezel = o.getInt("bezel"), spark = o.getInt("spark"),
                )
            }
        } catch (e: Exception) {
            null
        }

        private fun layerJson(l: Layer) = JSONObject().put("fill", l.fill).put("pattern", l.pattern)
            .put("bw", l.border.width.toDouble()).put("bc", l.border.color)

        private fun JSONObject.layer() = Layer(getInt("fill"), getBoolean("pattern"), Border(getDouble("bw").toFloat(), getInt("bc")))
    }
}
