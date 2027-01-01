package dev.tommahu.breezydial.render

import dev.tommahu.breezydial.model.Backdrop
import dev.tommahu.breezydial.model.Border
import dev.tommahu.breezydial.model.DEFAULT_PRECIP_COLOR
import dev.tommahu.breezydial.model.DialSettings
import dev.tommahu.breezydial.model.Layer
import dev.tommahu.breezydial.model.PatternStyle
import dev.tommahu.breezydial.model.WeatherRing

/** Three shades of one material, used by faceted icons (shadow side, base, lit side). Flat icons use [mid]. */
data class Tone(val shadow: Int, val mid: Int, val light: Int) {
    companion object {
        fun flat(color: Int) = Tone(color, color, color)
    }
}

/** POLYGON = FACETED plus its own shapes: two-sphere clouds, faceted drops, star flakes, hexagonal hail, soft mesh behind fog/haze/wind. */
enum class IconStyle { FLAT, FACETED, POLYGON }

/** Classic = fixed vector drawables; Modern = bitmaps drawn at run time from the hand settings. */
enum class HandSet { CLASSIC, MODERN }

data class IconPalette(
    val sun: Tone,
    val sunHaze: Tone,
    val moon: Tone,
    val cloudLight: Tone,
    val cloudDark: Tone,
    val cloudStorm: Tone,
    val bolt: Tone,
    val rain: Int,
    val snow: Int,
)

/** The weather icons: how they are drawn, their colours and size. Independent of the backdrop. */
data class IconSet(
    val id: String,
    val name: String,
    val style: IconStyle,
    val palette: IconPalette,
    /** 1 = original icon size; above 1 the icons are drawn larger. */
    val scale: Float = 1f,
    /** Colour of a soft contact shadow under each icon; 0 = none. */
    val shadow: Int = 0,
)

/** A preset: a backdrop, an icon set and the default hands. Settings can override each part. */
data class DialTheme(
    val id: String,
    val name: String,
    val backdrop: Backdrop,
    val iconSetId: String,
    /** The theme's default hands; Settings can override them. */
    val hands: HandSet = HandSet.CLASSIC,
)

/** Optional rim decorations (Settings). [sparkColor]: user override for the pressure graph; null = the backdrop's own. */
data class DialOptions(
    val showNumerals: Boolean = false,
    val showTicks: Boolean = false,
    val sparkColor: Int? = null,
    val showPressureCurve: Boolean = true,
    val showPrecip: Boolean = false,
    val precipColor: Int = DEFAULT_PRECIP_COLOR,
)

object IconSets {
    private val lowPolyPalette = IconPalette(
        sun = Tone(0xFFB5620A.toInt(), 0xFFE08F10.toInt(), 0xFFFFD84A.toInt()),
        sunHaze = Tone(0xFFA87424.toInt(), 0xFFDDA13A.toInt(), 0xFFF6D488.toInt()),
        moon = Tone(0xFF3E4058.toInt(), 0xFF8590BE.toInt(), 0xFFD2DAFA.toInt()),
        cloudLight = Tone(0xFF8E94A0.toInt(), 0xFFDAD9DA.toInt(), 0xFFFFFFFF.toInt()),
        cloudDark = Tone(0xFF7E8490.toInt(), 0xFFC6C5C8.toInt(), 0xFFF2F1F0.toInt()),
        cloudStorm = Tone(0xFF6E6978.toInt(), 0xFFA3A0AD.toInt(), 0xFFD6D3DD.toInt()),
        bolt = Tone(0xFFC8920A.toInt(), 0xFFF0C21E.toInt(), 0xFFFFEF8A.toInt()),
        rain = 0xFFE2DED9.toInt(),
        snow = 0xFFF7F5F2.toInt(),
    )

    val CLAUDE = IconSet(
        id = "claude", name = "Claude (flat)", style = IconStyle.FLAT,
        palette = IconPalette(
            sun = Tone.flat(0xFFFFC83D.toInt()),
            sunHaze = Tone.flat(0xFFE2B563.toInt()),
            moon = Tone.flat(0xFFE9E4C8.toInt()),
            cloudLight = Tone.flat(0xFFE3E9F1.toInt()),
            cloudDark = Tone.flat(0xFFB4BFCE.toInt()),
            cloudStorm = Tone.flat(0xFF8E9AAE.toInt()),
            bolt = Tone.flat(0xFFFFD43B.toInt()),
            rain = 0xFF62B8FF.toInt(),
            snow = 0xFFFFFFFF.toInt(),
        ),
    )
    val LOW_POLY = IconSet("lowpoly", "Low-poly", IconStyle.FACETED, lowPolyPalette, scale = 1.2f, shadow = 0x4D08201A)
    val POLYGON = IconSet("polygon", "Polygon", IconStyle.POLYGON, lowPolyPalette, scale = 1.2f, shadow = 0x4D08201A)

    val all = listOf(CLAUDE, LOW_POLY, POLYGON)

    fun byId(id: String?): IconSet = all.firstOrNull { it.id == id } ?: CLAUDE
}

object DialThemes {
    /** The original design: dark navy face, blue day wedges, flat icons. */
    val CLAUDE = DialTheme(
        id = "claude",
        name = "Claude",
        backdrop = Backdrop(
            background = Layer(fill = 0xF0151A26.toInt()),
            marks = Layer(),
            weather = WeatherRing(
                layer = Layer(fill = 0xFF35567F.toInt()),
                sliced = true, gapDeg = 2.4f,
                nightTint = 0xFF171B30.toInt(), ghost = 0x22FFFFFF,
            ),
            centre = Layer(fill = 0xFF0E121B.toInt(), border = Border(0.012f, 0xFF3A4458.toInt())),
            text = 0xFFFFFFFF.toInt(), textNight = 0xFFC3CBE6.toInt(), textDim = 0xFFAAB3C5.toInt(),
            bezel = 0xFFB8C0D4.toInt(), spark = 0xFF7BD88F.toInt(),
        ),
        iconSetId = "claude",
    )

    /**
     * Teal-and-mint backdrop with a faceted pattern. Colours were estimated by eye from a reference picture.
     * No fill behind the day icons: they sit on the face. Night gets a translucent dark tint.
     */
    val LOW_POLY = DialTheme(
        id = "lowpoly",
        name = "Low-poly",
        backdrop = Backdrop(
            background = Layer(fill = 0xF02C5F50.toInt(), pattern = true),
            marks = Layer(),
            weather = WeatherRing(
                layer = Layer(fill = 0),
                sliced = true, gapDeg = 2.4f,
                separatorWidth = 0.008f, separatorColor = 0x59B4D8CD,
                nightTint = 0x73102536, ghost = 0x14FFFFFF,
            ),
            centre = Layer(fill = 0xFF214B40.toInt(), border = Border(0.012f, 0xFF9DC9BC.toInt())),
            pattern = PatternStyle(0.5f, 9),
            text = 0xFFF7F5F2.toInt(), textNight = 0xFFD2DAF4.toInt(), textDim = 0xFFB4D8CD.toInt(),
            bezel = 0xFF9DC9BC.toInt(), spark = 0xFFF3C830.toInt(),
        ),
        iconSetId = "lowpoly",
    )

    /** Same layout as Low-poly with a lighter green face, a borderless centre and the Polygon icon set. */
    val POLYGON = DialTheme(
        id = "polygon",
        name = "Polygon",
        backdrop = LOW_POLY.backdrop.copy(
            background = Layer(fill = 0xF06BA57E.toInt(), pattern = true),
            centre = Layer(fill = 0xFF214B40.toInt()),
            spark = 0xFFDFC187.toInt(),
        ),
        iconSetId = "polygon",
        hands = HandSet.MODERN,
    )

    /**
     * The Claude colours with no background or day wedges, so the wallpaper shows through; only the night wedges
     * and the centre disc are solid. Polygon icons.
     */
    val GLASS = DialTheme(
        id = "glass",
        name = "Glass",
        backdrop = CLAUDE.backdrop.copy(
            background = Layer(fill = 0x00151A26),
            weather = CLAUDE.backdrop.weather.copy(layer = Layer(fill = 0x0035567F)),
        ),
        iconSetId = "polygon",
    )

    /** Glass with the slate centre of the Dematerialis palette, no centre border and a green pressure curve. */
    val DEMATERIALIS = DialTheme(
        id = "dematerialis",
        name = "Dematerialis",
        backdrop = GLASS.backdrop.copy(
            centre = Layer(fill = 0xFF424F52.toInt(), border = Border(0f, 0xFF081218.toInt())),
            spark = 0xFF6BA57E.toInt(),
        ),
        iconSetId = "polygon",
    )

    val all = listOf(CLAUDE, LOW_POLY, POLYGON, GLASS, DEMATERIALIS)

    fun byId(id: String?): DialTheme = all.firstOrNull { it.id == id } ?: CLAUDE
}

/** The hands to show: the user's choice, or the theme's own when the setting is "auto". */
fun resolveHands(style: String, theme: DialTheme): HandSet = when (style) {
    "classic" -> HandSet.CLASSIC
    "modern" -> HandSet.MODERN
    else -> theme.hands
}

/** A renderer for the user's settings: the theme's backdrop and icon set unless Settings overrides them. */
fun rendererFor(s: DialSettings): DialRenderer {
    val theme = DialThemes.byId(s.themeId)
    val iconSet = IconSets.byId(if (s.iconSetId == "auto") theme.iconSetId else s.iconSetId)
    return DialRenderer(theme, DialOptions(s.showNumerals, s.showTicks, s.sparkColor, s.showPressureCurve, s.showPrecip, s.precipColor), s.backdrop ?: theme.backdrop, iconSet)
}
