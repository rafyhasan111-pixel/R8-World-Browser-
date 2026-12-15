package com.example

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiActionType
import com.example.browser.BrowserViewModel
import com.example.core.DownloadDestinationPreference
import com.example.core.SecurityUtils
import com.example.core.configureAppCheck
import com.example.database.DownloadDestination
import com.example.ui.ai.R8AiSheet
import com.example.ui.bookmarks.BookmarksHistoryScreen
import com.example.ui.browser.BrowserWorkspaceScreen
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.DownloadDestinationDialog
import com.example.ui.components.ExternalLinkConfirmDialog
import com.example.ui.components.IntroVideoOverlay
import com.example.ui.components.QrGeneratorDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.TelegramChannelConfigDialog
import com.example.ui.developer.DeveloperToolkitSheet
import com.example.ui.downloads.DownloadsScreen
import com.example.ui.home.HomeScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsSection
import com.example.ui.tabs.TabsScreen
import com.example.ui.theme.R8WorldTheme
import kotlinx.coroutines.launch

private enum class MainDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    BOOKMARKS(R.string.nav_bookmarks, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_bookmarks"),
    TABS(R.string.nav_tabs, Icons.Filled.Tab, Icons.Outlined.Tab, "nav_tabs"),
    DOWNLOADS(R.string.nav_downloads, Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : FragmentActivity() {

    private val viewModel: BrowserViewModel by viewModels {
        BrowserViewModel.factory(
            applicationContext,
            (application as R8WorldApplication).container
        )
    }

    private var externalOpenUrlSignal by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before Compose/ViewModel access Firebase services
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureViewIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            R8WorldTheme(themePreference = settings.themePreference) {
                R8WorldAppRoot(
                    viewModel = viewModel,
                    externalUrlSignal = externalOpenUrlSignal,
                    onConsumeExternalUrlSignal = { externalOpenUrlSignal = null },
                    onEnterPipMode = { enterPipIfSupported() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureViewIntent(intent)
    }

    private fun captureViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uriString = intent.dataString
            if (!uriString.isNullOrBlank()) {
                externalOpenUrlSignal = uriString
            }
        }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                enterPictureInPictureMode(PictureInPictureParams.Builder().build())
            }
        } else {
            viewModel.showStatus("Picture-in-Picture is not supported on this device.")
        }
    }
}

@Composable
private fun R8WorldAppRoot(
    viewModel: BrowserViewModel,
    externalUrlSignal: String?,
    onConsumeExternalUrlSignal: () -> Unit,
    onEnterPipMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabsState by viewModel.tabsState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val readingList by viewModel.readingList.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val adBlockStats by viewModel.adBlockStats.collectAsStateWithLifecycle()
    val adBlockRules by viewModel.adBlockRules.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val privateDownloads by viewModel.privateDownloads.collectAsStateWithLifecycle()
    val publicDownloads by viewModel.publicDownloads.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val devToolsState by viewModel.devToolsState.collectAsStateWithLifecycle()
    val readerModeState by viewModel.readerModeState.collectAsStateWithLifecycle()
    val findState by viewModel.findInPageState.collectAsStateWithLifecycle()
    val isSpeakingTts by viewModel.isSpeakingTts.collectAsStateWithLifecycle()
    val pendingDownloadPrompt by viewModel.pendingDownloadPrompt.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val cloudBackups by viewModel.cloudBackups.collectAsStateWithLifecycle()
    val isSyncBusy by viewModel.isSyncBusy.collectAsStateWithLifecycle()

    var showIntroVideo by rememberSaveable { mutableStateOf(externalUrlSignal == null) }
    var currentNav by remember { mutableStateOf(MainDestination.HOME) }
    var settingsSection by remember { mutableStateOf(SettingsSection.MAIN) }
    var isBrowserWorkspaceOpen by remember { mutableStateOf(false) }

    var showTelegramDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var qrGeneratorTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var externalSchemePrompt by remember { mutableStateOf<String?>(null) }
    var showDevToolsSheet by remember { mutableStateOf(false) }
    var activeWebViewRef by remember { mutableStateOf<WebView?>(null) }

    // Pending WebView runtime callbacks
    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingGeoRequest by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }

    // Silent Google Sign-In attempt if previously authorized
    LaunchedEffect(Unit) {
        viewModel.attemptSilentSignIn(context)
    }

    // Handle external HTTP/HTTPS deep links & home screen shortcuts
    LaunchedEffect(externalUrlSignal) {
        if (!externalUrlSignal.isNullOrBlank()) {
            showIntroVideo = false
            viewModel.resolveAndLoadInput(externalUrlSignal, openInNewTab = true, incognito = false)
            isBrowserWorkspaceOpen = true
            onConsumeExternalUrlSignal()
        }
    }

    // Auto-confirm downloads if user disabled "Ask each time"
    LaunchedEffect(pendingDownloadPrompt, settings.askDownloadDestinationEachTime) {
        val prompt = pendingDownloadPrompt
        if (prompt != null && !settings.askDownloadDestinationEachTime) {
            val dest = if (settings.defaultDownloadDestination == DownloadDestinationPreference.PRIVATE_R8) {
                DownloadDestination.PRIVATE_R8
            } else {
                DownloadDestination.PUBLIC_GALLERY
            }
            viewModel.confirmDownload(dest)
        }
    }

    // Show Snackbar status messages
    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    // Voice Search Launcher
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.resolveAndLoadInput(spoken, openInNewTab = false, incognito = false)
                isBrowserWorkspaceOpen = true
            }
        }
    }

    // WebView File Chooser Launcher
    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileChooserCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileChooserCallback = null
    }

    // Notification Permission Launcher (Android 13+)
    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    // WebRTC Camera / Mic Permission Launcher
    val webPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingWebPermissionRequest
        pendingWebPermissionRequest = null
        if (req != null) {
            val granted = results.values.all { it }
            if (granted) {
                runCatching { req.grant(req.resources) }
            } else {
                runCatching { req.deny() }
            }
        }
    }

    // Geolocation Permission Launcher
    val geoPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingGeoRequest
        pendingGeoRequest = null
        if (req != null) {
            val granted = results.values.any { it } && settings.siteLocationAllowed
            req.second.invoke(req.first, granted, false)
        }
    }

    // Local JSON Backup SAF Export & Import
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportLocalBackupJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    viewModel.showStatus("Local backup exported")
                }.onFailure {
                    viewModel.showStatus("Export failed: ${it.localizedMessage}")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }.onSuccess { text ->
                    if (text.isNotBlank()) viewModel.importLocalBackupJson(text)
                }.onFailure {
                    viewModel.showStatus("Import failed: ${it.localizedMessage}")
                }
            }
        }
    }

    fun navigateToInput(rawInput: String, incognito: Boolean = false, openNewTab: Boolean = false) {
        if (rawInput.isBlank() && incognito) {
            viewModel.tabManager.createTab(
                url = "",
                title = "Incognito Tab",
                isIncognito = true,
                desktopMode = settings.defaultDesktopMode,
                switchTo = true
            )
            currentNav = MainDestination.HOME
            isBrowserWorkspaceOpen = false
            return
        }
        viewModel.resolveAndLoadInput(rawInput, openInNewTab = openNewTab, incognito = incognito)
        isBrowserWorkspaceOpen = true
    }

    fun shareLink(url: String) {
        if (url.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share link from R8 World"))
        }
    }

    if (showIntroVideo) {
        IntroVideoOverlay(onFinished = { showIntroVideo = false })
        return
    }

    if (isAppLocked) {
        AppLockOverlay(
            pinEnabled = settings.pinLockEnabled,
            biometricEnabled = settings.biometricLockEnabled,
            pinError = pinError,
            onUnlockPin = { viewModel.unlockWithPin(it) },
            onBiometricSuccess = { viewModel.unlockWithBiometric() }
        )
        return
    }

    val activeTab = tabsState.activeTab

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (isBrowserWorkspaceOpen && activeTab != null && activeTab.url.isNotBlank()) {
            val isBookmarked = bookmarks.any { it.url == activeTab.url }
            BrowserWorkspaceScreen(
                tab = activeTab,
                tabCount = tabsState.tabs.size,
                settings = settings,
                isBookmarked = isBookmarked,
                suggestions = suggestions,
                readerMode = readerModeState,
                findState = findState,
                isSpeakingTts = isSpeakingTts,
                adBlockEngine = viewModel.adBlockEngine,
                tabManager = viewModel.tabManager,
                onOmnibarChanged = { viewModel.updateOmnibarSuggestions(it) },
                onLoadUrlOrSearch = { input -> navigateToInput(input, incognito = activeTab.isIncognito) },
                onGoHome = { isBrowserWorkspaceOpen = false; currentNav = MainDestination.HOME },
                onOpenTabs = { isBrowserWorkspaceOpen = false; currentNav = MainDestination.TABS },
                onToggleBookmark = { title, url -> viewModel.toggleBookmark(title, url) },
                onShareUrl = { shareLink(it) },
                onOpenAi = { wv ->
                    activeWebViewRef = wv
                    viewModel.openAiSheet()
                },
                onTranslateWithAi = { wv ->
                    activeWebViewRef = wv
                    viewModel.openAiSheet()
                    viewModel.runAiAction(AiActionType.TRANSLATE, wv)
                },
                onOpenDevTools = { wv ->
                    activeWebViewRef = wv
                    showDevToolsSheet = true
                    val targetUrl = activeTab.url.ifBlank { wv?.url.orEmpty() }
                    viewModel.inspectCurrentPage(targetUrl, wv, includeLiveDom = false)
                },
                onRequestDownload = { url, disp, mime, len, ua, ref ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        settings.notificationsEnabled &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.requestDownloadWithPrompt(url, disp, mime, len, ua, ref)
                },
                onDownloadError = { msg -> viewModel.showStatus(msg) },
                onExternalScheme = { extUrl -> externalSchemePrompt = extUrl },
                onFileChooser = { callback, acceptTypes ->
                    pendingFileChooserCallback?.onReceiveValue(null)
                    pendingFileChooserCallback = callback
                    val mimeFilter = acceptTypes.filter { it.isNotBlank() }.toTypedArray().ifEmpty { arrayOf("*/*") }
                    fileChooserLauncher.launch(mimeFilter)
                },
                onWebPermissionRequest = { request ->
                    val needed = mutableListOf<String>()
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources) {
                        if (!settings.siteCameraAllowed) {
                            runCatching { request.deny() }
                            return@BrowserWorkspaceScreen
                        }
                        needed.add(Manifest.permission.CAMERA)
                    }
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources) {
                        if (!settings.siteMicAllowed) {
                            runCatching { request.deny() }
                            return@BrowserWorkspaceScreen
                        }
                        needed.add(Manifest.permission.RECORD_AUDIO)
                    }
                    val missing = needed.filter {
                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isEmpty()) {
                        runCatching { request.grant(request.resources) }
                    } else {
                        pendingWebPermissionRequest = request
                        webPermLauncher.launch(missing.toTypedArray())
                    }
                },
                onGeolocationRequest = { origin, callback ->
                    if (!settings.siteLocationAllowed) {
                        callback.invoke(origin, false, false)
                        return@BrowserWorkspaceScreen
                    }
                    val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (hasLoc) {
                        callback.invoke(origin, true, false)
                    } else {
                        pendingGeoRequest = origin to callback
                        geoPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                },
                onEnterReaderMode = { wv, url, title -> viewModel.enterReaderMode(wv, url, title) },
                onExitReaderMode = { viewModel.exitReaderMode() },
                onSaveOffline = { wv, url, title -> viewModel.saveCurrentPageToReadingList(wv, url, title) },
                onToggleTts = { text -> viewModel.toggleTtsSpeak(text) },
                onToggleFindInPage = { vis -> viewModel.toggleFindInPage(vis) },
                onFindQueryChange = { q -> viewModel.updateFindQuery(q) },
                onFindNext = { fwd -> viewModel.findNext(fwd) },
                onCaptureBitmap = { bmp, name, dest -> viewModel.saveCapturedBitmap(bmp, name, dest) },
                onGeneratePageQr = { url -> qrGeneratorTarget = "Webpage QR Code" to url },
                onOpenNewTab = { url, incog -> navigateToInput(url, incognito = incog, openNewTab = true) },
                onToggleSiteAdBlock = { host, enabled ->
                    scope.launch {
                        viewModel.adBlockEngine.setSiteAdBlock(host, enabled)
                        viewModel.showStatus(if (enabled) "Shield enabled for $host" else "Shield paused for $host")
                    }
                },
                onRecordHistory = { tab, title, url -> viewModel.recordPageVisit(tab, title, url) },
                onEnterPip = onEnterPipMode,
                onOpenNetworkDiagnostics = {
                    isBrowserWorkspaceOpen = false
                    currentNav = MainDestination.SETTINGS
                    settingsSection = SettingsSection.NETWORK_VPN
                },
                onAddToPhoneHomeScreen = { title, url, favicon ->
                    pinWebsiteToPhoneHomeScreen(
                        context = context,
                        rawTitle = title,
                        rawUrl = url,
                        favicon = favicon,
                        onStatus = { viewModel.showStatus(it) }
                    )
                },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val useRail = maxWidth >= 600.dp

                val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    Box(modifier = contentModifier) {
                        when (currentNav) {
                            MainDestination.HOME -> HomeScreen(
                                settings = settings,
                                shortcuts = shortcuts,
                                recentHistory = recentHistory,
                                bookmarks = bookmarks,
                                suggestions = suggestions,
                                adBlockStats = adBlockStats,
                                networkStatus = networkStatus,
                                onSearchQueryChanged = { viewModel.updateOmnibarSuggestions(it) },
                                onNavigate = { input, incog -> navigateToInput(input, incognito = incog) },
                                onSelectSearchEngine = { engineId ->
                                    scope.launch { viewModel.prefs.setSearchEngine(engineId) }
                                },
                                onVoiceSearch = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search R8 World")
                                    }
                                    runCatching { voiceLauncher.launch(intent) }.onFailure {
                                        viewModel.showStatus("Voice search is unavailable on this device.")
                                    }
                                },
                                onQrScan = { showQrScanner = true },
                                onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                                onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                                onEditTelegramChannel = { showTelegramDialog = true },
                                onOpenTelegramExternal = {
                                    if (!SecurityUtils.openTelegramChannelExternally(context, settings.telegramChannelUrl)) {
                                        viewModel.showStatus("Unable to open Telegram app; opening in WebView instead.")
                                        navigateToInput(settings.telegramChannelUrl)
                                    }
                                },
                                onShowTelegramQr = {
                                    qrGeneratorTarget = settings.telegramChannelTitle to settings.telegramChannelUrl
                                },
                                onOpenAdBlockDashboard = {
                                    currentNav = MainDestination.SETTINGS
                                    settingsSection = SettingsSection.ADBLOCK
                                }
                            )

                            MainDestination.BOOKMARKS -> BookmarksHistoryScreen(
                                bookmarks = bookmarks,
                                history = history,
                                readingList = readingList,
                                onOpenUrl = { url -> navigateToInput(url) },
                                onAddOrEditBookmark = { id, title, url, folder, fav ->
                                    viewModel.addOrUpdateBookmark(id, title, url, folder, fav)
                                },
                                onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                                onDeleteHistory = { id -> viewModel.deleteHistoryEntry(id) },
                                onClearHistory = { viewModel.clearAllHistory() },
                                onOpenOfflineItem = { item ->
                                    viewModel.openOfflineReadingItem(item)
                                    viewModel.resolveAndLoadInput(item.url, openInNewTab = false, incognito = false)
                                    isBrowserWorkspaceOpen = true
                                },
                                onToggleReadItem = { item -> viewModel.toggleReadingItemRead(item) },
                                onDeleteReadingItem = { item -> viewModel.deleteReadingItem(item) }
                            )

                            MainDestination.TABS -> TabsScreen(
                                tabsState = tabsState,
                                onSelectTab = { tabId ->
                                    viewModel.tabManager.switchTab(tabId)
                                    val chosen = viewModel.tabManager.state.value.tabs.firstOrNull { it.id == tabId }
                                    if (chosen != null && chosen.url.isNotBlank()) {
                                        isBrowserWorkspaceOpen = true
                                    } else {
                                        currentNav = MainDestination.HOME
                                        isBrowserWorkspaceOpen = false
                                    }
                                },
                                onNewTab = { incognito ->
                                    viewModel.tabManager.createTab(
                                        url = "",
                                        title = if (incognito) "Incognito Tab" else "New Tab",
                                        isIncognito = incognito,
                                        desktopMode = settings.defaultDesktopMode,
                                        switchTo = true
                                    )
                                    currentNav = MainDestination.HOME
                                    isBrowserWorkspaceOpen = false
                                },
                                onDuplicateTab = { id ->
                                    val dup = viewModel.tabManager.duplicateTab(id)
                                    if (dup != null && dup.url.isNotBlank()) {
                                        isBrowserWorkspaceOpen = true
                                    }
                                },
                                onCloseTab = { id -> viewModel.tabManager.closeTab(id) },
                                onCloseAllTabs = { incogOnly -> viewModel.tabManager.closeAllTabs(incogOnly) },
                                onReopenClosed = {
                                    val restored = viewModel.tabManager.reopenLastClosedTab()
                                    if (restored != null && restored.url.isNotBlank()) {
                                        isBrowserWorkspaceOpen = true
                                    }
                                },
                                onSetGroup = { tabId, group -> viewModel.tabManager.setTabGroup(tabId, group) }
                            )

                            MainDestination.DOWNLOADS -> DownloadsScreen(
                                privateDownloads = privateDownloads,
                                publicDownloads = publicDownloads,
                                storageManager = viewModel.downloadManager.storageManager,
                                onPause = { id -> viewModel.downloadManager.pauseDownload(id) },
                                onResume = { id -> viewModel.downloadManager.resumeDownload(id, settings.notificationsEnabled) },
                                onRetry = { id -> viewModel.downloadManager.retryDownload(id, settings.notificationsEnabled) },
                                onCancel = { id -> viewModel.downloadManager.cancelDownload(id) },
                                onDelete = { rec -> viewModel.downloadManager.deleteRecordAndFile(rec) },
                                onRenamePrivate = { rec, name -> viewModel.downloadManager.renamePrivateDownload(rec, name) },
                                onExportToGallery = { rec ->
                                    viewModel.downloadManager.exportPrivateToPublic(rec) { res ->
                                        res.onSuccess { viewModel.showStatus("Exported copy to Phone Gallery") }
                                            .onFailure { viewModel.showStatus("Export failed: ${it.localizedMessage}") }
                                    }
                                },
                                onManualUrlDownload = { url -> viewModel.requestDownloadWithPrompt(url, null, null, -1L) }
                            )

                            MainDestination.SETTINGS -> SettingsScreen(
                                section = settingsSection,
                                onSelectSection = { settingsSection = it },
                                settings = settings,
                                adBlockStats = adBlockStats,
                                adBlockRules = adBlockRules,
                                networkStatus = networkStatus,
                                dohResult = devToolsState.dohResult,
                                currentUser = currentUser,
                                cloudBackups = cloudBackups,
                                isSyncBusy = isSyncBusy,
                                onSetTheme = { t -> scope.launch { viewModel.prefs.setTheme(t) } },
                                onSetFontPercent = { p -> scope.launch { viewModel.prefs.setFontSizePercent(p) } },
                                onSetLanguage = { l -> scope.launch { viewModel.prefs.setLanguageCode(l) } },
                                onSetDesktopDefault = { d -> scope.launch { viewModel.prefs.setDesktopMode(d) } },
                                onSetCustomUa = { ua -> scope.launch { viewModel.prefs.setCustomUserAgent(ua) } },
                                onSetHomepageOptions = { clk, sc, wp ->
                                    scope.launch { viewModel.prefs.setHomepageOptions(clk, sc, wp) }
                                },
                                onSelectEngine = { id, tmpl ->
                                    scope.launch { viewModel.prefs.setSearchEngine(id, tmpl) }
                                },
                                onToggleAdBlockGlobal = { e -> scope.launch { viewModel.prefs.setAdBlockEnabled(e) } },
                                onAddAdRule = { pat, type -> scope.launch { viewModel.adBlockEngine.addRule(pat, type) } },
                                onToggleAdRule = { rule -> scope.launch { viewModel.adBlockEngine.toggleRule(rule) } },
                                onDeleteAdRule = { id -> scope.launch { viewModel.adBlockEngine.deleteRule(id) } },
                                onRefreshFilterLists = { viewModel.triggerImmediateFilterUpdate() },
                                onResetAdCounters = { viewModel.adBlockEngine.resetSessionCounters() },
                                onSetHttpsOnly = { e -> scope.launch { viewModel.prefs.setHttpsOnly(e) } },
                                onSetSafeBrowsing = { e -> scope.launch { viewModel.prefs.setSafeBrowsing(e) } },
                                onSetBlock3pCookies = { e -> scope.launch { viewModel.prefs.setBlockThirdPartyCookies(e) } },
                                onSetJavaScript = { e -> scope.launch { viewModel.prefs.setJavaScriptEnabled(e) } },
                                onSetSaveHistory = { e -> scope.launch { viewModel.prefs.setSaveHistory(e) } },
                                onSetSitePermissions = { cam, mic, loc ->
                                    scope.launch { viewModel.prefs.setSitePermissions(cam, mic, loc) }
                                },
                                onConfigurePin = { en, pin -> scope.launch { viewModel.prefs.configurePinLock(en, pin) } },
                                onSetBiometric = { e -> scope.launch { viewModel.prefs.setBiometricLock(e) } },
                                onLockNow = { viewModel.lockNowIfConfigured() },
                                onClearHistory = { viewModel.clearAllHistory() },
                                onClearCache = { viewModel.clearWebCache() },
                                onClearCookies = { viewModel.clearCookiesAndSiteData() },
                                onClearAllData = { viewModel.clearAllBrowsingData() },
                                onSetDownloadSettings = { dest, ask ->
                                    scope.launch { viewModel.prefs.setDownloadSettings(dest, ask) }
                                },
                                onSetNotifications = { e -> scope.launch { viewModel.prefs.setNotificationsEnabled(e) } },
                                onSetBackgroundAudio = { e -> scope.launch { viewModel.prefs.setBackgroundAudio(e) } },
                                onSetDataSaver = { e -> scope.launch { viewModel.prefs.setDataSaver(e) } },
                                onSaveNetworkConfig = { dns, proxy ->
                                    scope.launch { viewModel.prefs.setNetworkConfig(dns, proxy) }
                                },
                                onApplyProxy = { hostPort ->
                                    viewModel.networkManager.applyWebViewProxy(hostPort)
                                        .onSuccess { viewModel.showStatus(it) }
                                        .onFailure { viewModel.showStatus(it.localizedMessage ?: "Proxy error") }
                                },
                                onTestDoh = { host -> viewModel.testDohLookup(host) },
                                onOpenSystemVpn = {
                                    if (!viewModel.networkManager.openSystemVpnSettings()) {
                                        viewModel.showStatus("Unable to open system VPN settings.")
                                    }
                                },
                                onSignInGoogle = { viewModel.signInWithGoogle(context) },
                                onSignOut = { viewModel.signOut(context) },
                                onSyncNow = { viewModel.syncCloudNow() },
                                onRestoreCloud = { viewModel.restoreCloudNow() },
                                onSetHistorySyncConsent = { c -> scope.launch { viewModel.prefs.setHistorySyncConsent(c) } },
                                onExportLocalBackup = {
                                    exportBackupLauncher.launch("r8_world_backup_${System.currentTimeMillis()}.json")
                                },
                                onImportLocalBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onReplayIntro = { showIntroVideo = true }
                            )
                        }
                    }
                }

                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentNav == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        currentNav = dest
                                        if (dest != MainDestination.SETTINGS) settingsSection = SettingsSection.MAIN
                                    },
                                    icon = {
                                        NavIconWithBadge(dest, selected, tabsState.tabs.size)
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                        mainContent(Modifier.weight(1f).fillMaxSize())
                    }
                } else {
                    Scaffold(
                        bottomBar = {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                MainDestination.entries.forEach { dest ->
                                    val selected = currentNav == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            currentNav = dest
                                            if (dest != MainDestination.SETTINGS) settingsSection = SettingsSection.MAIN
                                        },
                                        icon = {
                                            NavIconWithBadge(dest, selected, tabsState.tabs.size)
                                        },
                                        label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    ) { navPadding ->
                        mainContent(Modifier.fillMaxSize().padding(navPadding))
                    }
                }
            }
        }
    }

    // Download Destination Choice Prompt (Private R8 vs Phone Gallery)
    pendingDownloadPrompt?.let { prompt ->
        if (settings.askDownloadDestinationEachTime) {
            val defaultDest = if (settings.defaultDownloadDestination == DownloadDestinationPreference.PRIVATE_R8) {
                DownloadDestination.PRIVATE_R8
            } else {
                DownloadDestination.PUBLIC_GALLERY
            }
            DownloadDestinationDialog(
                prompt = prompt,
                defaultDestination = defaultDest,
                onConfirm = { dest, name -> viewModel.confirmDownload(dest, name) },
                onDismiss = { viewModel.dismissDownloadPrompt() }
            )
        }
    }

    // Telegram Channel Config Dialog
    if (showTelegramDialog) {
        TelegramChannelConfigDialog(
            initialTitle = settings.telegramChannelTitle,
            initialUrl = settings.telegramChannelUrl,
            onSave = { title, url -> viewModel.updateTelegramChannel(title, url) },
            onOpenInBrowser = { url ->
                showTelegramDialog = false
                navigateToInput(url)
            },
            onOpenInTelegramApp = { url ->
                showTelegramDialog = false
                if (!SecurityUtils.openTelegramChannelExternally(context, url)) {
                    navigateToInput(url)
                }
            },
            onGenerateQr = { url ->
                showTelegramDialog = false
                qrGeneratorTarget = settings.telegramChannelTitle to url
            },
            onDismiss = { showTelegramDialog = false }
        )
    }

    // QR Code Scanner Dialog
    if (showQrScanner) {
        QrScannerDialog(
            onScanned = { scanned ->
                showQrScanner = false
                navigateToInput(scanned)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    // QR Generator Dialog
    qrGeneratorTarget?.let { (title, content) ->
        QrGeneratorDialog(
            title = title,
            content = content,
            onSaveQrToGallery = { bmp ->
                viewModel.saveCapturedBitmap(bmp, "R8_QR_${System.currentTimeMillis()}", DownloadDestination.PUBLIC_GALLERY)
            },
            onDismiss = { qrGeneratorTarget = null }
        )
    }

    // Safe External Link Confirmation
    externalSchemePrompt?.let { extUrl ->
        ExternalLinkConfirmDialog(
            url = extUrl,
            onOpen = {
                externalSchemePrompt = null
                if (!SecurityUtils.openExternalUrlSafely(context, extUrl)) {
                    viewModel.showStatus("No installed app can safely handle this link.")
                }
            },
            onDismiss = { externalSchemePrompt = null }
        )
    }

    // R8 AI Bottom Sheet
    if (aiState.isVisible) {
        R8AiSheet(
            aiState = aiState,
            currentPageTitle = activeTab?.title ?: "R8 World",
            currentPageUrl = activeTab?.url.orEmpty(),
            onGrantConsent = { viewModel.grantAiTransmissionConsent() },
            onRunAction = { action, customInput ->
                viewModel.runAiAction(action, activeWebViewRef, customInput)
            },
            onTargetLanguageChange = { viewModel.updateAiTargetLanguage(it) },
            onClearChat = { viewModel.clearAiChat() },
            onDismiss = { viewModel.closeAiSheet() }
        )
    }

    // R8 Developer Toolkit Sheet
    if (showDevToolsSheet) {
        val devUrl = activeTab?.url?.ifBlank { activeWebViewRef?.url.orEmpty() } ?: activeWebViewRef?.url.orEmpty()
        DeveloperToolkitSheet(
            currentUrl = devUrl,
            devState = devToolsState,
            onInspect = { includeDom ->
                viewModel.inspectCurrentPage(devUrl, activeWebViewRef, includeDom)
            },
            onTestDoh = { host -> viewModel.testDohLookup(host) },
            onDownloadHtml = { html, url, onResult ->
                viewModel.saveHtmlSourceToDownloads(html, url, onResult)
            },
            onDismiss = { showDevToolsSheet = false }
        )
    }
}

@Composable
private fun NavIconWithBadge(
    dest: MainDestination,
    selected: Boolean,
    tabCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest == MainDestination.TABS && tabCount > 0) {
        BadgedBox(badge = { Badge { Text(tabCount.toString()) } }) {
            Icon(icon, contentDescription = stringResource(dest.labelRes))
        }
    } else {
        Icon(icon, contentDescription = stringResource(dest.labelRes))
    }
}

private fun pinWebsiteToPhoneHomeScreen(
    context: android.content.Context,
    rawTitle: String,
    rawUrl: String,
    favicon: Bitmap?,
    onStatus: (String) -> Unit
) {
    val trimmedUrl = rawUrl.trim()
    if (trimmedUrl.isBlank()) {
        onStatus("No active website link to pin.")
        return
    }
    val normalizedUrl = if (trimmedUrl.startsWith("http://", ignoreCase = true) ||
        trimmedUrl.startsWith("https://", ignoreCase = true)
    ) {
        trimmedUrl
    } else {
        "https://$trimmedUrl"
    }

    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        onStatus("This launcher does not support pinned Home screen shortcuts.")
        return
    }

    val label = rawTitle.trim().ifBlank {
        runCatching { Uri.parse(normalizedUrl).host }.getOrNull().orEmpty()
    }.ifBlank { "Website" }

    val iconCompat = if (favicon != null && !favicon.isRecycled && favicon.width > 0 && favicon.height > 0) {
        val scaled = runCatching {
            if (favicon.width == 192 && favicon.height == 192) favicon
            else Bitmap.createScaledBitmap(favicon, 192, 192, true)
        }.getOrElse { favicon }
        IconCompat.createWithBitmap(scaled)
    } else {
        IconCompat.createWithResource(context, R.mipmap.ic_launcher)
    }

    val launchIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(normalizedUrl)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    val shortcutInfo = ShortcutInfoCompat.Builder(context, "r8_site_${(label + normalizedUrl).hashCode()}")
        .setShortLabel(label.take(25))
        .setLongLabel(label.take(48))
        .setIcon(iconCompat)
        .setIntent(launchIntent)
        .build()

    val requested = runCatching {
        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }.getOrDefault(false)

    if (requested) {
        onStatus("Added \"$label\" shortcut to Home screen.")
    } else {
        onStatus("Unable to add Home screen shortcut.")
    }
}
