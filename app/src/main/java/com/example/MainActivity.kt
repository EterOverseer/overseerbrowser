package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserBarBlock
import com.example.browser.UrlUtils
import com.example.manga.PageTaskStatus
import com.example.ui.BrowserSheet
import com.example.ui.BrowserUiEvent
import com.example.ui.BrowserViewModel
import com.example.ui.components.BookmarksBottomSheet
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserMenuSheet
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.CbzReformatDialog
import com.example.ui.components.CompareAndDeleteScreen
import com.example.ui.components.CustomDesignScreen
import com.example.ui.components.CustomLayoutScreen
import com.example.ui.components.DownloadsBottomSheet
import com.example.ui.components.ExcluderMangaViewerScreen
import com.example.ui.components.HistoryBottomSheet
import com.example.ui.components.InitialSetupScreen
import com.example.ui.components.LibraryDirectoryDialogs
import com.example.ui.components.MangaCaptureDialog
import com.example.ui.components.MangaLibraryScreen
import com.example.ui.components.MangaReaderScreen
import com.example.ui.components.PopupBlockedBanner
import com.example.ui.components.QuickConverterDialog
import com.example.ui.components.QuickMoveFailedDialog
import com.example.ui.components.ReFixDialog
import com.example.ui.components.SeriesEditDialog
import com.example.ui.components.SeriesMoveCasDialogs
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.ShieldDetailsSheet
import com.example.ui.components.TabStripBar
import com.example.ui.components.TabsSidePanelOverlay
import com.example.ui.components.WebContentViewport
import com.example.ui.components.WebLongPressSheet
import com.example.ui.components.DropDockBounds
import com.example.ui.components.DropDockDragState
import com.example.ui.components.DropDockFlightState
import com.example.ui.components.DropDockOverlay
import com.example.ui.components.DropDockSource
import com.example.ui.components.DropDockZone
import com.example.ui.components.MEDIA_VIEW_FRAME_BOTTOM_INSET_DP
import com.example.ui.components.MEDIA_VIEW_FRAME_SIDE_INSET_DP
import com.example.ui.components.MEDIA_VIEW_FRAME_TOP_INSET_DP
import com.example.ui.components.MediaMorphController
import com.example.ui.components.MediaMorphOverlayHost
import com.example.ui.components.MediaTabPopupFrameOverlay
import com.example.ui.components.MediaTabReturnButton
import com.example.ui.components.resolveDropDockZone
import com.example.ui.design.LocalReducedMotion
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TrueSeekrBrowserTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb()),
        )

        handleViewIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.settings.themeMode, state.isIncognitoMode) {
                val isDark = state.isIncognitoMode || state.settings.themeMode != ThemeMode.LIGHT
                if (isDark) {
                    val bg = when {
                        state.isIncognitoMode -> com.example.ui.theme.IncognitoDarkColorScheme.background.toArgb()
                        state.settings.themeMode == ThemeMode.AMOLED -> android.graphics.Color.BLACK
                        state.settings.themeAccentPreset == com.example.ui.theme.ThemeAccentPreset.NIGHT_AMBER ->
                            com.example.ui.theme.NightAmberBackground.toArgb()
                        else -> ObsidianBackground.toArgb()
                    }
                    enableEdgeToEdge(
                        statusBarStyle     = SystemBarStyle.dark(bg),
                        navigationBarStyle = SystemBarStyle.dark(bg),
                    )
                } else {
                    enableEdgeToEdge()
                }
            }

            TrueSeekrBrowserTheme(
                themeMode      = state.settings.themeMode,
                accentPreset   = state.settings.themeAccentPreset,
                reducedMotion  = state.settings.reducedMotionEnabled,
                isIncognito    = state.isIncognitoMode,
            ) {
                TrueSeekrBrowserScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    override fun onUserLeaveHint() {
        // Start/refresh the media FGS while the Activity is still eligible to do so.
        viewModel.prepareForBackgroundPlayback()
        super.onUserLeaveHint()
    }

    override fun onPause() {
        // Also cover exits/transitions that do not invoke onUserLeaveHint (for example Back).
        viewModel.prepareForBackgroundPlayback()
        super.onPause()
        // Keep GeckoSession active for background media playback; persist non-playing session states.
        viewModel.persistAllSessionStates()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostActivityReturned()
        // Re-check runtime permissions and the SAF backup folder after returning from Android settings.
        viewModel.refreshDirectoryHealth()
        viewModel.refreshBackupFiles()
        viewModel.checkForAppUpdateIfDue()
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER, false)) {
            val focusJobId = intent.getStringExtra(
                com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER_JOB_ID,
            )
            viewModel.openProcessCenter(focusJobId = focusJobId)
            intent.removeExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER)
            intent.removeExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER_JOB_ID)
            return
        }
        val launchedFromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (launchedFromHistory || intent.getBooleanExtra(EXTRA_INCOMING_INTENT_HANDLED, false)) {
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (!url.isNullOrBlank()) {
                    intent.putExtra(EXTRA_INCOMING_INTENT_HANDLED, true)
                    viewModel.handleIncomingUrl(url)
                }
            }
            Intent.ACTION_SEND -> {
                val type = intent.type
                if (type == null || type.startsWith("text/plain", ignoreCase = true)) {
                    val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    if (!sharedText.isNullOrBlank()) {
                        intent.putExtra(EXTRA_INCOMING_INTENT_HANDLED, true)
                        viewModel.handleIncomingSharedText(sharedText)
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_INCOMING_INTENT_HANDLED = "com.example.extra.INCOMING_INTENT_HANDLED"
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun TrueSeekrBrowserScreen(viewModel: BrowserViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mangaState by viewModel.mangaState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val seriesPresets by viewModel.seriesPresets.collectAsStateWithLifecycle()
    val mangaTags by viewModel.mangaTags.collectAsStateWithLifecycle()
    val quickConverterState by viewModel.quickConverterState.collectAsStateWithLifecycle()
    val seriesEditState by viewModel.seriesEditState.collectAsStateWithLifecycle()
    val cbzReformatState by viewModel.cbzReformatState.collectAsStateWithLifecycle()
    val reFixState by viewModel.reFixState.collectAsStateWithLifecycle()
    val excluderViewerState by viewModel.excluderViewerState.collectAsStateWithLifecycle()
    val compareAndDeleteState by viewModel.compareAndDeleteState.collectAsStateWithLifecycle()
    val quickMoveFailedState by viewModel.quickMoveFailedState.collectAsStateWithLifecycle()
    val seriesMoveCasState by viewModel.seriesMoveCasState.collectAsStateWithLifecycle()
    val enhancerState by viewModel.enhancerState.collectAsStateWithLifecycle()
    val adFilterState by viewModel.adFilterState.collectAsStateWithLifecycle()
    val customBlockRules by viewModel.customBlockRules.collectAsStateWithLifecycle()
    val processCenterState by viewModel.processCenterState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val blockingLogEntries by viewModel.blockingLogEntries.collectAsStateWithLifecycle()
    val duplicateScannerState by viewModel.duplicateScannerState.collectAsStateWithLifecycle()
    val longPressTarget by viewModel.longPressTarget.collectAsStateWithLifecycle()
    val directoryDialogState by viewModel.directoryDialogState.collectAsStateWithLifecycle()
    val openTabsSheetInGroupOrganizer by viewModel.openTabsSheetInGroupOrganizer.collectAsStateWithLifecycle()
    val directoryHealth by viewModel.directoryHealth.collectAsStateWithLifecycle()
    val showInitialSetup by viewModel.showInitialSetup.collectAsStateWithLifecycle()
    val activeExtensionPopup by viewModel.extensionManager.activePopup.collectAsStateWithLifecycle()
    val pendingExtensionPrompt by viewModel.extensionManager.pendingPrompt.collectAsStateWithLifecycle()
    val pendingExtensionOpenUrl by viewModel.extensionManager.pendingOpenUrl.collectAsStateWithLifecycle()
    val extensionStatusMessage by viewModel.extensionManager.statusMessage.collectAsStateWithLifecycle()
    val mangaExtensionContributions by viewModel.extensionManager.uiContributions.collectAsStateWithLifecycle()
    val extensionToolbarActions by viewModel.extensionManager.toolbarActions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val pendingHeaderMessages = remember { mutableStateListOf<BrowserUiEvent.ShowMessage>() }
    var incognitoHeaderNotice by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isEditingAddress by remember { mutableStateOf(false) }

    var pendingCrashTrace by remember {
        mutableStateOf(com.example.crash.CrashRecorder.readPendingCrash(context))
    }
    if (pendingCrashTrace != null) {
        com.example.crash.CrashReportDialog(
            traceText = pendingCrashTrace,
            onDismiss = {
                com.example.crash.CrashRecorder.clearPendingCrash(context)
                pendingCrashTrace = null
            },
        )
    }

    var pendingFileRequest by remember {
        mutableStateOf<com.example.browser.engine.EngineFileChooserRequest?>(null)
    }

    LaunchedEffect(pendingExtensionOpenUrl) {
        if (!pendingExtensionOpenUrl.isNullOrBlank()) {
            val url = viewModel.extensionManager.consumePendingOpenUrl()
            if (!url.isNullOrBlank()) {
                viewModel.closeSheet()
                viewModel.openNewTab(url)
            }
        }
    }

    LaunchedEffect(extensionStatusMessage, state.activeSheet) {
        val msg = extensionStatusMessage
        if (!msg.isNullOrBlank() && state.activeSheet != BrowserSheet.EXTENSIONS) {
            pendingHeaderMessages.add(BrowserUiEvent.ShowMessage(msg))
            viewModel.extensionManager.clearStatusMessage()
        }
    }

    LaunchedEffect(activeExtensionPopup?.extensionId, activeExtensionPopup?.session) {
        val active = activeExtensionPopup
        if (active != null) {
            android.util.Log.d("MainActivity", "popup_overlay_visible extId=${active.extensionId}")
        } else {
            android.util.Log.d("MainActivity", "popup_overlay_cleared")
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onSafTreePicked(treeUri)
        } else {
            viewModel.onSafPickerCancelled()
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { zipUri ->
        if (zipUri != null) {
            viewModel.onZipFilePicked(zipUri)
        }
    }

    val processLogExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { exportUri ->
        if (exportUri != null) {
            viewModel.onProcessLogsExportUriPicked(exportUri)
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { exportUri ->
        if (exportUri != null) {
            viewModel.onBackupExportUriPicked(exportUri)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { importUri ->
        if (importUri != null) {
            viewModel.onBackupImportUriPicked(importUri)
        }
    }

    val backupHostController = com.example.ui.components.rememberBackupHostController(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    )
    val backupSectionBindings = com.example.ui.components.rememberBackupSectionBindings(
        viewModel = viewModel,
        scheduleConfig = state.settings.backupScheduleConfig(),
        controller = backupHostController,
    )

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val req = pendingFileRequest
        pendingFileRequest = null
        if (req == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            req.onResult(null)
            return@rememberLauncherForActivityResult
        }

        val data = result.data
        val uris = mutableListOf<Uri>()
        val clipData = data?.clipData
        if (clipData != null && clipData.itemCount > 0) {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        } else {
            data?.data?.let { uris.add(it) }
        }
        req.onResult(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    val downloadsActionLabel = androidx.compose.ui.res.stringResource(R.string.downloads_view)
    val switchTabActionLabel = androidx.compose.ui.res.stringResource(R.string.long_press_switch_tab)
    val undoBlockActionLabel = androidx.compose.ui.res.stringResource(R.string.long_press_undo)
    val changeFolderActionLabel = androidx.compose.ui.res.stringResource(R.string.bookmark_change_folder)
    val copiedLinkMsg = androidx.compose.ui.res.stringResource(R.string.long_press_copied_msg)

    val undoCloseTabActionLabel = androidx.compose.ui.res.stringResource(R.string.tab_strip_undo)
    var snackbarFolderPicker by remember { mutableStateOf<Triple<Long, String, String?>?>(null) }

    LaunchedEffect(incognitoHeaderNotice) {
        val shown = incognitoHeaderNotice ?: return@LaunchedEffect
        delay(2_000L)
        if (incognitoHeaderNotice == shown) incognitoHeaderNotice = null
    }

    fun headerMessagePriority(message: String): Int {
        val normalized = message.lowercase()
        val errorMarkers = listOf(
            "error", "failed", "failure", "exception", "denied", "invalid",
            "ไม่สำเร็จ", "ล้มเหลว", "ผิดพลาด", "ไม่สามารถ", "ไม่พบ", "ปฏิเสธ",
        )
        return if (errorMarkers.any(normalized::contains)) 0 else 1
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowserUiEvent.ShowMessage -> pendingHeaderMessages.add(event)

                is BrowserUiEvent.LaunchFileChooser -> {
                    pendingFileRequest?.onResult(null)
                    pendingFileRequest = event.request
                    try {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = event.request.mimeTypes.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*"
                            if (event.request.mimeTypes.size > 1) {
                                putExtra(Intent.EXTRA_MIME_TYPES, event.request.mimeTypes)
                            }
                            if (event.request.allowMultiple) {
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                        }
                        fileChooserLauncher.launch(intent)
                    } catch (_: Exception) {
                        pendingFileRequest?.onResult(null)
                        pendingFileRequest = null
                    }
                }

                BrowserUiEvent.LaunchSafFolderPicker -> {
                    try {
                        safFolderLauncher.launch(null)
                    } catch (_: Exception) {
                        viewModel.onSafPickerCancelled()
                    }
                }

                is BrowserUiEvent.LaunchBackupExportPicker -> {
                    try {
                        backupExportLauncher.launch(event.suggestedFileName)
                    } catch (_: Exception) {
                    }
                }

                BrowserUiEvent.LaunchBackupImportPicker -> {
                    try {
                        backupImportLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/json",
                                "application/octet-stream",
                            ),
                        )
                    } catch (_: Exception) {
                    }
                }

                BrowserUiEvent.LaunchZipPicker -> {
                    try {
                        zipPickerLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                            ),
                        )
                    } catch (_: Exception) {
                    }
                }

                is BrowserUiEvent.LaunchProcessLogExportPicker -> {
                    try {
                        processLogExportLauncher.launch(event.suggestedFileName)
                    } catch (_: Exception) {
                    }
                }

                BrowserUiEvent.ClearAddressBarFocus -> {
                    if (isEditingAddress) {
                        isEditingAddress = false
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            snapshotFlow { pendingHeaderMessages.toList() }.first { it.isNotEmpty() }
            // Coalesce same-frame events so an error can overtake routine feedback.
            delay(60L)
            val event = pendingHeaderMessages.minByOrNull { headerMessagePriority(it.message) }
                ?: continue
            pendingHeaderMessages.remove(event)
            val actionLabel = when {
                event.undoCloseTab -> undoCloseTabActionLabel
                event.openDownloadsAction -> downloadsActionLabel
                event.switchTabId != null -> switchTabActionLabel
                event.undoBlockRuleId != null -> undoBlockActionLabel
                event.changeFolderBookmarkId != null -> changeFolderActionLabel
                else -> null
            }
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                when {
                    event.undoCloseTab -> viewModel.undoLastClosedTab()
                    event.openDownloadsAction -> viewModel.openSheet(BrowserSheet.DOWNLOADS)
                    event.switchTabId != null -> viewModel.switchTab(event.switchTabId)
                    event.undoBlockRuleId != null -> viewModel.removeCustomBlockRule(
                        ruleId = event.undoBlockRuleId,
                        fromUndo = true,
                    )
                    event.changeFolderBookmarkId != null -> {
                        snackbarFolderPicker = Triple(
                            event.changeFolderBookmarkId,
                            event.changeFolderCurrentId ?: com.example.data.db.BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                            event.changeFolderBookmarkTitle,
                        )
                    }
                }
            }
        }
    }

    val isViewingMediaTab by viewModel.isViewingMediaTab.collectAsStateWithLifecycle()
    val activeMediaTab = state.mediaTab
    val isShowingMediaTabInViewport = isViewingMediaTab && activeMediaTab != null
    val displayedTab = if (isShowingMediaTabInViewport) activeMediaTab else state.activeTab
    val displayedLiveState = if (isShowingMediaTabInViewport) state.mediaTabLiveState else state.activeLiveState
    val activeTab = displayedTab
    val activeUrl = activeTab?.url ?: UrlUtils.HOME_URL
    val isHomePage = UrlUtils.isHomeUrl(activeUrl)
    val displayedIsBookmarked = if (isShowingMediaTabInViewport && activeMediaTab != null) {
        UrlUtils.isHttpOrHttps(activeMediaTab.url) && state.bookmarks.any { it.url == activeMediaTab.url }
    } else {
        state.isCurrentPageBookmarked
    }
    val barDesign = state.settings.barDesignConfig
    val customLayout = state.settings.customLayoutConfig

    // System back: close sheet -> exit address edit -> go back in WebView -> leave media tab view
    BackHandler(enabled = state.activeSheet != BrowserSheet.NONE) {
        if (state.activeSheet == BrowserSheet.CUSTOM_LAYOUT ||
            state.activeSheet == BrowserSheet.MENU_ICONS ||
            state.activeSheet == BrowserSheet.CUSTOM_DESIGN
        ) {
            viewModel.openSheet(BrowserSheet.SETTINGS)
        } else {
            viewModel.closeSheet()
        }
    }
    BackHandler(enabled = state.activeSheet == BrowserSheet.NONE && isEditingAddress) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        isEditingAddress = false
    }
    BackHandler(
        enabled = state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            displayedLiveState.canGoBack &&
            !UrlUtils.isHomeUrl(displayedTab?.url),
    ) {
        viewModel.goBack()
    }
    val reducedMotion = LocalReducedMotion.current
    val mediaTabSnapshot by viewModel.mediaTabSnapshot.collectAsStateWithLifecycle()

    // Declared before BackHandler below so leaving Level 3 lands directly on Level 2 (DECK)
    var floatingMedia by remember {
        mutableStateOf(com.example.ui.components.FloatingMediaControllerState())
    }
    val mediaMorphController = remember { MediaMorphController(initialState = floatingMedia.displayState) }
    val returnFromMediaTabToPlayer: () -> Unit = {
        val fallbackSnap = mediaTabSnapshot ?: mediaState.artworkBitmap
        mediaMorphController.captureAndReturnFromMediaTab(
            scope = coroutineScope,
            tabId = activeMediaTab?.id,
            reducedMotion = reducedMotion,
            fallbackSnapshot = fallbackSnap,
            captureTabSnapshot = viewModel::captureTabSnapshot,
            onCommit = {
                floatingMedia = floatingMedia.onSwipeDown()
                viewModel.closeMediaTabView()
            },
        )
    }
    BackHandler(
        enabled = state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            isShowingMediaTabInViewport &&
            (!displayedLiveState.canGoBack || UrlUtils.isHomeUrl(displayedTab?.url)),
    ) {
        returnFromMediaTabToPlayer()
    }
    // At the browser root, Back should background (not destroy) a playing WebView session.
    BackHandler(
        enabled = mediaState.isPlaying &&
            mediaState.backgroundPlaybackEnabled &&
            state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            !isShowingMediaTabInViewport &&
            (!displayedLiveState.canGoBack || UrlUtils.isHomeUrl(displayedTab?.url)),
    ) {
        viewModel.prepareForBackgroundPlayback()
        context.findActivity()?.moveTaskToBack(true)
    }

    val fallbackBgForBlackHole = MaterialTheme.colorScheme.background
    val accentForBlackHole = MaterialTheme.colorScheme.primary
    var blackHoleTransition by remember { mutableStateOf<com.example.ui.components.BlackHoleTransitionState?>(null) }
    var notificationModeEffectTarget by remember { mutableStateOf<Boolean?>(null) }
    var notificationModeEffectSequence by remember { mutableIntStateOf(0) }
    var blackHoleSeq by remember { mutableIntStateOf(0) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var rootSizePx by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    val triggerModeSwitch: (Boolean) -> Unit = { targetIncognito ->
        if (blackHoleTransition == null && targetIncognito != state.isIncognitoMode) {
            notificationModeEffectTarget = null
            val activeTabIdForSnap = state.activeTabId
            coroutineScope.launch {
                val captured: Bitmap? = kotlinx.coroutines.withTimeoutOrNull(150L) {
                    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                        viewModel.captureTabSnapshot(activeTabIdForSnap) { bmp ->
                            if (cont.isActive) {
                                cont.resume(bmp) {}
                            } else if (bmp != null && !bmp.isRecycled) {
                                bmp.recycle()
                            }
                        }
                    }
                }
                if (blackHoleTransition == null) {
                    blackHoleSeq++
                    blackHoleTransition = com.example.ui.components.BlackHoleTransitionState(
                        id = blackHoleSeq.toLong(),
                        targetIncognito = targetIncognito,
                        oldSnapshot = captured,
                        fallbackBgColor = fallbackBgForBlackHole,
                        accentColor = accentForBlackHole,
                    )
                } else if (captured != null && !captured.isRecycled) {
                    captured.recycle()
                }
            }
        }
    }

    val executeBrowserAction: (String) -> Unit = { actionId ->
        val wasMenuOpen = state.activeSheet == BrowserSheet.MENU
        when (BrowserActionId.fromId(actionId)) {
            BrowserActionId.BACK -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goBack()
            }
            BrowserActionId.FORWARD -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goForward()
            }
            BrowserActionId.HOME -> {
                isEditingAddress = false
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goHome()
            }
            BrowserActionId.SAVE_MANGA -> {
                viewModel.closeSheet()
                viewModel.openMangaCapture()
            }
            BrowserActionId.TABS -> viewModel.openSheet(BrowserSheet.TABS)
            BrowserActionId.YOUTUBE -> {
                isEditingAddress = false
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.openYouTubeInMediaTabView()
            }
            BrowserActionId.TAB_GROUPS -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.openGroupOrganizerSheet()
            }
            BrowserActionId.PROCESS_CENTER -> viewModel.openProcessCenter()
            BrowserActionId.PROCESS_LOGS -> viewModel.openProcessCenter(com.example.process.ProcessPanelTab.LOGS)
            BrowserActionId.MEDIA_PLAYER -> {
                viewModel.probeActiveTabMedia()
                viewModel.mediaController.openExpandedSheet()
            }
            BrowserActionId.RECENT_PAGES -> viewModel.openSheet(BrowserSheet.HISTORY)
            BrowserActionId.MENU -> viewModel.openSheet(BrowserSheet.MENU)
            BrowserActionId.LIBRARY -> viewModel.openMangaLibrary()
            BrowserActionId.BOOKMARKS -> viewModel.openSheet(BrowserSheet.BOOKMARKS)
            BrowserActionId.HISTORY -> viewModel.openSheet(BrowserSheet.HISTORY)
            BrowserActionId.DOWNLOADS -> viewModel.openSheet(BrowserSheet.DOWNLOADS)
            BrowserActionId.DESKTOP_MODE -> {
                viewModel.toggleDesktopMode()
                if (wasMenuOpen) viewModel.closeSheet()
            }
            BrowserActionId.ADBLOCK -> viewModel.openSheet(BrowserSheet.SHIELD)
            BrowserActionId.NEW_TAB -> {
                isEditingAddress = false
                viewModel.openNewTab()
            }
            BrowserActionId.RELOAD -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.reloadOrStop()
            }
            BrowserActionId.SETTINGS -> viewModel.openSheet(BrowserSheet.SETTINGS)
            BrowserActionId.EXTENSIONS -> viewModel.openSheet(BrowserSheet.EXTENSIONS)
            BrowserActionId.INCOGNITO -> {
                if (wasMenuOpen) viewModel.closeSheet()
                triggerModeSwitch(!state.isIncognitoMode)
            }
            BrowserActionId.NONE,
            null,
            -> Unit
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val isImeOpen = WindowInsets.ime.getBottom(density) > 0
    val isFullscreenVideo = displayedLiveState.isFullscreen
    val hasMediaButtonOnBar = BrowserActionId.MEDIA_PLAYER.id in customLayout.bottomBarIds

    var mediaButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var stripBounds by remember { mutableStateOf(Rect.Zero) }
    var dropDockBounds by remember { mutableStateOf(DropDockBounds()) }
    var dropDockDragState by remember { mutableStateOf<DropDockDragState?>(null) }
    var dropDockFlightState by remember { mutableStateOf<DropDockFlightState?>(null) }
    var dropDockShakeKey by remember { mutableIntStateOf(0) }
    var dropDockShaking by remember { mutableStateOf(false) }
    var pendingExpandDeckForTabId by remember { mutableStateOf<Long?>(null) }

    val tabMovedToIncognitoMessage = stringResource(R.string.tab_moved_to_incognito)
    val tabMovedToNormalMessage = stringResource(R.string.tab_moved_to_normal)
    val mediaDragInvalidMessage = stringResource(R.string.media_drag_hint_web_only)

    val isStripAtBottom = barDesign.bottomBars.contains(BrowserBarBlock.TAB_STRIP)
    val stripBottomOffsetDp = if (isStripAtBottom) {
        val stripIdx = barDesign.bottomBars.indexOf(BrowserBarBlock.TAB_STRIP)
        barDesign.bottomBars.drop(stripIdx).sumOf { barDesign.heightFor(it) }
    } else {
        0
    }
    // The Drop Dock is positioned on the side opposite the strip, so both top and bottom strips are supported.
    val canDropMediaFromStrip = hasMediaButtonOnBar

    LaunchedEffect(dropDockShakeKey, reducedMotion) {
        if (dropDockShakeKey > 0 && !reducedMotion) {
            dropDockShaking = true
            kotlinx.coroutines.delay(360L)
            dropDockShaking = false
        }
    }

    val isDropDockActive = dropDockDragState != null ||
        dropDockFlightState is DropDockFlightState.SuckIntoModePad ||
        dropDockFlightState is DropDockFlightState.SuckIntoMediaPad ||
        dropDockShaking
    val bottomBarDockHideProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isDropDockActive) 1f else 0f,
        animationSpec = if (reducedMotion) {
            androidx.compose.animation.core.tween(durationMillis = 0)
        } else {
            androidx.compose.animation.core.tween(durationMillis = 180)
        },
        label = "bottom_bar_dock_hide",
    )

    val handleDropDockDragEnd: (com.example.data.db.TabEntity, Offset, Boolean, Boolean) -> DropDockZone =
        { tab, pointer, allowCloseZone, isMediaAllowed ->
            val currentDrag = dropDockDragState
            dropDockDragState = null
            val isMovable = com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)
            val resolvedZone = resolveDropDockZone(
                pointer = pointer,
                bounds = dropDockBounds.copy(
                    stripBounds = stripBounds,
                    isMediaAllowed = isMediaAllowed,
                ),
                isMovableWeb = isMovable,
                allowCloseZone = allowCloseZone,
            )
            com.example.media.MediaEventLog.record(
                "DROP_DOCK",
                "end tab=${tab.id} zone=$resolvedZone movable=$isMovable mediaAllowed=$isMediaAllowed reduced=$reducedMotion",
            )
            when (resolvedZone) {
                DropDockZone.MODE_PAD -> {
                    val toIncognito = !state.isIncognitoMode
                    val modeCenter = dropDockBounds.modePadBounds.center
                    if (reducedMotion || dropDockBounds.modePadBounds == Rect.Zero) {
                        dropDockFlightState = null
                        viewModel.moveTabToMode(
                            tabId = tab.id,
                            toIncognito = toIncognito,
                            switchToTargetMode = false,
                        )
                        incognitoHeaderNotice =
                            if (toIncognito) tabMovedToIncognitoMessage else tabMovedToNormalMessage
                        notificationModeEffectSequence++
                    } else {
                        dropDockFlightState = DropDockFlightState.SuckIntoModePad(
                            tab = tab,
                            snapshot = currentDrag?.snapshot,
                            startCenter = pointer,
                            targetCenter = modeCenter,
                            toIncognito = toIncognito,
                        )
                    }
                }
                DropDockZone.MEDIA_PAD -> {
                    val mediaCenter = dropDockBounds.mediaPadBounds.center
                    if (reducedMotion || dropDockBounds.mediaPadBounds == Rect.Zero) {
                        dropDockFlightState = null
                        pendingExpandDeckForTabId = tab.id
                        viewModel.moveTabToMediaPlayer(tab.id, currentDrag?.snapshot)
                    } else {
                        dropDockFlightState = DropDockFlightState.SuckIntoMediaPad(
                            tab = tab,
                            snapshot = currentDrag?.snapshot,
                            startCenter = pointer,
                            targetCenter = mediaCenter,
                        )
                    }
                }
                DropDockZone.MEDIA_PAD_INVALID -> {
                    dropDockFlightState = null
                    dropDockShakeKey++
                    pendingHeaderMessages.add(BrowserUiEvent.ShowMessage(mediaDragInvalidMessage))
                }
                DropDockZone.CLOSE -> {
                    viewModel.closeTab(tab.id, offerUndoSnackbar = true)
                    if (reducedMotion) {
                        dropDockFlightState = null
                    } else {
                        dropDockFlightState = DropDockFlightState.CloseFallFade(
                            tab = tab,
                            snapshot = currentDrag?.snapshot,
                            startCenter = pointer,
                        )
                    }
                }
                DropDockZone.STRIP_CANCEL, DropDockZone.NONE -> {
                    dropDockFlightState = null
                }
            }
            resolvedZone
        }

    val canShowMediaOverlay = mediaState.isActive &&
        (mediaState.showMiniControls || activeMediaTab != null) &&
        hasMediaButtonOnBar &&
        !isFullscreenVideo &&
        !isImeOpen &&
        !isShowingMediaTabInViewport &&
        floatingMedia.displayState != com.example.ui.components.FloatingMediaState.VIEW_TAB

    val sessionKey = com.example.ui.components.mediaSessionKeyFor(mediaState)
    LaunchedEffect(mediaState.isActive, sessionKey, state.mediaTabId, pendingExpandDeckForTabId) {
        var next = floatingMedia.onMediaChanged(
            isActive = mediaState.isActive,
            sessionKey = sessionKey,
            hasDedicatedMediaTab = activeMediaTab != null,
        )
        if (mediaState.isActive &&
            state.mediaTabId != null &&
            pendingExpandDeckForTabId == state.mediaTabId
        ) {
            next = next.copy(
                displayState = com.example.ui.components.FloatingMediaState.DECK,
                autoExpandedSessionKey = next.lastSessionKey,
            )
            pendingExpandDeckForTabId = null
        }
        floatingMedia = next
    }
    LaunchedEffect(isShowingMediaTabInViewport) {
        if (isShowingMediaTabInViewport) {
            if (floatingMedia.displayState != com.example.ui.components.FloatingMediaState.VIEW_TAB) {
                floatingMedia = floatingMedia.onOpenMediaTabView()
            }
        } else if (floatingMedia.displayState == com.example.ui.components.FloatingMediaState.VIEW_TAB) {
            // External exit (e.g. tapping a top tab or Home) leaves to Level 1 disc.
            floatingMedia = floatingMedia.onCloseMediaTabView(toLevel2 = false)
        }
    }
    val isFloatingDiscOrCapsuleVisible = canShowMediaOverlay && (
        floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CIRCLE ||
            floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CAPSULE
        )
    LaunchedEffect(activeMediaTab?.id) {
        // Clear any leftover drop flight if its target tab is already hosted in the player.
        val flight = dropDockFlightState
        if (flight is DropDockFlightState.SuckIntoMediaPad && activeMediaTab?.id == flight.tab.id) {
            dropDockFlightState = null
        }
    }
    LaunchedEffect(state.activeSheet) {
        // Never leave a stale strip drag ghost floating across sheet changes.
        if (state.activeSheet != BrowserSheet.NONE && dropDockDragState?.source == DropDockSource.TAB_STRIP) {
            dropDockDragState = null
        }
    }
    LaunchedEffect(floatingMedia.displayState, floatingMedia.lastSessionKey, canShowMediaOverlay, activeMediaTab) {
        // When a dedicated media tab is restored/active in CIRCLE, keep it calm as a circle
        // until the user taps it (drop flights explicitly expand to DECK).
        if (canShowMediaOverlay && activeMediaTab == null && floatingMedia.shouldAutoExpandToCapsule()) {
            kotlinx.coroutines.delay(com.example.ui.components.FLOATING_MEDIA_AUTO_EXPAND_MS)
            floatingMedia = floatingMedia.onAutoExpandCompleted()
        }
    }

    val morphFallbackArtwork = if (activeMediaTab != null) {
        mediaTabSnapshot ?: mediaState.artworkBitmap
    } else {
        mediaState.artworkBitmap
    }
    LaunchedEffect(mediaButtonBounds) {
        mediaMorphController.updateMediaButtonBounds(mediaButtonBounds)
    }
    LaunchedEffect(floatingMedia.displayState, isFullscreenVideo, isImeOpen, reducedMotion) {
        mediaMorphController.onDisplayStateChanged(
            next = floatingMedia.displayState,
            isFullscreen = isFullscreenVideo,
            isImeOpen = isImeOpen,
            fallbackSnapshot = morphFallbackArtwork,
        )
    }
    val handleMediaDragMorphProgress: (
        com.example.ui.components.FloatingMediaState,
        com.example.ui.components.FloatingMediaState,
        Float,
    ) -> Unit = { from, to, progress ->
        mediaMorphController.onDragProgress(
            from = from,
            to = to,
            progress = progress,
            reducedMotion = reducedMotion,
            isFullscreen = isFullscreenVideo,
            isImeOpen = isImeOpen,
            fallbackSnapshot = morphFallbackArtwork,
        )
    }
    val handleMediaDragMorphCancel: () -> Unit = { mediaMorphController.onDragCancel() }

    val startMoveTabToMediaPlayer: (Long) -> Unit = { targetTabId ->
        val tab = state.tabs.firstOrNull { it.id == targetTabId }
        if (tab != null && com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)) {
            if (reducedMotion || mediaButtonBounds == Rect.Zero || stripBounds == Rect.Zero) {
                pendingExpandDeckForTabId = tab.id
                viewModel.moveTabToMediaPlayer(tab.id)
            } else {
                val flight = DropDockFlightState.SuckIntoMediaPad(
                    tab = tab,
                    snapshot = null,
                    startCenter = stripBounds.center,
                    targetCenter = mediaButtonBounds.center,
                )
                dropDockFlightState = flight
                viewModel.captureTabSnapshot(tab.id) { bmp ->
                    if (bmp != null) {
                        val cur = dropDockFlightState
                        if (cur is DropDockFlightState.SuckIntoMediaPad && cur.tab.id == tab.id) {
                            dropDockFlightState = cur.copy(snapshot = bmp)
                        }
                    }
                }
            }
        }
    }

    // Back collapses CAPSULE -> CIRCLE (DECK -> CAPSULE is handled in FloatingMediaDeckSection)
    BackHandler(
        enabled = canShowMediaOverlay &&
            floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CAPSULE &&
            state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress,
    ) {
        floatingMedia = floatingMedia.onCollapse()
    }

    // One-time completion feedback for the comet ring and global process widget (~3s).
    var showCompletedFeedback by remember { mutableStateOf(false) }
    var showCompletedComet by remember { mutableStateOf(false) }
    val completedBannerName = processCenterState.lastCompletedBannerJobName
    LaunchedEffect(completedBannerName) {
        if (completedBannerName.isNotBlank()) {
            showCompletedFeedback = true
            showCompletedComet = true
            // Keep the success event available long enough for the global bar to finish.
            kotlinx.coroutines.delay(3_100L)
            showCompletedFeedback = false
            showCompletedComet = false
            viewModel.processCenter.clearLastCompletedBanner()
        } else {
            showCompletedFeedback = false
            showCompletedComet = false
        }
    }
    val miniProcessWidgetState = com.example.browser.computeMiniProcessWidgetState(
        state = processCenterState,
        showCompletedFeedback = showCompletedFeedback,
    )
    val processCometState = com.example.browser.computeProcessCometRingState(
        state = processCenterState,
        showCompletedFeedback = showCompletedComet,
    )

    val buttonBarHeightDp = barDesign.heightFor(BrowserBarBlock.BUTTON_BAR)
    val floatBottomBarAsOverlay = barDesign.bottomBars.lastOrNull() == BrowserBarBlock.BUTTON_BAR
    val mediaSlotIdx = customLayout.bottomBarIds.indexOf(BrowserActionId.MEDIA_PLAYER.id)
    val mediaSlotCount = customLayout.bottomBarIds.size.coerceAtLeast(1)
    val mediaSlotCenterFraction = if (mediaSlotIdx >= 0) {
        (mediaSlotIdx + 0.5f) / mediaSlotCount.toFloat()
    } else {
        0.75f
    }
    var measuredMediaSlotCenterFraction by remember { mutableStateOf<Float?>(null) }
    var menuButtonBounds by remember { mutableStateOf(Rect.Zero) }
    val mediaLongPressId = customLayout.longPressActionFor(BrowserActionId.MEDIA_PLAYER.id)
    val mediaHasLongPress = mediaLongPressId != BrowserActionId.NONE.id &&
        BrowserActionRegistry.find(mediaLongPressId) != null

    val renderFloatingButtonBar: @Composable (Boolean, Int, Int, Boolean) -> Unit =
        { isBottomZone, index, totalInZone, includeDeck ->
            val jobActive = mangaState.isJobActiveInBackground
            val progressText = if (jobActive && mangaState.pageTasks.isNotEmpty()) {
                val done = mangaState.pageTasks.count { it.status == PageTaskStatus.SUCCEEDED }
                androidx.compose.ui.res.stringResource(
                    R.string.manga_save_running_badge,
                    done,
                    mangaState.pageTasks.size,
                )
            } else {
                null
            }
            BrowserBottomBar(
                buttonIds = customLayout.bottomBarIds,
                shortPressActions = customLayout.shortPressActions,
                longPressActions = customLayout.longPressActions,
                swipeUpActions = customLayout.swipeUpActions,
                hapticsEnabled = state.settings.smartNavHapticsEnabled,
                showHoldProgressIndicator = state.settings.smartNavShowHoldIndicator,
                processButtonIndicator = com.example.browser.computeProcessButtonIndicator(processCenterState),
                processWidgetState = if (backupHostController.showManagementsSheet) {
                    com.example.browser.MiniProcessWidgetState.Idle
                } else {
                    miniProcessWidgetState
                },
                processCometState = processCometState,
                processWidgetDisplayMode = state.settings.processWidgetDisplayMode,
                processWidgetAnimationsEnabled = state.settings.processCenterAnimationsEnabled,
                hideProcessWidget = backupHostController.showManagementsSheet,
                displayModes = customLayout.displayModes,
                mediaState = mediaState,
                isMediaCircleHidden = floatingMedia.displayState == com.example.ui.components.FloatingMediaState.HIDDEN,
                hideMediaButtonGlyph = isFloatingDiscOrCapsuleVisible,
                onRestoreMediaCircle = { floatingMedia = floatingMedia.onRestoreFromHidden() },
                isHome = isHomePage,
                isLoading = displayedLiveState.isLoading,
                canGoBack = displayedLiveState.canGoBack && !isHomePage,
                canGoForward = displayedLiveState.canGoForward && !isHomePage,
                canSaveManga = UrlUtils.isHttpOrHttps(activeUrl),
                mangaJobActive = jobActive,
                mangaJobProgressText = progressText,
                isDesktopMode = activeTab?.isDesktopMode ?: false,
                isAdBlockActive = state.isAdBlockEnabledForCurrentSite,
                tabCount = state.tabs.size.coerceAtLeast(1),
                showBottomDivider = isBottomZone && index < totalInZone - 1,
                heightDp = buttonBarHeightDp,
                selectedDestinationId = if (state.activeSheet == BrowserSheet.TABS) {
                    BrowserActionId.TABS.id
                } else {
                    null
                },
                isMenuOpen = state.activeSheet == BrowserSheet.MENU,
                onMenuButtonBoundsChanged = { bounds -> menuButtonBounds = bounds },
                onHomeButtonBoundsChanged = { },
                deckContent = if (includeDeck) {
                    {
                        com.example.ui.components.FloatingMediaDeckSection(
                            mediaState = mediaState,
                            visible = canShowMediaOverlay &&
                                floatingMedia.displayState == com.example.ui.components.FloatingMediaState.DECK,
                            onCollapseToCapsule = { floatingMedia = floatingMedia.onCollapse() },
                            onStopMedia = {
                                com.example.media.MediaEventLog.record(
                                    "TAP",
                                    "deck_close activeMediaTab=${activeMediaTab?.id}",
                                )
                                dropDockFlightState = null
                                dropDockDragState = null
                                if (activeMediaTab != null) {
                                    viewModel.returnMediaTabToStrip(pausePlayback = true, selectTab = false)
                                } else {
                                    viewModel.mediaController.stop(caller = "deck_close")
                                }
                            },
                            onOpenFullSheet = {
                                viewModel.probeActiveTabMedia()
                                viewModel.mediaController.openExpandedSheet()
                            },
                            onTogglePlayPause = {
                                com.example.media.MediaEventLog.record("TAP", "deck_play_pause")
                                viewModel.mediaController.togglePlayPause(caller = "deck")
                            },
                            onSkipPrevious = { viewModel.mediaController.skipPrevious() },
                            onSkipNext = { viewModel.mediaController.skipNext() },
                            onSeekTo = { pos -> viewModel.mediaController.seekTo(pos) },
                            hasMediaTab = activeMediaTab != null,
                            mediaTabHost = UrlUtils.displayHostOrUrl(activeMediaTab?.url),
                            thumbnailBitmap = if (activeMediaTab != null) {
                                mediaTabSnapshot ?: mediaState.artworkBitmap
                            } else {
                                mediaState.artworkBitmap
                            },
                            onBrowseMediaTab = {
                                com.example.media.MediaEventLog.record(
                                    "TAP",
                                    "deck_swipe_up_open_youtube activeMediaTab=" + activeMediaTab?.id,
                                )
                                floatingMedia = floatingMedia.onOpenMediaTabView()
                                viewModel.openYouTubeInMediaTabView()
                            },
                            onReturnMediaTab = if (activeMediaTab != null) {
                                {
                                    com.example.media.MediaEventLog.record(
                                        "TAP",
                                        "deck_return activeMediaTab=${activeMediaTab.id}",
                                    )
                                    viewModel.returnMediaTabToStrip(pausePlayback = false, selectTab = false)
                                }
                            } else {
                                null
                            },
                            onSelectSoundSourceTab = { sourceTabId ->
                                if (sourceTabId == activeMediaTab?.id) {
                                    floatingMedia = floatingMedia.onOpenMediaTabView()
                                    viewModel.openMediaTabView()
                                } else {
                                    floatingMedia = floatingMedia.onCollapse()
                                    viewModel.switchTab(sourceTabId)
                                }
                            },
                            onToggleMuteSource = { sourceTabId ->
                                viewModel.mediaController.toggleMuteForTab(sourceTabId)
                            },
                            onStopSource = { sourceTabId ->
                                viewModel.mediaController.stopMediaForTab(sourceTabId)
                            },
                            isHiddenForMorph = mediaMorphController.isDeckHiddenForMorph,
                            onBoundsChanged = mediaMorphController::updateDeckBounds,
                            onArtworkBoundsChanged = mediaMorphController::updateDeckArtworkBounds,
                            onDragMorphProgress = handleMediaDragMorphProgress,
                            onDragMorphCancel = handleMediaDragMorphCancel,
                        )
                    }
                } else {
                    null
                },
                onMediaButtonBoundsChanged = { bounds -> mediaButtonBounds = bounds },
                onMediaSlotCenterXFractionChanged = { frac -> measuredMediaSlotCenterFraction = frac },
                mediaButtonBounceScale = mediaMorphController.effects.mediaButtonBounceScale,
                navbarDipOffsetPx = mediaMorphController.effects.navbarDipOffsetPx,
                onBarBoundsChanged = mediaMorphController::updateBarBounds,
                onExecuteAction = executeBrowserAction,
            )
        }

    val renderBarBlock: @Composable (BrowserBarBlock, Boolean, Int, Int) -> Unit =
        { block, isBottomZone, index, totalInZone ->
            when (block) {
                BrowserBarBlock.TAB_STRIP -> {
                    val tabStripAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (!isBottomZone && isShowingMediaTabInViewport) 0.35f else 1f,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = if (reducedMotion) 120 else 220,
                        ),
                        label = "top_tab_strip_dim_alpha",
                    )
                    TabStripBar(
                        entries = state.tabStripEntries,
                        allTabs = state.tabs,
                        activeTabId = state.activeTabId,
                        showTopDivider = isBottomZone && index == 0,
                        showBottomDivider = !isBottomZone && index == totalInZone - 1,
                        heightDp = barDesign.heightFor(BrowserBarBlock.TAB_STRIP),
                        isAtBottom = isBottomZone,
                        mediaButtonBoundsInWindow = mediaButtonBounds,
                        canDragToHomeMode = false,
                        modifier = Modifier.graphicsLayer { alpha = tabStripAlpha },
                        onSelectTab = { viewModel.switchTab(it) },
                        onCloseTab = { viewModel.closeTab(it, offerUndoSnackbar = true) },
                        onNewTab = { viewModel.openNewTab() },
                        onToggleGroupExpanded = { viewModel.toggleTabGroupExpanded(it) },
                        onRenameGroup = { gid, title -> viewModel.renameTabGroup(gid, title) },
                        onUngroup = { viewModel.ungroupTabs(it) },
                        onCloseGroup = { viewModel.closeTabGroup(it) },
                        onApplyDrop = { draggedId, action ->
                            viewModel.applyTabStripDrop(draggedId, action)
                        },
                        onOpenGroupOrganizer = { viewModel.openGroupOrganizerSheet() },
                        onRestoreClosedTab = { viewModel.restoreMostRecentlyClosedTab() },
                        canDragToMediaPlayer = canDropMediaFromStrip,
                        onDropDockDragStart = { tab, pointer ->
                            com.example.media.MediaEventLog.record(
                                "DROP_DOCK",
                                "strip_start tab=${tab.id} movable=${com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)}",
                            )
                            dropDockFlightState = null
                            dropDockDragState = DropDockDragState(
                                tab = tab,
                                pointerInWindow = pointer,
                                source = DropDockSource.TAB_STRIP,
                                isMediaAllowed = canDropMediaFromStrip,
                                allowCloseZone = true,
                            )
                            viewModel.captureTabSnapshot(tab.id) { bmp ->
                                if (bmp != null) {
                                    dropDockDragState = dropDockDragState?.let { cur ->
                                        if (cur.tab.id == tab.id) cur.copy(snapshot = bmp) else cur
                                    }
                                }
                            }
                        },
                        onDropDockDragMove = { pointer, deltaX ->
                            dropDockDragState = dropDockDragState?.copy(
                                pointerInWindow = pointer,
                                lastDeltaX = deltaX,
                            )
                        },
                        onDropDockDragEnd = { tab, pointer ->
                            handleDropDockDragEnd(tab, pointer, true, canDropMediaFromStrip)
                        },
                        onDropDockDragCancel = {
                            com.example.media.MediaEventLog.record("DROP_DOCK", "strip_cancel")
                            dropDockDragState = null
                        },
                        onPlayInMediaPlayer = startMoveTabToMediaPlayer,
                        onStripBoundsChanged = { bounds -> stripBounds = bounds },
                    )
                }

                BrowserBarBlock.ADDRESS_BAR -> {
                    BrowserTopBar(
                        currentUrl = activeUrl,
                        pageTitle = activeTab?.title.orEmpty(),
                        isLoading = displayedLiveState.isLoading,
                        progress = displayedLiveState.progress,
                        isBookmarked = displayedIsBookmarked,
                        isAdBlockActive = state.isAdBlockEnabledForCurrentSite,
                        isDesktopMode = activeTab?.isDesktopMode ?: false,
                        hasSslError = displayedLiveState.sslFailure != null,
                        isEditingAddress = isEditingAddress,
                        isInBottomZone = isBottomZone,
                        isIncognito = state.isIncognitoMode,
                        showIncognitoBadge = incognitoHeaderNotice == null,
                         notificationAnimationStyle = state.settings.notificationAnimationStyle,
                        onOpenSearchOverlay = { showSearchOverlay = true },
                        heightDp = barDesign.heightFor(BrowserBarBlock.ADDRESS_BAR),
                        onAddressFocusChange = { editing -> isEditingAddress = editing },
                        onSubmitAddress = { input -> viewModel.submitOmnibox(input) },
                        onShieldClick = { viewModel.openSheet(BrowserSheet.SHIELD) },
                        onBookmarkToggle = { viewModel.toggleBookmarkForCurrentPage() },
                        onReloadOrStop = { viewModel.reloadOrStop() },
                        onOpenMenu = null,
                         headerCapsule = when {
                             incognitoHeaderNotice != null -> com.example.ui.components.HeaderCapsuleContent(
                                 key = "incognito_${notificationModeEffectSequence}",
                                 text = incognitoHeaderNotice.orEmpty(),
                                 kind = "INCOGNITO",
                                 isIncognito = true,
                             )
                             snackbarHostState.currentSnackbarData != null -> {
                                 val snackbar = snackbarHostState.currentSnackbarData!!
                                 val message = snackbar.visuals.message
                                 val lower = message.lowercase()
                                 val isError = listOf("error", "failed", "failure", "ผิดพลาด", "ไม่สำเร็จ", "ล้มเหลว").any { it in lower }
                                 com.example.ui.components.HeaderCapsuleContent(
                                     key = "snackbar_${snackbar.hashCode()}",
                                     text = message,
                                     kind = if (isError) "ERROR" else "MESSAGE",
                                     isError = isError,
                                     isUpdate = "update" in lower || "อัปเดต" in message,
                                 )
                             }
                             processCenterState.activeJobs.isNotEmpty() -> {
                                 val job = processCenterState.activeJobs.first()
                                 val stage = job.currentFile.ifBlank { job.currentStage }
                                 val waiting = job.status == com.example.process.ProcessJobStatus.PENDING ||
                                     job.status == com.example.process.ProcessJobStatus.QUEUED ||
                                     job.status == com.example.process.ProcessJobStatus.WAITING_FOR_RESOURCE ||
                                     job.status == com.example.process.ProcessJobStatus.WAITING_FOR_USER
                                 com.example.ui.components.HeaderCapsuleContent(
                                     key = "job_${job.jobId}_${stage}",
                                     text = if (stage.isBlank()) job.displayName else "${job.displayName} • $stage",
                                     kind = null,
                                     isWaiting = waiting,
                                 )
                             }
                             else -> null
                         },
                         unreadNotificationCount = processCenterState.unreadErrorCount + processCenterState.unreadWarningCount,
                         onHeaderCapsuleClick = { viewModel.openSheet(BrowserSheet.PROCESS_CENTER) },
                         onNotificationModeEffect = { target -> notificationModeEffectTarget = target },
                    )
                }

                BrowserBarBlock.BUTTON_BAR -> {
                    if (floatBottomBarAsOverlay && isBottomZone && index == totalInZone - 1) {
                        // Reserve fixed resting bar height (bar + 12dp bottom gap) so GeckoView never resizes when overlays expand
                        Spacer(modifier = Modifier.height((buttonBarHeightDp + 12).dp))
                    } else if (isBottomZone) {
                        val dockBarHidePx = with(density) { (buttonBarHeightDp + 36).dp.toPx() }
                        Box(
                            modifier = Modifier.graphicsLayer {
                                translationY = bottomBarDockHideProgress * dockBarHidePx
                                alpha = (1f - bottomBarDockHideProgress).coerceIn(0f, 1f)
                            },
                        ) {
                            renderFloatingButtonBar(isBottomZone, index, totalInZone, false)
                        }
                    } else {
                        renderFloatingButtonBar(isBottomZone, index, totalInZone, false)
                    }
                }
            }
        }

    val bottomZoneInsets = if (barDesign.hasBottomAddressBar) {
        WindowInsets.navigationBars.union(WindowInsets.ime)
    } else {
        WindowInsets.navigationBars
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { coords ->
                rootSizePx = androidx.compose.ui.geometry.Size(
                    width = coords.size.width.toFloat(),
                    height = coords.size.height.toFloat(),
                )
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Zone Bars (strictly above WebView)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                barDesign.topBars.forEachIndexed { idx, block ->
                    renderBarBlock(block, false, idx, barDesign.topBars.size)
                }
            }

            PopupBlockedBanner(
                blockedEvent = displayedLiveState.lastBlockedEvent,
                onAllowOnce = { viewModel.allowBlockedOnce() },
                onDismiss = { viewModel.dismissBlockedBanner() },
            )

            val activeMediaHost = remember(activeMediaTab?.url) {
                UrlUtils.displayHostOrUrl(activeMediaTab?.url)
            }
            var lastMediaFrameHost by remember { mutableStateOf("") }
            if (isShowingMediaTabInViewport && activeMediaHost.isNotBlank()) {
                lastMediaFrameHost = activeMediaHost
            }

            // WebView Viewport occupies middle space strictly between Top and Bottom zones.
            // Keep WebContentViewport in the exact same slot with fixed padding while viewing
            // the media tab so SurfaceView-backed GeckoView is never recreated, scaled, or resized
            // per frame during the popup frame animation.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds(),
            ) {
                WebContentViewport(
                    activeTab = displayedTab,
                    liveState = displayedLiveState,
                    bookmarks = state.bookmarks,
                    bookmarkFolders = state.bookmarkFolders,
                    isProtectionActive =
                        state.settings.globalAdBlockEnabled || state.settings.popupBlockerEnabled,
                    isIncognito = state.isIncognitoMode,
                    browserHomeCopiedItemsJson = state.settings.browserHomeCopiedItemsJson,
                    browserHomeTileOrderJson = state.settings.browserHomeTileOrderJson,
                    browserHomeLocked = state.settings.browserHomeLocked,
                    onOpenSearchOverlay = { showSearchOverlay = true },
                    onAddBookmarkToBrowserHome = { bookmark -> viewModel.copyBookmarkToBrowserHome(bookmark) },
                    onReorderBrowserHomeTiles = { order -> viewModel.reorderBrowserHomeTiles(order) },
                    onRemoveBrowserHomeTile = { tile -> viewModel.removeBrowserHomeTile(tile) },
                    onToggleBrowserHomeLocked = { viewModel.toggleBrowserHomeLocked() },
                    sessionProvider = { tab -> viewModel.getOrCreateSession(tab) },
                    onSubmitQuery = { query -> viewModel.submitOmnibox(query) },
                    onOpenUrl = { url ->
                        activeTab?.let { viewModel.navigateTab(it.id, url) }
                    },
                    onOpenUrlInNewTab = { url -> viewModel.openNewTab(url) },
                    onMoveBookmark = { bookmarkId, folderId ->
                        viewModel.moveBookmarkToFolder(bookmarkId, folderId)
                    },
                    onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                    onCreateBookmarkFolder = { name, parentId ->
                        viewModel.createBookmarkFolder(name, parentId)
                    },
                    onRenameBookmarkFolder = { folderId, newName ->
                        viewModel.renameBookmarkFolder(folderId, newName)
                    },
                    onDeleteBookmarkFolder = { folderId ->
                        viewModel.deleteBookmarkFolder(folderId)
                    },
                    onOpenLibrary = { viewModel.openMangaLibrary() },
                    onImportZip = { viewModel.requestZipPicker() },
                    onQuickConverter = { viewModel.openQuickConverter() },
                    onRecoverFromSslError = { viewModel.recoverFromSslError() },
                    onRetryPage = { viewModel.reloadOrStop() },
                    modifier = if (isShowingMediaTabInViewport && !isFullscreenVideo) {
                        Modifier.padding(
                            start = MEDIA_VIEW_FRAME_SIDE_INSET_DP.dp,
                            end = MEDIA_VIEW_FRAME_SIDE_INSET_DP.dp,
                            top = MEDIA_VIEW_FRAME_TOP_INSET_DP.dp,
                            bottom = MEDIA_VIEW_FRAME_BOTTOM_INSET_DP.dp,
                        )
                    } else {
                        Modifier
                    },
                )

                MediaTabPopupFrameOverlay(
                    visible = isShowingMediaTabInViewport && !isFullscreenVideo,
                    host = if (isShowingMediaTabInViewport) activeMediaHost else lastMediaFrameHost,
                    onSwipeDownToPlayer = returnFromMediaTabToPlayer,
                    isHiddenForMorph = mediaMorphController.isMorphingView,
                    onBoundsChanged = mediaMorphController::updatePopupFrameBounds,
                    onDragMorphProgress = handleMediaDragMorphProgress,
                    onDragMorphCancel = handleMediaDragMorphCancel,
                )
            }

            // Return button lives strictly between the popup frame and the bottom navbar
            // (never overlapping the web page), hidden in fullscreen video and while IME is open.
            MediaTabReturnButton(
                visible = isShowingMediaTabInViewport && !isFullscreenVideo && !isImeOpen,
                isPlaying = mediaState.isPlaying,
                onReturnToMediaMode = returnFromMediaTabToPlayer,
            )

            // Bottom Zone Bars (strictly below WebView; moves above IME when address bar is bottom)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomZoneInsets),
            ) {
                barDesign.bottomBars.forEachIndexed { idx, block ->
                    renderBarBlock(block, true, idx, barDesign.bottomBars.size)
                }
            }
        }

        // Overlay: floating bottom navbar + unified Deck + Circle/Capsule (never resizes GeckoView)
        // Compose the circle/capsule AFTER the bar so the circle is always visible above the navbar top edge.
        val buttonBarIndexInBottom = barDesign.bottomBars.indexOf(BrowserBarBlock.BUTTON_BAR)
        val circleBarTopOffsetDp = when {
            floatBottomBarAsOverlay -> buttonBarHeightDp + 12
            buttonBarIndexInBottom >= 0 -> barDesign.bottomBars
                .drop(buttonBarIndexInBottom)
                .sumOf { barDesign.heightFor(it) }
            else -> 0
        }
        val shouldRenderBottomOverlayBox = floatBottomBarAsOverlay ||
            (canShowMediaOverlay && buttonBarIndexInBottom >= 0)
        if (shouldRenderBottomOverlayBox) {
            val dockBarHidePx = with(density) { (circleBarTopOffsetDp + 36).dp.toPx() }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .zIndex(40f)
                    .windowInsetsPadding(bottomZoneInsets)
                    .graphicsLayer {
                        translationY = bottomBarDockHideProgress * dockBarHidePx
                        alpha = (1f - bottomBarDockHideProgress).coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (floatBottomBarAsOverlay) {
                    renderFloatingButtonBar(true, barDesign.bottomBars.lastIndex, barDesign.bottomBars.size, true)
                }
                if (canShowMediaOverlay && circleBarTopOffsetDp > 0) {
                    com.example.ui.components.FloatingMediaCircleAndCapsuleOverlay(
                        mediaState = mediaState,
                        displayState = floatingMedia.displayState,
                        barHeightDp = circleBarTopOffsetDp,
                        mediaSlotCenterXFraction = measuredMediaSlotCenterFraction ?: mediaSlotCenterFraction,
                        hapticsEnabled = state.settings.smartNavHapticsEnabled,
                        hasLongPressAction = mediaHasLongPress,
                        onTapCircle = { floatingMedia = floatingMedia.onTapCircle() },
                        onLongPressCircle = {
                            if (mediaHasLongPress) executeBrowserAction(mediaLongPressId)
                        },
                        onHideCircle = { floatingMedia = floatingMedia.onHideFromCircle() },
                        onExpandToDeck = { floatingMedia = floatingMedia.onExpandToDeck() },
                        onCollapseToCircle = { floatingMedia = floatingMedia.onCollapse() },
                        onTogglePlayPause = {
                            com.example.media.MediaEventLog.record("TAP", "capsule_play_pause")
                            viewModel.mediaController.togglePlayPause(caller = "capsule")
                        },
                        onSkipPrevious = { viewModel.mediaController.skipPrevious() },
                        onSkipNext = { viewModel.mediaController.skipNext() },
                        onStopMedia = {
                            com.example.media.MediaEventLog.record("TAP", "capsule_stop activeMediaTab=${activeMediaTab?.id}")
                            dropDockFlightState = null
                            dropDockDragState = null
                            if (activeMediaTab != null) {
                                viewModel.returnMediaTabToStrip(pausePlayback = true, selectTab = false)
                            } else {
                                viewModel.mediaController.stop(caller = "capsule")
                            }
                        },
                        thumbnailBitmap = if (activeMediaTab != null) {
                            mediaTabSnapshot ?: mediaState.artworkBitmap
                        } else {
                            null
                        },
                        isCircleHiddenForMorph = mediaMorphController.isCircleHiddenForMorph,
                        isCapsuleHiddenForMorph = mediaMorphController.isCapsuleHiddenForMorph,
                        circleJellyScaleX = mediaMorphController.effects.circleJellyScaleX,
                        circleJellyScaleY = mediaMorphController.effects.circleJellyScaleY,
                        capsuleSquashScaleY = mediaMorphController.effects.capsuleSquashScaleY,
                        onCircleBoundsChanged = mediaMorphController::updateCircleBounds,
                        onCapsuleBoundsChanged = mediaMorphController::updateCapsuleBounds,
                        onCapsuleArtworkBoundsChanged = mediaMorphController::updateCapsuleArtworkBounds,
                        onDragMorphProgress = handleMediaDragMorphProgress,
                        onDragMorphCancel = handleMediaDragMorphCancel,
                    )
                }
            }
        }

        // Animated step-by-step ghost morph layer (zIndex 45f: above navbar 40f, below Drop Dock 95f).
        MediaMorphOverlayHost(
            controller = mediaMorphController,
            mediaState = mediaState,
            fallbackArtwork = morphFallbackArtwork,
            hapticsEnabled = state.settings.smartNavHapticsEnabled,
        )
    }

    // Side tab panel overlay with captured-bitmap blur (never blocks opening or resizes GeckoView)
    var tabsPanelSnapshot by remember { mutableStateOf<Bitmap?>(null) }
    val tabsPanelVisible = state.activeSheet == BrowserSheet.TABS
    LaunchedEffect(tabsPanelVisible, state.activeTabId) {
        if (tabsPanelVisible) {
            viewModel.captureTabSnapshot(state.activeTabId) { bmp ->
                if (tabsPanelVisible) {
                    val prev = tabsPanelSnapshot
                    tabsPanelSnapshot = bmp
                    if (prev != null && prev !== bmp && !prev.isRecycled) {
                        prev.recycle()
                    }
                } else if (bmp != null && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }
        val outerCircleBarTopOffsetDp = when {
            floatBottomBarAsOverlay -> buttonBarHeightDp + 12
            barDesign.bottomBars.contains(BrowserBarBlock.BUTTON_BAR) -> barDesign.bottomBars
                .drop(barDesign.bottomBars.indexOf(BrowserBarBlock.BUTTON_BAR))
                .sumOf { barDesign.heightFor(it) }
            else -> buttonBarHeightDp + 12
        }
        val incognitoBubbleLabel = stringResource(
            if (state.isIncognitoMode) {
                R.string.tabs_panel_bubble_normal_mode
            } else {
                R.string.tabs_panel_bubble_incognito
            },
        )
        TabsSidePanelOverlay(
            visible = tabsPanelVisible,
            side = state.settings.tabsPanelSide,
            snapshot = tabsPanelSnapshot,
            bottomBarOffsetDp = outerCircleBarTopOffsetDp.coerceAtLeast(buttonBarHeightDp + 12),
            tabs = state.tabs,
            tabGroups = state.tabGroups,
            tabSheetEntries = state.tabSheetEntries,
            activeTabId = state.activeTabId,
            initialOrganizeMode = openTabsSheetInGroupOrganizer,
            confirmBeforeExitingGroup = state.settings.confirmBeforeExitingGroup,
            mediaButtonBoundsInWindow = mediaButtonBounds,
            isIncognitoMode = state.isIncognitoMode,
            onDropDockDragStart = { tab, pointer ->
                com.example.media.MediaEventLog.record(
                    "DROP_DOCK",
                    "panel_start tab=${tab.id} movable=${com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)}",
                )
                dropDockFlightState = null
                dropDockDragState = DropDockDragState(
                    tab = tab,
                    pointerInWindow = pointer,
                    source = DropDockSource.TABS_PANEL,
                    isMediaAllowed = hasMediaButtonOnBar,
                    allowCloseZone = false,
                )
                viewModel.captureTabSnapshot(tab.id) { bmp ->
                    if (bmp != null) {
                        dropDockDragState = dropDockDragState?.let { cur ->
                            if (cur.tab.id == tab.id) cur.copy(snapshot = bmp) else cur
                        }
                    }
                }
            },
            onDropDockDragMove = { pointer, deltaX ->
                dropDockDragState = dropDockDragState?.copy(
                    pointerInWindow = pointer,
                    lastDeltaX = deltaX,
                )
            },
            onDropDockDragEnd = { tab, pointer ->
                handleDropDockDragEnd(tab, pointer, false, hasMediaButtonOnBar)
            },
            onDropDockDragCancel = {
                com.example.media.MediaEventLog.record("DROP_DOCK", "panel_cancel")
                dropDockDragState = null
            },
            extraBubble = com.example.ui.components.TabsPanelExtraBubble(
                label = incognitoBubbleLabel,
                icon = {
                    Icon(
                        imageVector = if (state.isIncognitoMode) {
                            Icons.Rounded.Home
                        } else {
                            com.example.browser.IncognitoGhostIcon
                        },
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                },
                containerColor = if (state.isIncognitoMode) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    Color(0xFF191E25)
                },
                contentColor = if (state.isIncognitoMode) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    Color(0xFF8AA1BC)
                },
                testTag = "tabs_panel_bubble_incognito",
                onClick = {
                    viewModel.closeSheet()
                    triggerModeSwitch(!state.isIncognitoMode)
                },
            ),
            onSelectTab = { viewModel.switchTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onNewTab = { viewModel.openNewTab() },
            onToggleGroupExpanded = { viewModel.toggleTabGroupExpanded(it) },
            onRenameGroup = { gid, title -> viewModel.renameTabGroup(gid, title) },
            onUngroup = { viewModel.ungroupTabs(it) },
            onCloseGroup = { viewModel.closeTabGroup(it) },
            onReorderTab = { tabId, targetIndex ->
                val targetGroupId = state.tabs
                    .sortedBy { it.position }
                    .getOrNull(targetIndex)
                    ?.groupId
                viewModel.reorderTabToIndex(tabId, targetIndex, targetGroupId)
            },
            onCreateGroupWithTabs = { title, tabIds -> viewModel.createGroupWithTabs(title, tabIds) },
            onAddTabToGroup = { tabId, groupId -> viewModel.addTabToGroup(tabId, groupId) },
            onSaveOrganizedWorkspace = { organized -> viewModel.saveOrganizedTabWorkspace(organized) },
            onConsumedInitialOrganizeMode = { viewModel.clearGroupOrganizerLaunchFlag() },
            canPlayInMediaPlayer = hasMediaButtonOnBar,
            onPlayInMediaPlayer = startMoveTabToMediaPlayer,
            onCloseAnimationFinished = {
                tabsPanelSnapshot?.let { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
                tabsPanelSnapshot = null
            },
            onDismiss = { viewModel.closeSheet() },
        )

    when (state.activeSheet) {
        BrowserSheet.NONE -> Unit

        BrowserSheet.TABS -> Unit

        BrowserSheet.MENU -> Unit

        BrowserSheet.SHIELD -> ShieldDetailsSheet(
            currentUrl = activeUrl,
            isGlobalAdBlockEnabled = state.settings.globalAdBlockEnabled,
            isSiteAdBlockEnabled = state.isAdBlockEnabledForCurrentSite,
            blockedAdsCount = state.activeLiveState.blockedAdCount,
            blockedPopupsCount = state.activeLiveState.blockedPopupCount,
            onToggleSiteAdBlock = { enabled -> viewModel.toggleSiteAdBlock(enabled) },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.BOOKMARKS -> BookmarksBottomSheet(
            bookmarks = state.bookmarks,
            bookmarkFolders = state.bookmarkFolders,
            onOpenInCurrentTab = { url ->
                activeTab?.let { viewModel.navigateTab(it.id, url) }
            },
            onOpenInNewTab = { url -> viewModel.openNewTab(url) },
            onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
            onMoveBookmark = { bookmarkId, folderId ->
                viewModel.moveBookmarkToFolder(bookmarkId, folderId)
            },
            onCreateFolder = { name, parentId ->
                viewModel.createBookmarkFolder(name, parentId)
            },
            onRenameFolder = { folderId, newName ->
                viewModel.renameBookmarkFolder(folderId, newName)
            },
            onDeleteFolder = { folderId ->
                viewModel.deleteBookmarkFolder(folderId)
            },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.HISTORY -> HistoryBottomSheet(
            history = state.history,
            onOpenUrl = { url ->
                activeTab?.let { viewModel.navigateTab(it.id, url) }
            },
            onDeleteEntry = { id -> viewModel.deleteHistoryEntry(id) },
            onClearAllHistory = { viewModel.clearHistory() },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.DOWNLOADS -> DownloadsBottomSheet(
            downloads = state.downloads,
            onOpenDownload = { item -> viewModel.openDownloadedFile(item) },
            onRemoveRecord = { id -> viewModel.removeDownloadRecord(id) },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.SETTINGS -> BrowserSettingsSheetHost(
            viewModel = viewModel,
            settings = state.settings,
            adFilterState = adFilterState,
            customBlockRules = customBlockRules,
            directoryHealth = directoryHealth,
            blockingLogEntries = blockingLogEntries,
            backupBindings = backupSectionBindings,
        )

        BrowserSheet.MENU_ICONS -> CustomLayoutScreen(
            config = state.settings.customLayoutConfig,
            onUpdateConfig = { next -> viewModel.saveCustomLayoutConfig(next) },
            onResetDefault = {},
            onBack = { viewModel.openSheet(BrowserSheet.SETTINGS) },
            menuOnly = true,
            menuVisibleCount = state.settings.menuVisibleCount,
            menuAppearance = {
                com.example.ui.components.MenuAppearancePanel(
                    style = state.settings.menuStyle,
                    visibleCount = state.settings.menuVisibleCount,
                    animationEnabled = state.settings.menuAnimationEnabled,
                    speed = state.settings.menuAnimationSpeed,
                    menuActionIds = state.settings.customLayoutConfig.menuIds,
                    menuLeftActionIds = state.settings.customLayoutConfig.menuLeftIds,
                    menuRightActionIds = state.settings.customLayoutConfig.menuRightIds,
                    rightVisibleCount = state.settings.menuRightVisibleCount,
                    onSelectRightVisibleCount = { viewModel.setMenuRightVisibleCount(it) },
                    onSelectStyle = { viewModel.setMenuStyle(it) },
                    onSelectVisibleCount = { viewModel.setMenuVisibleCount(it) },
                    onToggleAnimation = { viewModel.setMenuAnimationEnabled(it) },
                    onSelectSpeed = { viewModel.setMenuAnimationSpeed(it) },
                )
            },
        )

        BrowserSheet.CUSTOM_LAYOUT -> CustomLayoutScreen(
            config = state.settings.customLayoutConfig,
            activeProfileId = state.settings.activeNavProfileId,
            profilesConfig = state.settings.navProfilesConfig,
            hapticsEnabled = state.settings.smartNavHapticsEnabled,
            showHoldProgressIndicator = state.settings.smartNavShowHoldIndicator,
            processWidgetDisplayMode = state.settings.processWidgetDisplayMode,
            onSelectProfile = { profileId -> viewModel.selectNavProfile(profileId) },
            onRestoreProfileDefault = { profileId -> viewModel.restoreNavProfileDefault(profileId) },
            onToggleHaptics = { enabled -> viewModel.setSmartNavHapticsEnabled(enabled) },
            onToggleHoldIndicator = { enabled -> viewModel.setSmartNavShowHoldIndicator(enabled) },
            onSelectProcessWidgetMode = { mode -> viewModel.setProcessWidgetDisplayMode(mode) },
            onUpdateConfig = { next -> viewModel.saveCustomLayoutConfig(next) },
            onResetDefault = { viewModel.resetCustomLayoutConfig() },
            onBack = { viewModel.openSheet(BrowserSheet.SETTINGS) },
        )

        BrowserSheet.CUSTOM_DESIGN -> CustomDesignScreen(
            initialConfig = state.settings.barDesignConfig,
            deleteZoneSide = state.settings.deleteZoneSide,
            deleteZoneWidthDp = state.settings.deleteZoneWidthDp,
            onSelectDeleteZoneSide = { side -> viewModel.setDeleteZoneSide(side) },
            onSelectDeleteZoneWidthDp = { widthDp -> viewModel.setDeleteZoneWidthDp(widthDp) },
             notificationAnimationStyle = state.settings.notificationAnimationStyle,
             onSelectNotificationAnimationStyle = { style -> viewModel.setNotificationAnimationStyle(style) },
            onSave = { next ->
                viewModel.saveBarDesignConfig(next)
                viewModel.openSheet(BrowserSheet.SETTINGS)
            },
            onCancel = { viewModel.openSheet(BrowserSheet.SETTINGS) },
        )

        BrowserSheet.PROCESS_CENTER -> com.example.ui.components.ProcessCenterScreen(
            processCenter = viewModel.processCenter,
            state = processCenterState,
            settings = state.settings,
            onClose = { viewModel.closeSheet() },
            onClearFinishedHistory = { viewModel.clearFinishedProcessHistory() },
        )

        BrowserSheet.EXTENSIONS -> com.example.extensions.ExtensionManagerScreen(
            manager = viewModel.extensionManager,
            onBack = { viewModel.closeSheet() },
            onOpenUrlInBrowser = { url ->
                viewModel.closeSheet()
                viewModel.openNewTab(url)
            },
            showGlobalDialogs = false,
        )
    }

    snackbarFolderPicker?.let { (bookmarkId, currentFolderId, bookmarkTitle) ->
        com.example.ui.components.BookmarkFolderPickerDialog(
            folders = state.bookmarkFolders,
            currentFolderId = currentFolderId,
            bookmarkTitle = bookmarkTitle,
            onSelectFolder = { targetFolderId ->
                viewModel.moveBookmarkToFolder(bookmarkId, targetFolderId)
            },
            onCreateFolder = { name, parentId ->
                viewModel.createBookmarkFolder(name, parentId)
            },
            onDismiss = { snackbarFolderPicker = null },
        )
    }

    var orbitMenuSnapshot by remember { mutableStateOf<Bitmap?>(null) }
    val orbitMenuVisible = state.activeSheet == BrowserSheet.MENU
    LaunchedEffect(orbitMenuVisible, state.activeTabId) {
        if (orbitMenuVisible) {
            viewModel.captureTabSnapshot(state.activeTabId) { bmp ->
                if (orbitMenuVisible) {
                    val prev = orbitMenuSnapshot
                    orbitMenuSnapshot = bmp
                    if (prev != null && prev !== bmp && !prev.isRecycled) {
                        prev.recycle()
                    }
                } else if (bmp != null && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }
    val orbitDownloadsSummary = remember(state.downloads) {
        com.example.browser.MenuActionDiscovery.computeDownloadsSummary(state.downloads)
    }
    val orbitProcessActiveCount = remember(processCenterState) {
        processCenterState.activeJobs.size
    }
    val orbitMangaDoneCount = remember(mangaState.pageTasks) {
        mangaState.pageTasks.count { it.status == PageTaskStatus.SUCCEEDED }
    }
    val orbitBarOffsetDp = when {
        floatBottomBarAsOverlay -> buttonBarHeightDp + 12
        barDesign.bottomBars.contains(BrowserBarBlock.BUTTON_BAR) -> barDesign.bottomBars
            .drop(barDesign.bottomBars.indexOf(BrowserBarBlock.BUTTON_BAR))
            .sumOf { barDesign.heightFor(it) }
        else -> buttonBarHeightDp + 12
    }

    BrowserMenuSheet(
        visible = orbitMenuVisible,
        menuStyle = state.settings.menuStyle,
        menuVisibleCount = state.settings.menuVisibleCount,
        menuAnimationEnabled = state.settings.menuAnimationEnabled,
        menuAnimationSpeed = state.settings.menuAnimationSpeed,
        menuActionIds = customLayout.menuIds,
        menuLeftActionIds = customLayout.menuLeftIds,
        menuRightActionIds = customLayout.menuRightIds,
        menuRightVisibleCount = state.settings.menuRightVisibleCount,
        currentUrl = activeUrl,
        isBookmarked = state.isCurrentPageBookmarked,
        isDesktopMode = activeTab?.isDesktopMode ?: false,
        isGlobalAdBlockEnabled = state.settings.globalAdBlockEnabled,
        isSiteAdBlockEnabled = state.isAdBlockEnabledForCurrentSite,
        blockedAdsCount = state.activeLiveState.blockedAdCount,
        blockedPopupsCount = state.activeLiveState.blockedPopupCount,
        mangaJobActive = mangaState.isJobActiveInBackground,
        mangaDoneCount = orbitMangaDoneCount,
        mangaTotalCount = mangaState.pageTasks.size,
        processActiveCount = orbitProcessActiveCount,
        downloadsSummary = orbitDownloadsSummary,
        unseenNewActionIds = state.settings.unseenNewMenuActionIds,
        snapshot = orbitMenuSnapshot,
        menuButtonBoundsInWindow = menuButtonBounds,
        bottomBarOffsetDp = orbitBarOffsetDp,
        onMarkActionSeen = { id -> viewModel.markMenuActionSeen(id) },
        onSaveMenuGridOrder = { gridIds -> viewModel.saveMenuGridOrder(gridIds) },
        onCloseAnimationFinished = {
            orbitMenuSnapshot?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            orbitMenuSnapshot = null
        },
        onExecuteAction = executeBrowserAction,
        onAddCurrentBookmark = { viewModel.addBookmarkForCurrentPage() },
        onToggleGlobalAdBlock = { enabled -> viewModel.setGlobalAdBlockEnabled(enabled) },
        onToggleSiteAdBlock = { enabled -> viewModel.toggleSiteAdBlock(enabled) },
        onOpenShieldDetails = { viewModel.openSheet(BrowserSheet.SHIELD) },
        onDismiss = { viewModel.closeSheet() },
        onToggleDesktopMode = { viewModel.toggleDesktopMode() },
        onShowMessage = { message ->
            pendingHeaderMessages.add(BrowserUiEvent.ShowMessage(message))
        },
    )

    if (libraryState.isLibraryOpen) {
        MangaLibraryScreen(
            state = libraryState,
            isGridView = state.settings.libraryGridView,
            onToggleViewMode = { grid -> viewModel.setLibraryGridView(grid) },
            quickConverterState = quickConverterState,
            seriesEditState = seriesEditState,
            cbzReformatState = cbzReformatState,
            reFixState = reFixState,
            directoryDialogState = directoryDialogState,
            isBackEnabled = !readerState.isOpen &&
                !excluderViewerState.isOpen &&
                !duplicateScannerState.isOpen &&
                !enhancerState.isCenterOpen,
            onClose = { viewModel.libraryCoordinator.closeLibrary() },
            onSearchQueryChange = { q -> viewModel.libraryCoordinator.updateSearchQuery(q) },
            onToggleSeriesExpanded = { folderKey ->
                viewModel.libraryCoordinator.toggleSeriesExpanded(folderKey)
            },
            onUpdateListScrollPosition = { index, offset ->
                viewModel.libraryCoordinator.updateListScrollPosition(index, offset)
            },
            onUpdateGridScrollPosition = { index, offset ->
                viewModel.libraryCoordinator.updateGridScrollPosition(index, offset)
            },
            onSelectGridSeries = { folderKey ->
                viewModel.libraryCoordinator.selectGridSeries(folderKey)
            },
            onSelectDirectory = { entryId ->
                val selectedEntry = libraryState.directories.firstOrNull { it.id == entryId }
                if (selectedEntry?.defaultKind == com.example.manga.DefaultDirectoryKind.EXCLUDER_MANGA) {
                    viewModel.openExcluderViewer()
                } else {
                    viewModel.libraryCoordinator.selectDirectory(entryId)
                }
            },
            onAddDirectoryClick = { viewModel.requestAddLibraryDirectory() },
            onEditDirectoryClick = { entry -> viewModel.openEditDirectoryDialog(entry) },
            onRemoveDirectoryClick = { entry -> viewModel.requestRemoveDirectory(entry) },
            onUpdateAddDirectoryName = { name -> viewModel.updateAddDirectoryName(name) },
            onConfirmAddDirectory = { viewModel.confirmAddLibraryDirectory() },
            onUpdateEditDirectoryName = { name -> viewModel.updateEditDirectoryName(name) },
            onToggleEditDirectoryLocked = { locked -> viewModel.toggleEditDirectoryLocked(locked) },
            onPickEditDirectoryFolder = { entryId -> viewModel.requestPickFolderForEditDirectory(entryId) },
            onSaveEditedDirectory = { viewModel.saveEditedDirectory() },
            onConfirmRemoveDirectory = { entryId -> viewModel.confirmRemoveDirectory(entryId) },
            onDismissDirectoryDialog = { viewModel.dismissDirectoryDialog() },
            onChooseFolder = { viewModel.requestFolderForSelectedDirectory() },
            onRefresh = { viewModel.libraryCoordinator.refreshLibrary() },
            onImportZipClick = { viewModel.requestZipPicker() },
            onQuickConverterClick = { viewModel.openQuickConverter() },
            onCbzReformatClick = { viewModel.openCbzReformat() },
            onReFixClick = { viewModel.openReFix() },
            onExcluderViewerClick = { viewModel.openExcluderViewer() },
            onCompareAndDeleteClick = { viewModel.openCompareAndDelete() },
            onDuplicateScannerClick = {
                viewModel.duplicateScannerCoordinator.open(
                    initialTab = com.example.manga.DuplicateManagerTab.DUPLICATES_IN_PATH,
                )
            },
            onQuickMoveFailedClick = { viewModel.openQuickMoveFailed() },
            onToggleSelectionMode = { viewModel.libraryCoordinator.toggleSelectionMode() },
            onExitSelectionMode = { viewModel.libraryCoordinator.exitSelectionMode() },
            onToggleChapterSelection = { ch -> viewModel.libraryCoordinator.toggleChapterSelection(ch) },
            onToggleSelectAllCbz = { viewModel.libraryCoordinator.toggleSelectAllCbzChapters() },
            onMoveSelectedClick = { viewModel.openMoveSelectedCbz() },
            onCasSelectedClick = { viewModel.openCasSelectedCbz() },
            onEnhanceSelectedClick = { viewModel.openEnhanceSelectedCbz() },
            compareAndDeleteActiveInBackground = duplicateScannerState.isJobActiveInBackground ||
                compareAndDeleteState.isJobActiveInBackground,
            onReopenCompareAndDelete = {
                if (compareAndDeleteState.isJobActiveInBackground && !duplicateScannerState.isJobActiveInBackground) {
                    viewModel.duplicateScannerCoordinator.reopen()
                    viewModel.duplicateScannerCoordinator.selectTab(
                        com.example.manga.DuplicateManagerTab.COMPARE_WITH_LIBRARY,
                    )
                } else {
                    viewModel.duplicateScannerCoordinator.reopen()
                }
            },
            quickMoveFailedActiveInBackground = quickMoveFailedState.isJobActiveInBackground,
            onReopenQuickMoveFailed = { viewModel.quickMoveFailedCoordinator.reopen() },
            enhancerActiveInBackground = enhancerState.isEnhancing,
            enhancerStatusText = enhancerState.activeStageText,
            enhancerAwaitingApprovalCount = enhancerState.awaitingApprovalCount,
            onOpenEnhancementCenter = { viewModel.openEnhancementCenter() },
            onReopenSeriesEdit = { viewModel.seriesEditCoordinator.reopenSheet() },
            onEditSeries = { group -> viewModel.openEditSeries(group) },
            onOpenChapter = { chapter, seriesChapters ->
                viewModel.libraryCoordinator.openChapterToRead(chapter, seriesChapters)
            },
            onEditChapterInfo = { chapter ->
                viewModel.openEditCbzInfo(chapter)
            },
        )
    }

    // Compare & Delete is now consolidated inside DuplicateScannerDialog (Duplicate Manager).

    pendingExtensionPrompt?.let { prompt ->
        com.example.extensions.ExtensionPermissionPromptDialog(
            prompt = prompt,
            onApprove = { viewModel.extensionManager.resolvePermissionPrompt(true) },
            onDeny = { viewModel.extensionManager.resolvePermissionPrompt(false) },
        )
    }

    activeExtensionPopup?.let { popup ->
        com.example.extensions.ExtensionPopupDialog(
            popup = popup,
            onDismiss = { viewModel.extensionManager.closePopup() },
        )
    }

    BrowserOverlayDialogs(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
        backupHostController = backupHostController,
        onShowHeaderMessage = { message ->
            pendingHeaderMessages.add(BrowserUiEvent.ShowMessage(message))
        },
    )

    // Unified Drop Dock overlay (zIndex 95f: above navbar, floating media circle, and tabs panel;
    // below dialogs and BlackHoleModeTransitionOverlay at zIndex 120f).
    DropDockOverlay(
        dragState = dropDockDragState,
        flightState = dropDockFlightState,
        isIncognitoMode = state.isIncognitoMode,
        isStripAtBottom = isStripAtBottom,
        bottomStripOffsetDp = stripBottomOffsetDp,
        stripBoundsInWindow = stripBounds,
        mediaPadAllowed = if (dropDockDragState?.source == DropDockSource.TABS_PANEL) {
            hasMediaButtonOnBar
        } else {
            canDropMediaFromStrip
        },
        shakeTriggerKey = dropDockShakeKey,
        hapticsEnabled = state.settings.smartNavHapticsEnabled,
        animationsEnabled = true,
        deleteZoneSide = state.settings.deleteZoneSide,
        deleteZoneWidthDp = state.settings.deleteZoneWidthDp,
        onBoundsChanged = { bounds -> dropDockBounds = bounds },
        onFlightFinished = { finished ->
            dropDockFlightState = null
            dropDockDragState = null
            when (finished) {
                is DropDockFlightState.SuckIntoModePad -> {
                    viewModel.moveTabToMode(
                        tabId = finished.tab.id,
                        toIncognito = finished.toIncognito,
                        switchToTargetMode = false,
                    )
                    incognitoHeaderNotice =
                        if (finished.toIncognito) tabMovedToIncognitoMessage else tabMovedToNormalMessage
                    notificationModeEffectSequence++
                }
                is DropDockFlightState.SuckIntoMediaPad -> {
                    com.example.media.MediaEventLog.record(
                        "DROP_DOCK",
                        "media_flight_finished tab=${finished.tab.id}",
                    )
                    pendingExpandDeckForTabId = finished.tab.id
                    viewModel.moveTabToMediaPlayer(finished.tab.id, finished.snapshot)
                }
                is DropDockFlightState.CloseFallFade -> {
                    // Tab was already closed immediately on release; particles are visual-only.
                }
                is DropDockFlightState.ReturnToStrip -> {
                    com.example.media.MediaEventLog.record("DROP_DOCK", "return_finished")
                    viewModel.returnMediaTabToStrip(pausePlayback = false, selectTab = false)
                }
            }
        },
    )

    // Full-screen Black Hole mode-switch transition (~1.3s)
    com.example.ui.components.BlackHoleModeTransitionOverlay(
        transition = blackHoleTransition,
        onCommitSwitch = { targetIncognito ->
            viewModel.switchMode(targetIncognito)
        },
        onFinished = { finished ->
            val targetAfterSwitch = finished.targetIncognito
            finished.oldSnapshot?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            blackHoleTransition = null
            // Route mode changes through the same top Header Notification capsule.
            incognitoHeaderNotice = if (targetAfterSwitch) {
                tabMovedToIncognitoMessage
            } else {
                tabMovedToNormalMessage
            }
            notificationModeEffectSequence++
        },
    )

    notificationModeEffectTarget?.let { target ->
        com.example.ui.components.NotificationModeSwitchEffectOverlay(
            animationStyle = state.settings.notificationAnimationStyle,
            targetIncognito = target,
            triggerKey = notificationModeEffectSequence,
            onFinished = { notificationModeEffectTarget = null },
        )
    }

    // Phase 4.2: Full-screen search overlay animated to 12dp from top (works from Home and open pages).
    if (showSearchOverlay) {
        val initialQuery = if (UrlUtils.isHomeUrl(activeUrl)) "" else activeUrl
        com.example.ui.components.SearchTopOverlay(
            initialQuery = initialQuery,
            onSubmit = { query ->
                showSearchOverlay = false
                if (query.isNotBlank()) {
                    viewModel.submitOmnibox(query)
                }
            },
            onDismiss = { showSearchOverlay = false },
        )
    }
}
@Composable
private fun BrowserOverlayDialogs(
    viewModel: BrowserViewModel,
    snackbarHostState: SnackbarHostState,
    backupHostController: com.example.ui.components.BackupHostController,
    onShowHeaderMessage: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mangaState by viewModel.mangaState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val seriesPresets by viewModel.seriesPresets.collectAsStateWithLifecycle()
    val mangaTags by viewModel.mangaTags.collectAsStateWithLifecycle()
    val quickConverterState by viewModel.quickConverterState.collectAsStateWithLifecycle()
    val seriesEditState by viewModel.seriesEditState.collectAsStateWithLifecycle()
    val cbzReformatState by viewModel.cbzReformatState.collectAsStateWithLifecycle()
    val reFixState by viewModel.reFixState.collectAsStateWithLifecycle()
    val excluderViewerState by viewModel.excluderViewerState.collectAsStateWithLifecycle()
    val compareAndDeleteState by viewModel.compareAndDeleteState.collectAsStateWithLifecycle()
    val quickMoveFailedState by viewModel.quickMoveFailedState.collectAsStateWithLifecycle()
    val seriesMoveCasState by viewModel.seriesMoveCasState.collectAsStateWithLifecycle()
    val enhancerState by viewModel.enhancerState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val duplicateScannerState by viewModel.duplicateScannerState.collectAsStateWithLifecycle()
    val longPressTarget by viewModel.longPressTarget.collectAsStateWithLifecycle()
    val directoryDialogState by viewModel.directoryDialogState.collectAsStateWithLifecycle()
    val directoryHealth by viewModel.directoryHealth.collectAsStateWithLifecycle()
    val backupNeedsRootFolder by viewModel.backupNeedsRootFolder.collectAsStateWithLifecycle()
    val autoStartInitialPreparation by viewModel.autoStartInitialPreparation.collectAsStateWithLifecycle()
    val showInitialSetup by viewModel.showInitialSetup.collectAsStateWithLifecycle()
    val adFilterState by viewModel.adFilterState.collectAsStateWithLifecycle()
    val runtimeReady by com.example.browser.engine.GeckoRuntimeProvider.runtimeReadyFlow.collectAsStateWithLifecycle()
    val bridgeReady by com.example.browser.engine.GeckoRuntimeProvider.bridgeReadyFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val copiedLinkMsg = androidx.compose.ui.res.stringResource(R.string.long_press_copied_msg)

    QuickMoveFailedDialog(
        state = quickMoveFailedState,
        onConfirmMove = { viewModel.quickMoveFailedCoordinator.confirmMoveFailedFiles() },
        onDismiss = { viewModel.quickMoveFailedCoordinator.close() },
        onCancelActive = {
            if (quickMoveFailedState.isMoving) {
                viewModel.quickMoveFailedCoordinator.cancelActiveMove()
            } else {
                viewModel.quickMoveFailedCoordinator.cancelActiveScan()
            }
        },
    )

    if (enhancerState.isCenterOpen) {
        com.example.ui.components.EnhancementCenterScreen(
            state = enhancerState,
            onClose = { viewModel.mangaEnhancementManager.closeCenter() },
            onRefreshCapabilities = { viewModel.mangaEnhancementManager.refreshCapabilities() },
            onSelectPreset = { preset -> viewModel.mangaEnhancementManager.selectPreset(preset) },
            onSelectEngine = { engine -> viewModel.mangaEnhancementManager.selectEngine(engine) },
            onSelectModel = { modelId -> viewModel.mangaEnhancementManager.selectModel(modelId) },
            onUpdateConfig = { transform -> viewModel.mangaEnhancementManager.updateConfig(transform) },
            onDownloadModel = { modelId -> viewModel.mangaEnhancementManager.downloadModel(modelId) },
            onPauseModelDownload = { modelId -> viewModel.mangaEnhancementManager.pauseModelDownload(modelId) },
            onCancelModelDownload = { modelId -> viewModel.mangaEnhancementManager.cancelModelDownload(modelId) },
            onDeleteModel = { modelId -> viewModel.mangaEnhancementManager.deleteModel(modelId) },
            onStartEnhancement = { viewModel.mangaEnhancementManager.enqueueSelectedChapters() },
            onCancelCandidateJob = { id -> viewModel.mangaEnhancementManager.cancelJobForCandidate(id) },
            onOpenPreview = { cand -> viewModel.mangaEnhancementManager.openPreview(cand) },
            onDismissPreview = { viewModel.mangaEnhancementManager.dismissPreview() },
            onApproveReplace = { cand -> viewModel.mangaEnhancementManager.approveReplaceOriginal(cand) },
            onKeepOriginal = { cand -> viewModel.mangaEnhancementManager.keepOriginal(cand) },
            onDismissCandidate = { id -> viewModel.mangaEnhancementManager.dismissCandidate(id) },
            onOpenProcessCenter = {
                viewModel.mangaEnhancementManager.closeCenter()
                viewModel.openProcessCenter()
            },
            onDismissStatusMessage = { viewModel.mangaEnhancementManager.clearStatusMessage() },
        )
    }

    SeriesMoveCasDialogs(
        state = seriesMoveCasState,
        onConfirmMoveFolder = { folder ->
            viewModel.seriesMoveCasCoordinator.confirmMoveToExistingFolder(folder)
        },
        onSelectCasRoot = { uri -> viewModel.seriesMoveCasCoordinator.selectCasRoot(uri) },
        onUpdateCasSeriesName = { name -> viewModel.seriesMoveCasCoordinator.updateCasSeriesName(name) },
        onConfirmCas = { allowMerge -> viewModel.seriesMoveCasCoordinator.confirmCreateAsSeries(allowMerge) },
        onResolveConflict = { action, applyAll ->
            viewModel.seriesMoveCasCoordinator.resolveConflict(action, applyAll)
        },
        onDismiss = { viewModel.seriesMoveCasCoordinator.dismissDialogs() },
        onDismissSummary = { viewModel.seriesMoveCasCoordinator.dismissSummary() },
        onOpenSafFolderPicker = { viewModel.requestAddLibraryDirectory() },
        onConfirmCasWithDuplicates = {
            viewModel.seriesMoveCasCoordinator.confirmCreateAsSeries(
                allowMergeExisting = false,
                allowProceedWithDuplicates = true,
            )
        },
        onDismissCasDuplicateWarning = {
            viewModel.seriesMoveCasCoordinator.dismissCasDuplicateWarning()
        },
        onDismissPostCasPrompt = {
            viewModel.seriesMoveCasCoordinator.dismissPostCasPrompt()
        },
        onOpenDuplicateScanner = {
            viewModel.duplicateScannerCoordinator.open()
        },
        onDeleteSourceAfterCasChange = { enabled ->
            viewModel.seriesMoveCasCoordinator.setDeleteSourceAfterCas(enabled)
        },
    )

    if (duplicateScannerState.isOpen) {
        com.example.ui.components.DuplicateScannerDialog(
            state = duplicateScannerState,
            compareState = compareAndDeleteState,
            onDismiss = { viewModel.duplicateScannerCoordinator.dismiss() },
            onRescan = { viewModel.duplicateScannerCoordinator.openAndScan(forceRescan = true) },
            onCancelScan = { viewModel.duplicateScannerCoordinator.cancelActiveScan() },
            onSelectTab = { tab -> viewModel.duplicateScannerCoordinator.selectTab(tab) },
            onSelectCategoryFilter = { category ->
                viewModel.duplicateScannerCoordinator.setCategoryFilter(category)
            },
            onAutoSelect = { viewModel.duplicateScannerCoordinator.runAutoSelect() },
            onClearSelection = { viewModel.duplicateScannerCoordinator.clearSelection() },
            onKeepItem = { id, group ->
                viewModel.duplicateScannerCoordinator.keepOnlyInGroup(id, group)
            },
            onToggleDeleteSelection = { id, group ->
                viewModel.duplicateScannerCoordinator.toggleDeleteSelection(id, group)
            },
            onOpenPreview = { group -> viewModel.duplicateScannerCoordinator.openPreview(group) },
            onDismissPreview = { viewModel.duplicateScannerCoordinator.dismissPreview() },
            onConfirmDeleteSelected = {
                viewModel.duplicateScannerCoordinator.deleteSelectedDuplicates()
            },
            onDismissDeleteSummary = {
                viewModel.duplicateScannerCoordinator.clearDeleteSummary()
            },
            onCompareStartOrRescan = { viewModel.compareAndDeleteCoordinator.openAndStartScan(forceRescan = true) },
            onCompareSelectFilter = { filter -> viewModel.compareAndDeleteCoordinator.selectFilter(filter) },
            onCompareToggleSelect = { item -> viewModel.compareAndDeleteCoordinator.toggleSelectItem(item) },
            onCompareToggleSelectAllExact = { viewModel.compareAndDeleteCoordinator.toggleSelectAllExact() },
            onComparePreviewItem = { item -> viewModel.compareAndDeleteCoordinator.openPreview(item) },
            onCompareDismissPreview = { viewModel.compareAndDeleteCoordinator.dismissPreview() },
            onCompareRequestDelete = { viewModel.compareAndDeleteCoordinator.requestDeleteSelected() },
            onCompareConfirmDelete = { viewModel.compareAndDeleteCoordinator.confirmDeleteSelectedVerifiedSources() },
            onCompareDismissDeleteConfirm = { viewModel.compareAndDeleteCoordinator.dismissDeleteConfirm() },
            onCompareDismissDeleteSummary = { viewModel.compareAndDeleteCoordinator.dismissDeleteSummary() },
            onCompareCancelActive = {
                if (compareAndDeleteState.isDeleting) {
                    viewModel.compareAndDeleteCoordinator.cancelActiveDelete()
                } else {
                    viewModel.compareAndDeleteCoordinator.cancelActiveScan()
                }
            },
        )
    }

    if (mediaState.isExpandedSheetOpen) {
        com.example.ui.components.BrowserMediaPlayerSheet(
            state = mediaState,
            onDismiss = { viewModel.mediaController.closeExpandedSheet() },
            onTogglePlayPause = { viewModel.mediaController.togglePlayPause() },
            onSeekTo = { pos -> viewModel.mediaController.seekTo(pos) },
            onSkipPrevious = { viewModel.mediaController.skipPrevious() },
            onSkipNext = { viewModel.mediaController.skipNext() },
            onSetSpeed = { speed -> viewModel.mediaController.setSpeed(speed) },
            onStop = { viewModel.mediaController.stop() },
            onOpenSourceTab = { tabId ->
                viewModel.mediaController.closeExpandedSheet()
                viewModel.switchTab(tabId)
            },
            onPlayQueueItem = { idx -> viewModel.mediaController.playQueueItemAt(idx) },
        )
    }

    if (excluderViewerState.isOpen) {
        ExcluderMangaViewerScreen(
            state = excluderViewerState,
            isBackEnabled = !readerState.isOpen && !reFixState.isSheetOpen,
            onCloseOrBack = { viewModel.excluderViewerCoordinator.navigateBackOrClose() },
            onRefresh = { viewModel.excluderViewerCoordinator.refreshCurrentFolder() },
            onNavigateBreadcrumb = { idx ->
                viewModel.excluderViewerCoordinator.navigateToBreadcrumb(idx)
            },
            onOpenSubfolder = { item ->
                viewModel.excluderViewerCoordinator.openSubfolder(item)
            },
            onSelectFilter = { filter ->
                viewModel.excluderViewerCoordinator.setFilter(filter)
            },
            onShowDetails = { item ->
                viewModel.excluderViewerCoordinator.showItemDetails(item)
            },
            onDismissDetails = { viewModel.excluderViewerCoordinator.dismissItemDetails() },
            onPreviewImage = { item ->
                viewModel.excluderViewerCoordinator.previewImageFile(item)
            },
            onDismissImagePreview = {
                viewModel.excluderViewerCoordinator.dismissImagePreview()
            },
            onOpenReadableFile = { item ->
                viewModel.excluderViewerCoordinator.buildChapterItemForReader(item)?.let { ch ->
                    viewModel.libraryCoordinator.openChapterToRead(ch, listOf(ch))
                }
            },
            onRunReFix = { viewModel.openReFix() },
            onRequestDelete = { item ->
                viewModel.excluderViewerCoordinator.requestDeleteItem(item)
            },
            onConfirmDelete = {
                viewModel.excluderViewerCoordinator.confirmDeletePendingItem()
            },
            onDismissDelete = { viewModel.excluderViewerCoordinator.dismissDeleteConfirm() },
        )
    }

    if (readerState.isOpen) {
        MangaReaderScreen(
            state = readerState,
            onClose = { viewModel.libraryCoordinator.closeReader() },
            onPageChanged = { pageIdx -> viewModel.libraryCoordinator.onPageChanged(pageIdx) },
            onSetReaderMode = { mode -> viewModel.libraryCoordinator.setReaderMode(mode) },
            onToggleRightToLeft = { viewModel.libraryCoordinator.toggleRightToLeft() },
            onToggleFullscreen = { fs -> viewModel.libraryCoordinator.setFullscreen(fs) },
            onOpenNextChapter = { viewModel.libraryCoordinator.openNextChapter() },
            onEditChapterInfo = { chapter -> viewModel.openEditCbzInfo(chapter) },
        )
    }

    if (mangaState.isSheetOpen) {
        MangaCaptureDialog(
            state = mangaState,
            seriesPresets = seriesPresets,
            suggestedTags = mangaTags,
            libraryUriString = state.settings.mangaLibraryUri,
            extensionContributions = mangaExtensionContributions,
            extensionActions = extensionToolbarActions,
            onExtensionAction = { extensionId -> viewModel.extensionManager.triggerToolbarAction(extensionId) },
            onDismiss = { viewModel.mangaCoordinator.closeOrMinimizeSheet() },
            onQuickScan = { viewModel.refreshQuickMangaScan() },
            onWholePageScan = { viewModel.startWholePageMangaScan() },
            onStopWholePageScan = { viewModel.stopWholePageMangaScan() },
            onToggleTypeFilter = { viewModel.mangaCoordinator.toggleTypeFilter(it) },
            onToggleOnlyNoExtension = { viewModel.mangaCoordinator.toggleOnlyNoExtension() },
            onToggleShowNarrow = { viewModel.mangaCoordinator.toggleShowNarrowImages() },
            onToggleItemSelected = { viewModel.mangaCoordinator.toggleItemSelected(it) },
            onSelectAllVisible = { viewModel.mangaCoordinator.setVisibleSelection(it) },
            onMoveItem = { fromId, toId -> viewModel.mangaCoordinator.moveGridItem(fromId, toId) },
            onRemoveDuplicates = { viewModel.mangaCoordinator.removeDuplicatesBySha256() },
            onProceedToForm = { viewModel.mangaCoordinator.proceedToForm() },
            onReadNow = { viewModel.mangaCoordinator.openReadNowPreview() },
            onBackToScanGrid = { viewModel.mangaCoordinator.backToScanGrid() },
            onUpdateForm = { transform -> viewModel.mangaCoordinator.updateForm(transform) },
            onApplySeriesPreset = { preset -> viewModel.mangaCoordinator.applySeriesPreset(preset) },
            onToggleSuggestedTag = { tag -> viewModel.mangaCoordinator.toggleSuggestedTag(tag) },
            onChooseLibraryFolder = { viewModel.requestSafFolderPicker() },
            onStartDownloadAndSave = { viewModel.mangaCoordinator.startDownloadAndBuildCbz() },
            onRetryFailed = { viewModel.mangaCoordinator.retryFailedTasks() },
            onRetrySingle = { id -> viewModel.mangaCoordinator.retrySingleTask(id) },
            onResolveConflict = { res -> viewModel.mangaCoordinator.resolveConflict(res) },
            onBackToForm = { viewModel.mangaCoordinator.backToFormFromProgress() },
            onFinishAndClose = { viewModel.mangaCoordinator.finishAndResetJob() },
        )
    }

    if (quickConverterState.isSheetOpen) {
        QuickConverterDialog(
            state = quickConverterState,
            onDismiss = { viewModel.quickConverterCoordinator.closeOrMinimizeSheet() },
            onAddSourceFolder = { viewModel.requestAddLibraryDirectory() },
            onEditSourceFolder = { entry -> viewModel.openEditDirectoryDialog(entry) },
            onRemoveSourceFolder = { entry -> viewModel.requestRemoveDirectory(entry) },
            onToggleSourceFolderSelect = { id ->
                viewModel.quickConverterCoordinator.toggleSourceFolderSelection(id)
            },
            onAddFolderToQueue = { id ->
                viewModel.quickConverterCoordinator.addFolderToQueue(id)
            },
            onAddSelectedFoldersToQueue = {
                viewModel.quickConverterCoordinator.addSelectedFoldersToQueue()
            },
            onRemoveFolderFromQueue = { id ->
                viewModel.quickConverterCoordinator.removeFolderFromQueue(id)
            },
            onMoveQueuedFolder = { id, delta ->
                viewModel.quickConverterCoordinator.moveQueuedFolder(id, delta)
            },
            onScanQueue = { viewModel.quickConverterCoordinator.startScanningQueue() },
            onCancelScan = { viewModel.quickConverterCoordinator.cancelScan() },
            onBackToQueue = { viewModel.quickConverterCoordinator.backToQueueSetup() },
            onToggleItem = { id -> viewModel.quickConverterCoordinator.toggleItemSelected(id) },
            onSelectAll = { all -> viewModel.quickConverterCoordinator.setAllSelected(all) },
            onToggleDeleteAfterConverted = { checked ->
                viewModel.quickConverterCoordinator.setDeleteAfterConvertedChecked(checked)
            },
            onRequestApproveDelete = {
                viewModel.quickConverterCoordinator.requestApproveDeleteAfterConverted()
            },
            onAdvanceDeleteConfirm = {
                viewModel.quickConverterCoordinator.advanceDeleteConfirmation()
            },
            onCancelDeleteConfirm = {
                viewModel.quickConverterCoordinator.cancelDeleteConfirmation()
            },
            onStartConvert = { viewModel.quickConverterCoordinator.startConversion() },
            onCancelConvert = { viewModel.quickConverterCoordinator.cancelConversion() },
        )
    }

    if (seriesEditState.isSheetOpen) {
        SeriesEditDialog(
            state = seriesEditState,
            suggestedTags = mangaTags,
            onDismiss = { viewModel.seriesEditCoordinator.closeOrMinimizeSheet() },
            onUpdateField = { field, value ->
                viewModel.seriesEditCoordinator.updateTextField(field, value)
            },
            onResetField = { field ->
                viewModel.seriesEditCoordinator.resetField(field)
            },
            onToggleSuggestedTag = { tag ->
                viewModel.seriesEditCoordinator.toggleSuggestedTag(tag)
            },
            onSelectRtl = { rtl ->
                viewModel.seriesEditCoordinator.setRtlSelection(rtl)
            },
            onRequestApply = { viewModel.seriesEditCoordinator.requestConfirmApply() },
            onConfirmApply = { viewModel.seriesEditCoordinator.confirmAndApply() },
            onDismissConfirm = { viewModel.seriesEditCoordinator.dismissConfirmDialog() },
        )
    }

    if (cbzReformatState.isSheetOpen) {
        CbzReformatDialog(
            state = cbzReformatState,
            onDismiss = { viewModel.cbzReformatCoordinator.closeOrMinimizeSheet() },
            onToggleItem = { id -> viewModel.cbzReformatCoordinator.toggleItemSelected(id) },
            onSelectAll = { all -> viewModel.cbzReformatCoordinator.setAllSelected(all) },
            onChangeFolder = { viewModel.requestCbzReformatOutputFolderPicker() },
            onRequestSecondConfirm = { viewModel.cbzReformatCoordinator.requestSecondConfirmation() },
            onConfirmStart = { viewModel.cbzReformatCoordinator.confirmAndStartReformat() },
            onDismissSecondConfirm = { viewModel.cbzReformatCoordinator.dismissSecondConfirmation() },
            onStopAfterCurrent = { viewModel.cbzReformatCoordinator.requestStopAfterCurrentFile() },
        )
    }

    if (reFixState.isSheetOpen) {
        ReFixDialog(
            state = reFixState,
            onDismiss = { viewModel.reFixCoordinator.closeOrMinimizeSheet() },
            onToggleDeleteSucceededSources = { checked ->
                viewModel.reFixCoordinator.setDeleteSucceededSourcesChecked(checked)
            },
            onStartReFix = { viewModel.reFixCoordinator.startBatchReFix() },
            onCancelProcessing = { viewModel.reFixCoordinator.cancelProcessing() },
            onDeleteSucceededNow = { viewModel.reFixCoordinator.deleteSucceededSourceFoldersNow() },
            onArchiveSizeLimitSelected = { limits -> viewModel.reFixCoordinator.updateScanLimits(limits) },
        )
    }

    longPressTarget?.let { target ->
        WebLongPressSheet(
            target = target,
            onDismiss = { viewModel.dismissLongPressMenu() },
            onOpenInNewTab = { url -> viewModel.openUrlInForegroundNewTab(url) },
            onOpenInBackgroundTab = { url -> viewModel.openUrlInBackgroundNewTab(url) },
            onCopyUrl = { url ->
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("url", url))
                onShowHeaderMessage(copiedLinkMsg)
            },
            onShareUrl = { url ->
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, url)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, null))
                } catch (_: Exception) {
                }
            },
            onBookmarkUrl = { url, title -> viewModel.bookmarkLongPressedLink(url, title) },
            onDownloadImage = { imgUrl, pageUrl ->
                viewModel.downloadLongPressedImage(imgUrl, pageUrl)
            },
            onCaptureManga = { viewModel.openMangaCaptureFromLongPress() },
            onBlockImage = { imgUrl, pageUrl, blockHost ->
                viewModel.blockLongPressedImage(imgUrl, pageUrl, blockHost)
            },
        )
    }

    LibraryDirectoryDialogs(
        directoryDialogState = directoryDialogState,
        onUpdateAddDirectoryName = { name -> viewModel.updateAddDirectoryName(name) },
        onConfirmAddDirectory = { viewModel.confirmAddLibraryDirectory() },
        onUpdateEditDirectoryName = { name -> viewModel.updateEditDirectoryName(name) },
        onToggleEditDirectoryLocked = { locked -> viewModel.toggleEditDirectoryLocked(locked) },
        onPickEditDirectoryFolder = { entryId -> viewModel.requestPickFolderForEditDirectory(entryId) },
        onSaveEditedDirectory = { viewModel.saveEditedDirectory() },
        onConfirmRemoveDirectory = { entryId -> viewModel.confirmRemoveDirectory(entryId) },
        onDismissDirectoryDialog = { viewModel.dismissDirectoryDialog() },
    )

    if (showInitialSetup) {
        InitialSetupScreen(
            health = directoryHealth,
            canDismissBack = state.settings.initialSetupCompleted && directoryHealth.coreLibraryReady,
            canRestoreFromBackup = !backupNeedsRootFolder &&
                (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                    directoryHealth.notificationPermissionGranted),
            autoStartPreparation = autoStartInitialPreparation,
            onAutoStartPreparationConsumed = { viewModel.consumeAutoStartInitialPreparation() },
            initialPreparingCompleted = state.settings.initialPreparingCompleted,
            runtimeReady = runtimeReady,
            bridgeReady = bridgeReady,
            adBlockReady = adFilterState.isLibraryInitialized && (adFilterState.hasDownloadedOnce || !state.settings.globalAdBlockEnabled),
            onEnsureRuntimeStarted = {
                com.example.browser.engine.GeckoRuntimeProvider.getOrCreate(context)
            },
            onRetryPrepare = {
                com.example.browser.engine.GeckoRuntimeProvider.getOrCreate(context)
                com.example.browser.engine.GeckoRuntimeProvider.retryBridgeInstall()
                com.example.browser.AdFilterController.getInstance(context).updateAllFilters()
            },
            onPreparingCompleted = { viewModel.setInitialPreparingCompleted(true) },
            onChooseRootFolder = { viewModel.requestInitialRootFolderPicker() },
            onChooseMangaFolder = { viewModel.requestSafFolderPicker() },
            onChooseConverterPath = { viewModel.requestConverterOutputFolderPicker() },
            onChooseExcluderManga = { viewModel.requestExcluderMangaFolderPicker() },
            onNotificationPermissionResult = { viewModel.refreshDirectoryHealth() },
            onContinueAllReady = { viewModel.completeInitialSetup() },
            onContinueLimited = { viewModel.dismissInitialSetupAllowLimited() },
            onRestoreFromBackup = { viewModel.requestImportBackup() },
            onOpenNotificationSettings = {
                val settingsIntent = android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(settingsIntent)
            },
        )
    }

    com.example.ui.components.BackupHostOverlays(
        viewModel = viewModel,
        controller = backupHostController,
        snackbarHostState = snackbarHostState,
    )

    // SnackbarHost controls timeout/action lifecycle only; it never draws an overlay.
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.size(0.dp),
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.size(0.dp))
    }
}

@Composable
private fun BrowserSettingsSheetHost(
    viewModel: BrowserViewModel,
    settings: com.example.data.prefs.BrowserSettingsState,
    adFilterState: com.example.browser.AdFilterUiState,
    customBlockRules: List<com.example.data.db.CustomBlockRuleEntity>,
    directoryHealth: com.example.manga.DirectoryHealthSnapshot,
    blockingLogEntries: List<com.example.browser.SanitizedBlockLogEntry>,
    backupBindings: com.example.ui.components.BackupSectionBindings,
) {
    SettingsBottomSheet(
        settings = settings,
        adFilterState = adFilterState,
        customBlockRules = customBlockRules,
        onSaveHomepage = { url -> viewModel.saveHomepage(url) },
        onSelectSearchEngine = { engine -> viewModel.setSearchEngine(engine) },
        onToggleGlobalAdBlock = { enabled -> viewModel.setGlobalAdBlockEnabled(enabled) },
        onToggleFilterList = { id, enabled -> viewModel.setFilterListEnabled(id, enabled) },
        onUpdateAllFilters = { viewModel.updateAllFilterLists() },
        onDownloadFilterList = { id -> viewModel.downloadFilterList(id) },
        onAddFilterUrl = { url -> viewModel.addFilterListByUrl(url) },
        onRemoveFilterList = { id -> viewModel.removeFilterList(id) },
        onRemoveCustomBlockRule = { ruleId -> viewModel.removeCustomBlockRule(ruleId) },
        onTogglePopupBlocker = { enabled -> viewModel.setPopupBlockerEnabled(enabled) },
        onToggleDarkTheme = { enabled -> viewModel.setDarkThemeEnabled(enabled) },
        onToggleConfirmBeforeExitingGroup = { enabled ->
            viewModel.setConfirmBeforeExitingGroup(enabled)
        },
        onSelectTabsPanelSide = { side ->
            viewModel.setTabsPanelSide(side)
        },
        onOpenCustomLayout = { viewModel.openSheet(BrowserSheet.CUSTOM_LAYOUT) },
        onOpenCustomDesign = { viewModel.openSheet(BrowserSheet.CUSTOM_DESIGN) },
        onOpenMenuIconSettings = { viewModel.openSheet(BrowserSheet.MENU_ICONS) },
        onOpenMangaLibrary = { viewModel.openMangaLibrary() },
        directoryHealth = directoryHealth,
        onChooseMangaLibraryFolder = { viewModel.requestSafFolderPicker() },
        onChooseConverterOutputFolder = { viewModel.requestConverterOutputFolderPicker() },
        onResetConverterOutputFolder = { viewModel.resetConverterOutputFolder() },
        onChooseExcluderMangaFolder = { viewModel.requestExcluderMangaFolderPicker() },
        onOpenInitialSetup = { viewModel.openInitialSetup() },
        backupBindings = backupBindings,
        onClearHistory = { viewModel.clearHistory() },
        onClearCache = { viewModel.clearCache() },
        onClearCookies = { viewModel.clearCookies() },
        onClearAllData = { viewModel.clearAllBrowsingData() },
        onDismiss = { viewModel.closeSheet() },
        onOpenProcessCenter = { viewModel.openProcessCenter() },
        onToggleProcessCenterEnabled = { viewModel.setProcessCenterEnabled(it) },
        onToggleProcessCenterIdleCapsule = { viewModel.setProcessCenterShowCapsuleWhenIdle(it) },
        onToggleProcessCenterGlassStyle = { viewModel.setProcessCenterGlassStyle(it) },
        onToggleProcessCenterCompactRows = { viewModel.setProcessCenterCompactRows(it) },
        onToggleProcessCenterAutoCollapse = { viewModel.setProcessCenterAutoCollapseOnComplete(it) },
        onToggleProcessCenterCompletedCount = { viewModel.setProcessCenterShowCompletedInCapsule(it) },
        onToggleProcessCenterAnimations = { viewModel.setProcessCenterAnimationsEnabled(it) },
        onSetProcessCenterRetentionDays = { viewModel.setProcessCenterLogRetentionDays(it) },
        onOpenEnhancementCenter = { viewModel.openEnhancementCenter() },
        blockingLogEntries = blockingLogEntries,
        onSelectProtectionMode = { viewModel.setAdBlockProtectionMode(it) },
        onSelectFilterUpdateFrequency = { viewModel.setFilterUpdateFrequency(it) },
        onToggleCosmeticFiltering = { viewModel.setAdBlockCosmeticFiltering(it) },
        onToggleTrackingProtection = { viewModel.setAdBlockTrackingProtection(it) },
        onToggleRedirectBlocking = { viewModel.setAdBlockRedirectBlocking(it) },
        onToggleExternalAppBlocking = { viewModel.setAdBlockExternalAppBlocking(it) },
        onClearBlockingLog = { viewModel.clearBlockingLog() },
        onToggleMediaAutoDetect = { viewModel.setMediaAutoDetectEnabled(it) },
        onToggleMediaBackgroundPlay = { viewModel.setMediaBackgroundPlaybackEnabled(it) },
        onToggleMediaMiniControls = { viewModel.setMediaMiniControlsEnabled(it) },
        onSelectThemeMode = { viewModel.setThemeMode(it) },
        onSelectThemeAccentPreset = { viewModel.setThemeAccentPreset(it) },
        onToggleReducedMotion = { viewModel.setReducedMotionEnabled(it) },
    )
}
