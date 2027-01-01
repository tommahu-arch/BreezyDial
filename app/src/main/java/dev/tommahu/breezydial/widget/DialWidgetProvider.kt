package dev.tommahu.breezydial.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlin.concurrent.thread

class DialWidgetProvider : AppWidgetProvider() {

    /** The location title was tapped: show the next of Breezy's locations. */
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_NEXT_LOCATION) return super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(context)
        // The receiver is exported (the system must reach it), so only act for widgets that really are ours.
        if (id !in manager.getAppWidgetIds(ComponentName(context, DialWidgetProvider::class.java))) return
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                LocationCycler.next(app, id)
                WidgetUpdater.update(app, manager, id)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onEnabled(context: Context) = RefreshScheduler.start(context)

    override fun onDisabled(context: Context) = RefreshScheduler.stop(context)

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        RefreshScheduler.start(context) // idempotent; re-arms after an app update or reboot
        refresh(context, manager, appWidgetIds, fromCache = false)
    }

    /** Fired when the user resizes the widget: redraw at the new size. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        refresh(context, manager, intArrayOf(appWidgetId), fromCache = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = WidgetPrefs(context)
        appWidgetIds.forEach { prefs.remove(it); WidgetUpdater.forget(it) }
    }

    companion object {
        const val ACTION_NEXT_LOCATION = "dev.tommahu.breezydial.NEXT_LOCATION"
    }

    /** Receivers have ~10 s and run on the main thread; goAsync + a worker thread keeps IPC and drawing off it. */
    private fun refresh(context: Context, manager: AppWidgetManager, ids: IntArray, fromCache: Boolean) {
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                ids.forEach { WidgetUpdater.update(app, manager, it, allowCache = fromCache) }
            } finally {
                pending.finish()
            }
        }
    }
}
