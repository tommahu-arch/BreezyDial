package dev.tommahu.breezydial.data

import android.content.Context
import dev.tommahu.breezydial.model.Backdrop
import dev.tommahu.breezydial.model.DialSettings
import dev.tommahu.breezydial.model.HandOptions

/** Settings in private app storage (SharedPreferences): no extra dependency, not backed up. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun get(): DialSettings {
        val d = HandOptions()
        val d0 = DialSettings()
        return DialSettings(
            themeId = prefs.getString("theme", null) ?: DialSettings().themeId,
            showNumerals = prefs.getBoolean("numerals", false),
            showTicks = prefs.getBoolean("ticks", false),
            sparkColor = if (prefs.contains("spark_color")) prefs.getInt("spark_color", 0) else null,
            iconSetId = prefs.getString("icon_set", null) ?: d0.iconSetId,
            backdrop = Backdrop.fromJson(prefs.getString("backdrop", null)),
            showPressureCurve = prefs.getBoolean("pressure_curve", true),
            showPrecip = prefs.getBoolean("precip", false),
            precipColor = prefs.getInt("precip_color", d0.precipColor),
            labelColor = if (prefs.contains("label_color")) prefs.getInt("label_color", 0) else null,
            hands = HandOptions(
                style = prefs.getString("hand_style", null) ?: d.style,
                outlineDp = prefs.getFloat("hand_outline_dp", d.outlineDp),
                outlineColor = prefs.getInt("hand_outline_color", d.outlineColor),
                hourColor = prefs.getInt("hand_hour_color", d.hourColor),
                minuteColor = prefs.getInt("hand_minute_color", d.minuteColor),
                secondColor = prefs.getInt("hand_second_color", d.secondColor),
                showSecond = prefs.getBoolean("hand_second", d.showSecond),
            ),
        )
    }

    fun set(s: DialSettings) {
        prefs.edit()
            .putString("theme", s.themeId).putBoolean("numerals", s.showNumerals).putBoolean("ticks", s.showTicks)
            .apply { if (s.sparkColor != null) putInt("spark_color", s.sparkColor) else remove("spark_color") }
            .putString("icon_set", s.iconSetId)
            .putBoolean("pressure_curve", s.showPressureCurve).putBoolean("precip", s.showPrecip)
            .putInt("precip_color", s.precipColor)
            .apply { if (s.labelColor != null) putInt("label_color", s.labelColor) else remove("label_color") }
            .apply { if (s.backdrop != null) putString("backdrop", s.backdrop.toJson()) else remove("backdrop") }
            .putString("hand_style", s.hands.style)
            .putFloat("hand_outline_dp", s.hands.outlineDp)
            .putInt("hand_outline_color", s.hands.outlineColor)
            .putInt("hand_hour_color", s.hands.hourColor)
            .putInt("hand_minute_color", s.hands.minuteColor)
            .putInt("hand_second_color", s.hands.secondColor)
            .putBoolean("hand_second", s.hands.showSecond)
            .apply()
    }
}
