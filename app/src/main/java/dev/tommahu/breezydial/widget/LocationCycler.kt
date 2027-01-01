package dev.tommahu.breezydial.widget

import android.content.Context
import dev.tommahu.breezydial.data.breezy.BreezyClient
import dev.tommahu.breezydial.data.breezy.BreezyResult

/** Moves a widget on to the next of Breezy's locations, in Breezy's order, and back to the first after the last. */
object LocationCycler {
    /** Blocking (queries Breezy): call off the main thread. Returns true if the widget's location changed. */
    fun next(context: Context, widgetId: Int): Boolean {
        val prefs = WidgetPrefs(context)
        val client = BreezyClient(context)
        val all = (client.getLocations(limit = 100) as? BreezyResult.Ok)?.value ?: return false
        if (all.size < 2) return false
        val saved = prefs.get(widgetId)
        // Breezy says ids can change between queries, so fall back to coordinates and name to find where we are.
        val here = saved?.let { s ->
            all.indexOfFirst { it.id == s.id }.takeIf { it >= 0 }
                ?: client.findMatching(s.isCurrentPosition, s.latitude, s.longitude, s.name)?.let { m -> all.indexOfFirst { it.id == m.id } }
        } ?: -1
        val target = all[(here + 1) % all.size]
        prefs.set(widgetId, WidgetLocation(target.id, target.name, target.latitude, target.longitude, target.isCurrentPosition))
        // If the new location cannot be loaded, show that instead of the previous location's dial under the new name.
        prefs.setRendered(widgetId, false)
        return true
    }
}
