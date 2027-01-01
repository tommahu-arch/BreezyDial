package dev.tommahu.breezydial.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.format.DateFormat
import android.util.Log
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import dev.tommahu.breezydial.R
import dev.tommahu.breezydial.data.breezy.BreezyClient
import dev.tommahu.breezydial.data.breezy.BreezyContract
import dev.tommahu.breezydial.data.breezy.BreezyResult
import dev.tommahu.breezydial.data.breezy.BreezyWeatherParser
import dev.tommahu.breezydial.model.DialData
import dev.tommahu.breezydial.data.SettingsStore
import dev.tommahu.breezydial.render.DialOptions
import dev.tommahu.breezydial.render.DialRenderer
import dev.tommahu.breezydial.render.rendererFor
import android.graphics.drawable.Icon
import dev.tommahu.breezydial.model.HandOptions
import dev.tommahu.breezydial.render.DialTheme
import dev.tommahu.breezydial.render.HandKind
import dev.tommahu.breezydial.render.HandRenderer
import dev.tommahu.breezydial.render.HandSet
import dev.tommahu.breezydial.render.resolveHands
import dev.tommahu.breezydial.ui.SetupActivity
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Builds the RemoteViews for widgets. Blocking (provider IPC, JSON, drawing): call off the main thread.
 *
 * Sizing: the launcher reports the sizes a widget can have (one per orientation on a rotating tablet).
 * With two or more, a responsive RemoteViews carries one view per size and the launcher switches between
 * them on rotation without waking this process. Each size gets its own square dial box, bitmap and hands.
 */
object WidgetUpdater {
    private const val TAG = "BreezyDial"
    private const val DEFAULT_DP = 250
    private const val MAX_SIZES = 4
    /** Breezy normally refreshes every 1 to 3 hours; flag data older than this. */
    private const val STALE_AFTER_MS = 4 * 3_600_000L
    private const val STALE_COLOR = 0xFFFFC107.toInt()
    private const val NORMAL_COLOR = 0xE6FFFFFF.toInt()
    /** Height of the location and "updated" rows plus padding, in dp. */
    private const val TEXT_ROWS_DP = 56
    /** All dial bitmaps of one widget together, as a share of one screen's ARGB pixels. RemoteViews caps a
     *  widget's bitmaps at roughly 1.5 screens in total, so stay well under that. */
    private const val SCREEN_BUDGET = 0.4
    /** While a resize is dragged the launcher fires many option changes: reuse data this fresh. */
    private const val CACHE_MS = 60_000L

    private sealed interface State {
        data class Dial(val data: DialData) : State
        data class Status(val message: Int, val name: String?) : State
        /** Transient failure with a good dial already on screen: leave it. */
        data object Keep : State
    }

    private class Cached(val state: State.Dial, val at: Long)

    private val lock = Any()
    private val cache = ConcurrentHashMap<Int, Cached>()

    /** Redraws every placed widget. Blocking: call off the main thread. */
    fun updateAll(context: Context, allowCache: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, DialWidgetProvider::class.java))
        val t0 = System.currentTimeMillis()
        ids.forEach { update(context, manager, it, allowCache) }
        Log.i(TAG, "updateAll: ${ids.size} widget(s) in ${System.currentTimeMillis() - t0} ms")
    }

    /** [allowCache]: for size changes only, where the data has not changed. */
    fun update(context: Context, manager: AppWidgetManager, widgetId: Int, allowCache: Boolean = false) = synchronized(lock) {
        val prefs = WidgetPrefs(context)
        val cached = cache[widgetId]?.takeIf { allowCache && System.currentTimeMillis() - it.at < CACHE_MS }
        val state = cached?.state ?: loadState(context, prefs, widgetId)
        Log.i(TAG, "widget $widgetId: ${state::class.simpleName}${if (cached != null) " (cached)" else ""}")
        if (state is State.Keep) return@synchronized
        if (state is State.Dial) {
            cache[widgetId] = Cached(state, System.currentTimeMillis())
            prefs.setRendered(widgetId, true)
        } else {
            cache.remove(widgetId)
        }

        val settings = SettingsStore(context).get()
        val renderer = rendererFor(settings)
        val sizes = widgetSizes(manager, widgetId)
        val dm = context.resources.displayMetrics
        val totalPx = sqrt(dm.widthPixels.toDouble() * dm.heightPixels * SCREEN_BUDGET / sizes.size).toInt()
        fun build(size: SizeF): RemoteViews {
            val sideDp = min(size.width - 8f, size.height - TEXT_ROWS_DP).roundToInt().coerceAtLeast(120)
            val px = min((sideDp * dm.density).roundToInt(), totalPx).coerceAtLeast(200)
            return buildViews(context, widgetId, state, sideDp, px, renderer, settings.hands, settings.labelColor)
        }
        val views = if (sizes.size >= 2) RemoteViews(sizes.associateWith(::build)) else build(sizes.first())
        manager.updateAppWidget(widgetId, views)
    }

    fun forget(widgetId: Int) {
        cache.remove(widgetId)
    }

    /** Distinct sizes this widget can take, largest first (at most [MAX_SIZES]); never empty. */
    private fun widgetSizes(manager: AppWidgetManager, widgetId: Int): List<SizeF> {
        val o = manager.getAppWidgetOptions(widgetId)
        val reported = o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java).orEmpty()
        val fallback = run {
            fun opt(key: String) = o.getInt(key, 0).takeIf { it > 0 }?.toFloat()
            val minW = opt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val maxW = opt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            val minH = opt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val maxH = opt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            if (minW != null && maxH != null && maxW != null && minH != null) listOf(SizeF(minW, maxH), SizeF(maxW, minH))
            else listOf(SizeF(DEFAULT_DP.toFloat(), DEFAULT_DP.toFloat()))
        }
        return (reported.ifEmpty { fallback })
            .map { SizeF(it.width.roundToInt().toFloat(), it.height.roundToInt().toFloat()) }
            .distinct()
            .sortedByDescending { it.width * it.height }
            .take(MAX_SIZES)
    }

    private fun loadState(context: Context, prefs: WidgetPrefs, widgetId: Int): State {
        val location = prefs.get(widgetId) ?: return State.Status(R.string.widget_not_configured, null)
        val hasGoodDial = prefs.hasRendered(widgetId)
        return when (val r = fetch(context, prefs, widgetId, location)) {
            is BreezyResult.Ok -> try {
                State.Dial(BreezyWeatherParser.parse(r.value, location.name))
            } catch (e: Exception) {
                if (hasGoodDial) State.Keep else State.Status(R.string.widget_failed, location.name)
            }
            BreezyResult.NotInstalled -> State.Status(R.string.widget_not_installed, location.name)
            BreezyResult.PermissionDenied -> State.Status(R.string.widget_permission, location.name)
            BreezyResult.SharingDisabled -> State.Status(R.string.widget_sharing_disabled, location.name)
            BreezyResult.UnknownLocation -> State.Status(R.string.widget_unknown_location, location.name)
            is BreezyResult.IncompatibleVersion -> State.Status(R.string.widget_incompatible, location.name)
            // A hiccup (provider busy, process restarting) should not blank a good dial.
            is BreezyResult.Failed -> if (hasGoodDial) State.Keep else State.Status(R.string.widget_failed, location.name)
        }
    }

    private fun buildViews(context: Context, widgetId: Int, state: State, sideDp: Int, px: Int, renderer: DialRenderer, hands: HandOptions, labelColor: Int?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_dial)
        // Exact square for the dial box so the text rows hug it and the hands share its size.
        views.setViewLayoutWidth(R.id.widget_dial_box, sideDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_dial_box, sideDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        when (state) {
            is State.Dial -> showDial(context, views, state.data, sideDp, px, renderer, hands, labelColor ?: NORMAL_COLOR)
            is State.Status -> showStatus(context, views, state.name, state.message)
            State.Keep -> Unit
        }
        views.setTextColor(R.id.widget_location, labelColor ?: Color.WHITE)
        // The location title steps through Breezy's locations.
        views.setOnClickPendingIntent(R.id.widget_location, nextLocation(context, widgetId))
        return views
    }

    /** Size classes of the hand drawables (dp), ascending; ids match layout/widget_dial.xml. */
    private val CLOCKS = listOf(
        160 to R.id.widget_clock_160, 240 to R.id.widget_clock_240, 360 to R.id.widget_clock_360,
        540 to R.id.widget_clock_540, 800 to R.id.widget_clock_800, 1200 to R.id.widget_clock_1200,
    )


    /** Shows the smallest classic clock at least as big as [sideDp] (the biggest if none is); 0 hides them all. */
    private fun setClassicClock(views: RemoteViews, sideDp: Int) {
        val chosen = if (sideDp <= 0) null else (CLOCKS.firstOrNull { it.first >= sideDp } ?: CLOCKS.last())
        CLOCKS.forEach { views.setViewVisibility(it.second, if (it == chosen) View.VISIBLE else View.GONE) }
    }

    /**
     * Modern hands: drawn here as bitmaps the size of the dial box and handed to the clock as Icons. AnalogClock never
     * scales up, so they must be the box's real pixel size. The clock without a second hand is used unless it is on.
     */
    private fun setModernClock(views: RemoteViews, sideDp: Int, hands: HandOptions, density: Float) {
        val plain = R.id.widget_mclock
        val withSecond = R.id.widget_mclock_s
        val use = if (hands.showSecond) withSecond else plain
        views.setViewVisibility(plain, if (use == plain) View.VISIBLE else View.GONE)
        views.setViewVisibility(withSecond, if (use == withSecond) View.VISIBLE else View.GONE)
        val sidePx = (sideDp * density).roundToInt().coerceAtLeast(64)
        views.setIcon(use, "setDial", Icon.createWithBitmap(HandRenderer.blankDial()))
        views.setIcon(use, "setHourHand", Icon.createWithBitmap(HandRenderer.render(HandKind.HOUR, sidePx, hands, density)))
        views.setIcon(use, "setMinuteHand", Icon.createWithBitmap(HandRenderer.render(HandKind.MINUTE, sidePx, hands, density)))
        if (hands.showSecond) {
            views.setIcon(use, "setSecondHand", Icon.createWithBitmap(HandRenderer.render(HandKind.SECOND, sidePx, hands, density)))
        }
    }

    private fun hideModernClocks(views: RemoteViews) {
        views.setViewVisibility(R.id.widget_mclock, View.GONE)
        views.setViewVisibility(R.id.widget_mclock_s, View.GONE)
    }

    private fun setClock(context: Context, views: RemoteViews, sideDp: Int, theme: DialTheme, hands: HandOptions) {
        if (sideDp > 0 && resolveHands(hands.style, theme) == HandSet.MODERN) {
            setClassicClock(views, 0)
            setModernClock(views, sideDp, hands, context.resources.displayMetrics.density)
        } else {
            hideModernClocks(views)
            setClassicClock(views, sideDp)
        }
    }

    /** Weather JSON for the saved location; re-matches it once if Breezy no longer knows the id. */
    private fun fetch(context: Context, prefs: WidgetPrefs, widgetId: Int, saved: WidgetLocation): BreezyResult<String> {
        val client = BreezyClient(context)
        val first = client.getWeatherJson(saved.id)
        if (first !is BreezyResult.UnknownLocation) return first
        val match = client.findMatching(saved.isCurrentPosition, saved.latitude, saved.longitude, saved.name) ?: return first
        prefs.set(widgetId, saved.copy(id = match.id, latitude = match.latitude, longitude = match.longitude))
        return client.getWeatherJson(match.id)
    }

    private fun showDial(context: Context, views: RemoteViews, data: DialData, sideDp: Int, px: Int, renderer: DialRenderer, hands: HandOptions, labelColor: Int) {
        views.setViewVisibility(R.id.widget_status, View.GONE)
        views.setViewVisibility(R.id.widget_dial, View.VISIBLE)
        setClock(context, views, sideDp, renderer.theme, hands)
        views.setImageViewBitmap(R.id.widget_dial, renderer.render(px, data))
        views.setTextViewText(R.id.widget_location, data.locationName)
        val refreshed = data.refreshTimeMillis
        val time = refreshed?.let { DateFormat.getTimeFormat(context).format(Date(it)) } ?: "--:--"
        val stale = refreshed == null || System.currentTimeMillis() - refreshed > STALE_AFTER_MS
        views.setTextViewText(
            R.id.widget_updated,
            context.getString(if (stale) R.string.widget_updated_stale else R.string.widget_updated, time),
        )
        views.setTextColor(R.id.widget_updated, if (stale) STALE_COLOR else labelColor)
        views.setOnClickPendingIntent(R.id.widget_root, openBreezy(context))
    }

    private fun showStatus(context: Context, views: RemoteViews, name: String?, message: Int) {
        views.setViewVisibility(R.id.widget_dial, View.GONE)
        setClassicClock(views, 0)
        hideModernClocks(views)
        views.setViewVisibility(R.id.widget_status, View.VISIBLE)
        views.setTextViewText(R.id.widget_status, context.getString(message))
        views.setTextViewText(R.id.widget_location, name.orEmpty())
        views.setTextViewText(R.id.widget_updated, "")
        views.setOnClickPendingIntent(R.id.widget_root, openSetup(context))
    }

    /** Tap on the dial opens Breezy; if its launch intent is missing, fall back to our setup screen. */
    private fun openBreezy(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(BreezyContract.PACKAGE)
            ?: return openSetup(context)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun nextLocation(context: Context, widgetId: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, widgetId,
            Intent(context, DialWidgetProvider::class.java).setAction(DialWidgetProvider.ACTION_NEXT_LOCATION)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openSetup(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 1, Intent(context, SetupActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
