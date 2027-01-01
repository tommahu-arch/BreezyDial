package dev.tommahu.breezydial.widget

import android.content.Context

/**
 * A chosen Breezy location. Breezy says ids may change between queries, so coordinates, the
 * current-position flag and the name are kept to find the location again.
 */
data class WidgetLocation(
    val id: String,
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isCurrentPosition: Boolean = false,
)

/** Per-widget settings in private app storage (not backed up). */
class WidgetPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun get(widgetId: Int): WidgetLocation? {
        val id = prefs.getString("loc_$widgetId", null) ?: return null
        return WidgetLocation(
            id = id,
            name = prefs.getString("name_$widgetId", "").orEmpty(),
            latitude = prefs.getString("lat_$widgetId", null)?.toDoubleOrNull(),
            longitude = prefs.getString("lon_$widgetId", null)?.toDoubleOrNull(),
            isCurrentPosition = prefs.getBoolean("cur_$widgetId", false),
        )
    }

    fun set(widgetId: Int, l: WidgetLocation) {
        prefs.edit()
            .putString("loc_$widgetId", l.id)
            .putString("name_$widgetId", l.name)
            .putString("lat_$widgetId", l.latitude?.toString())
            .putString("lon_$widgetId", l.longitude?.toString())
            .putBoolean("cur_$widgetId", l.isCurrentPosition)
            .apply()
    }

    /** True once a dial has been drawn, so a transient failure can keep showing it. */
    fun hasRendered(widgetId: Int) = prefs.getBoolean("ok_$widgetId", false)
    fun setRendered(widgetId: Int, value: Boolean) = prefs.edit().putBoolean("ok_$widgetId", value).apply()

    fun remove(widgetId: Int) {
        prefs.edit().remove("loc_$widgetId").remove("name_$widgetId").remove("lat_$widgetId")
            .remove("lon_$widgetId").remove("cur_$widgetId").remove("ok_$widgetId").apply()
    }
}
