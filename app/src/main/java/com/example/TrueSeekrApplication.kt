package com.example

import android.app.Application
import com.example.browser.AdFilterController
import com.example.crash.CrashRecorder
import com.example.data.backup.BackupExtensionRecord
import com.example.process.GlobalProcessCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TrueSeekrApplication : Application() {
    val appBackgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var activeProcessCenter: GlobalProcessCenter? = null

    @Volatile
    var activeExtensionsProvider: (() -> List<BackupExtensionRecord>)? = null

    private val _backupPermissionNeeded = MutableStateFlow(false)
    val backupPermissionNeeded: StateFlow<Boolean> = _backupPermissionNeeded.asStateFlow()

    fun notifyBackupFolderPermissionNeeded() {
        _backupPermissionNeeded.value = true
    }

    fun clearBackupFolderPermissionNeeded() {
        _backupPermissionNeeded.value = false
    }

    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
        AdFilterController.getInstance(this)
    }
}
