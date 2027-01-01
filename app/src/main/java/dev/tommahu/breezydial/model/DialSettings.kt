package dev.tommahu.breezydial.model

const val DEFAULT_PRECIP_COLOR = 0xFF668BA6.toInt()

/**
 * User settings, global to all widgets. [themeId] names a preset in render/DialThemes (a backdrop, an icon set and
 * hands). [iconSetId] ("auto" = the theme's) and [backdrop] (null = the theme's) override its parts.
 */
data class DialSettings(
    val themeId: String = "claude",
    val showNumerals: Boolean = false,
    val showTicks: Boolean = false,
    val hands: HandOptions = HandOptions(),
    /** Pressure graph colour; null = the backdrop's own. */
    val sparkColor: Int? = null,
    val iconSetId: String = "auto",
    val backdrop: Backdrop? = null,
    val showPressureCurve: Boolean = true,
    /** Precipitation in the centre disc: hourly columns for the last 12 hours and the total of the last 24. */
    val showPrecip: Boolean = false,
    val precipColor: Int = DEFAULT_PRECIP_COLOR,
    /** Location name and "updated" line of the widget; null = white. */
    val labelColor: Int? = null,
)

/**
 * Clock hands, independent of the theme. [style] is "auto" (the theme's own choice), "classic" or "modern".
 * The outline, colours and second hand only apply to the modern hands, which are drawn at run time.
 */
data class HandOptions(
    val style: String = "auto",
    /** Outline width in dp; 0 = no outline. */
    val outlineDp: Float = 1f,
    val outlineColor: Int = 0xFF081218.toInt(),
    val hourColor: Int = 0xFFE9F1F2.toInt(),
    val minuteColor: Int = 0xFFE9F1F2.toInt(),
    val secondColor: Int = 0xFFDFC187.toInt(),
    /** Off by default: a second hand makes the launcher redraw the clock every second. */
    val showSecond: Boolean = false,
)
