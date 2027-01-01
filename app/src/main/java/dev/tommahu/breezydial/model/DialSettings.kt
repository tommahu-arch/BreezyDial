package dev.tommahu.breezydial.model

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
