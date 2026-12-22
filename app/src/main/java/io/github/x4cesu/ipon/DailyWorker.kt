package io.github.x4cesu.ipon

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.x4cesu.ipon.data.TimeSource
import java.time.Duration
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Adds repeating entries and saves the automatic backup, also when the app is not opened. */
class DailyWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        applicationContext.container.catchUp()
        return Result.success()
    }

    companion object {
        /** Shortly after midnight, when a new date has just started. */
        private val RUN_AT = LocalTime.of(0, 15)

        fun schedule(context: Context, time: TimeSource) {
            val now = time.now().atZone(time.zone())
            val today = now.with(RUN_AT)
            val first = if (today > now) today else today.plusDays(1)
            val request = PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).setInitialDelay(Duration.between(now, first)).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
