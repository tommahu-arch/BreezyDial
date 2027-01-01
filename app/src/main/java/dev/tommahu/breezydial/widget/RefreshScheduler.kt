package dev.tommahu.breezydial.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * WorkManager is only the fallback. Primary triggers are Breezy's update broadcast and time changes
 * (see [RefreshReceiver]). The ring shifts every hour, so a one-time job re-arms itself for the next
 * hour boundary, and a 30-minute periodic job restarts that chain if it was ever lost.
 */
object RefreshScheduler {
    private const val PERIODIC = "dial-fallback"
    private const val HOURLY = "dial-hourly"
    const val KEY_CHAIN = "chain"

    /** Idempotent: safe to call from every onUpdate. */
    fun start(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).build(),
        )
        scheduleNextHour(context, ExistingWorkPolicy.KEEP)
    }

    fun stop(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(PERIODIC)
        wm.cancelUniqueWork(HOURLY)
    }

    /**
     * Arms the job for just after the next full hour. From inside the worker itself use
     * APPEND_OR_REPLACE (REPLACE would cancel the running job); from outside, REPLACE to re-aim after a
     * time or zone change; KEEP to only fill a gap.
     */
    fun scheduleNextHour(context: Context, policy: ExistingWorkPolicy) {
        val next = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 20); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val request = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setInitialDelay(next - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_CHAIN to true))
            .setConstraints(Constraints.NONE) // data is local (content provider): no network needed
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(HOURLY, policy, request)
    }
}
