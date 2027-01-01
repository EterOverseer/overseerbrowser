package com.example.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.TrueSeekrApplication
import com.example.data.db.BrowserDatabase
import com.example.data.prefs.BrowserPreferences
import com.example.data.repository.BrowserRepository
import kotlinx.coroutines.flow.first

/**
 * WorkManager trigger for scheduled automatic backups.
 * Delegates all actual work, verification, Process Center recording, and Max Cap pruning
 * to [BackupService]. Never runs twice for the same schedule period.
 */
class ScheduledBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = BrowserDatabase.getInstance(applicationContext)
        val prefs = BrowserPreferences(applicationContext)
        val repository = BrowserRepository(db, prefs)
        val settings = repository.settings.first()
        val config = settings.backupScheduleConfig()
        if (!config.enabled) {
            return Result.success()
        }

        val nowMs = System.currentTimeMillis()
        val periodKey = inputData.getString(KEY_PERIOD_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: config.periodKeyFor(nowMs)

        // Strict dedupe: never run twice for the same period.
        if (settings.backupLastRunPeriodKey == periodKey) {
            BackupScheduleManager.reschedule(applicationContext, config, nowMs)
            return Result.success()
        }

        val app = applicationContext as? TrueSeekrApplication
        val service = BackupService(
            context = applicationContext,
            repository = repository,
            processCenterProvider = { app?.activeProcessCenter },
            extensionsProvider = { app?.activeExtensionsProvider?.invoke().orEmpty() },
        )

        val profile = settings.backupProfilesConfig().resolve(config.profileId)
        val outcome = service.performBackup(
            isAuto = true,
            maxCap = config.maxCap,
            periodKey = periodKey,
            profile = profile,
            destinationType = config.destinationType,
            smbServerId = config.smbServerId,
        )

        // Always schedule the next occurrence after attempting this one.
        BackupScheduleManager.reschedule(applicationContext, config, System.currentTimeMillis())

        return when (outcome) {
            is BackupRunResult.Success -> Result.success()
            is BackupRunResult.Failure -> {
                if (outcome.missingFolderPermission) {
                    app?.notifyBackupFolderPermissionNeeded()
                }
                // Record failure cleanly in Process Center without infinite retry loops.
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_PERIOD_KEY = "period_key"
    }
}
