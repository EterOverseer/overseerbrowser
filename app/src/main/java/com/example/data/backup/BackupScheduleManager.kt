package com.example.data.backup

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.prefs.BrowserSettingsState
import java.util.concurrent.TimeUnit

/**
 * Schedules automatic backup triggers using WorkManager (no exact-alarm permission required).
 * - Uses a chained unique OneTimeWorkRequest so daily/weekly/monthly times (including month-end
 *   clamping like day 31 in February) stay accurate without drifting every cycle.
 * - Handles missed-run catch-up once on app open while never running twice for the same period.
 */
object BackupScheduleManager {
    const val UNIQUE_WORK_NAME = "overseer_scheduled_backup"
    const val UNIQUE_CATCHUP_WORK_NAME = "overseer_scheduled_backup_catchup"

    fun reschedule(
        context: Context,
        config: BackupScheduleConfig,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return
        val normalized = config.normalized()
        if (!normalized.enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val nextRunMs = normalized.computeNextRunMs(nowMs)
        val delayMs = (nextRunMs - nowMs).coerceAtLeast(60_000L)
        val periodKey = normalized.periodKeyFor(nextRunMs)
        val request = OneTimeWorkRequestBuilder<ScheduledBackupWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                Data.Builder()
                    .putString(ScheduledBackupWorker.KEY_PERIOD_KEY, periodKey)
                    .build(),
            )
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * Checks once on app open whether a scheduled backup period was missed and queues a
     * single catch-up run via [ScheduledBackupWorker]. Returns true if a catch-up run was queued.
     */
    fun checkAndEnqueueMissedRun(
        context: Context,
        settings: BrowserSettingsState,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val config = settings.backupScheduleConfig()
        if (!config.enabled) return false
        val missedKey = config.missedPeriodKey(
            nowMs = nowMs,
            lastRunPeriodKey = settings.backupLastRunPeriodKey,
            lastRunAtMs = settings.backupLastRunAtMs,
        ) ?: return false

        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return false
        val request = OneTimeWorkRequestBuilder<ScheduledBackupWorker>()
            .setInputData(
                Data.Builder()
                    .putString(ScheduledBackupWorker.KEY_PERIOD_KEY, missedKey)
                    .build(),
            )
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_CATCHUP_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
        return true
    }

    fun cancelAll(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return
        workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        workManager.cancelUniqueWork(UNIQUE_CATCHUP_WORK_NAME)
    }
}
