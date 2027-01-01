package com.example.data.backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.prefs.BrowserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reschedules the next automatic backup trigger after device reboot.
 */
class BackupBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = BrowserPreferences(appContext).settings.first()
                BackupScheduleManager.reschedule(appContext, settings.backupScheduleConfig())
            } finally {
                pendingResult.finish()
            }
        }
    }
}
