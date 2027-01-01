package dev.tommahu.breezydial.widget

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.Worker
import androidx.work.WorkerParameters

class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Log.i("BreezyDial", "RefreshWorker: chain=${inputData.getBoolean(RefreshScheduler.KEY_CHAIN, false)}")
        WidgetUpdater.updateAll(applicationContext)
        // Only the hourly chain re-arms itself; the periodic fallback just refreshes.
        if (inputData.getBoolean(RefreshScheduler.KEY_CHAIN, false)) {
            RefreshScheduler.scheduleNextHour(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}
