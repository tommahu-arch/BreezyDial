package dev.tommahu.breezydial.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingWorkPolicy
import dev.tommahu.breezydial.data.breezy.BreezyContract
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Immediate redraw on Breezy's update broadcast, clock/zone changes and after this app is updated
 * (the system resets widgets to their initial layout on update and does not always call onUpdate).
 * The receiver is exported (Breezy is another app), so any app can poke it. That is harmless by design:
 * the extras are ignored, nothing is trusted from the intent, and the only effect is re-reading Breezy's
 * data and redrawing, debounced.
 */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            BreezyContract.ACTION_UPDATE_NOTIFIER,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> Unit
            else -> return
        }
        Log.i("BreezyDial", "RefreshReceiver: ${intent.action}")
        val now = System.currentTimeMillis()
        val last = lastRun.get()
        // Breezy can send one broadcast per location in a burst.
        if (now - last < DEBOUNCE_MS || !lastRun.compareAndSet(last, now)) return

        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                WidgetUpdater.updateAll(app)
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) RefreshScheduler.start(app)
                if (intent.action != BreezyContract.ACTION_UPDATE_NOTIFIER && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) {
                    // The hour boundary moved: re-aim the hourly job.
                    RefreshScheduler.scheduleNextHour(app, ExistingWorkPolicy.REPLACE)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 3_000L
        val lastRun = AtomicLong(0)
    }
}
