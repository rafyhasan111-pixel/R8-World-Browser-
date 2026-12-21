package com.example.browser

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.adblock.AdBlockStats
import com.example.adblock.FilterListUpdateWorker
import com.example.ai.AiActionType
import com.example.ai.AiChatMessage
import com.example.browser.engine.R8WebViewFactory
import com.example.browser.engine.SearchEngineCatalog
import com.example.browser.tabs.BrowserTab
import com.example.browser.tabs.TabsUiState
import com.example.core.BrowserSettingsState
import com.example.core.DownloadDestinationPreference
import com.example.core.SecurityUtils
import com.example.database.AdBlockRuleEntity
import com.example.database.AdBlockRuleType
import com.example.database.BookmarkEntity
import com.example.database.DownloadDestination
import com.example.database.DownloadRecordEntity
import com.example.database.HistoryEntity
import com.example.database.ReadingListEntity
import com.example.database.ShortcutEntity
import com.example.database.SitePreferenceEntity
import com.example.developer.DeveloperInspectionResult
import com.example.developer.DeveloperToolkitService
import com.example.developer.R8_SOURCE_GUARD_MESSAGE
import com.example.di.AppContainer
import com.example.downloads.PendingDownloadPrompt
import com.example.network.DohQueryResult
import com.example.network.NetworkStatusState
import com.example.sync.CloudBackupRecord
import com.example.ui.theme.ThemePreference
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface AiResponseState {
    data object Idle : AiResponseState
    data object Loading : AiResponseState
    data class Streaming(val text: String) : AiResponseState
    data class Success(val text: String) : AiResponseState
    data class Error(val message: String) : AiResponseState
}

data class AiUiState(
    val isVisible: Boolean = false,
    val hasUserConsentForCurrentSend: Boolean = false,
    val pendingAction: AiActionType? = null,
    val pendingInput: String = "",
    val selectedText: String = "",
    val targetLanguage: String = "Bengali",
    val responseState: AiResponseState = AiResponseState.Idle,
    val chatMessages: List<AiChatMessage> = emptyList()
)

data class DevToolsUiState(
    val isLoading: Boolean = false,
    val inspectionResult: DeveloperInspectionResult? = null,
    val liveDomStatsJson: String = "",
    val dohResult: DohQueryResult? = null,
    val error: String? = null
)

data class ReaderModeState(
    val isActive: Boolean = false,
    val title: String = "",
    val bodyText: String = "",
    val sourceUrl: String = ""
)

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeMatchIndex: Int = 0,
    val totalMatches: Int = 0
)

class BrowserViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    val prefs = container.preferences
    val tabManager = container.tabManager
    val adBlockEngine = container.adBlockEngine
    val networkManager = container.networkManager
    val downloadManager = container.downloadManager
    val cloudSync = container.cloudSyncRepository

    val settings: StateFlow<BrowserSettingsState> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettingsState())

    val tabsState: StateFlow<TabsUiState> = tabManager.state

    val adBlockStats: StateFlow<AdBlockStats> = adBlockEngine.stats

    val adBlockRules: StateFlow<List<AdBlockRuleEntity>> =
        container.database.adBlockRuleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sitePreferences: StateFlow<List<SitePreferenceEntity>> =
        container.database.sitePreferenceDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val networkStatus: StateFlow<NetworkStatusState> = networkManager.status

    val bookmarks: StateFlow<List<BookmarkEntity>> =
        container.database.bookmarkDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> =
        container.database.historyDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<HistoryEntity>> =
        container.database.historyDao().observeRecent()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingList: StateFlow<List<ReadingListEntity>> =
        container.database.readingListDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<ShortcutEntity>> =
        container.database.shortcutDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val privateDownloads: StateFlow<List<DownloadRecordEntity>> =
        downloadManager.privateDownloadsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val publicDownloads: StateFlow<List<DownloadRecordEntity>> =
        downloadManager.publicDownloadsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentUser: StateFlow<FirebaseUser?> =
        cloudSync.observeAuthUser()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val cloudBackups: StateFlow<List<CloudBackupRecord>> =
        currentUser.flatMapLatest { user ->
            if (user == null) flowOf(emptyList())
            else cloudSync.observeCloudBackups(user.uid)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _aiState = MutableStateFlow(AiUiState())
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _devToolsState = MutableStateFlow(DevToolsUiState())
    val devToolsState: StateFlow<DevToolsUiState> = _devToolsState.asStateFlow()

    private val _readerModeState = MutableStateFlow(ReaderModeState())
    val readerModeState: StateFlow<ReaderModeState> = _readerModeState.asStateFlow()

    private val _findInPageState = MutableStateFlow(FindInPageState())
    val findInPageState: StateFlow<FindInPageState> = _findInPageState.asStateFlow()

    private val _pendingDownloadPrompt = MutableStateFlow<PendingDownloadPrompt?>(null)
    val pendingDownloadPrompt: StateFlow<PendingDownloadPrompt?> = _pendingDownloadPrompt.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSpeakingTts = MutableStateFlow(false)
    val isSpeakingTts: StateFlow<Boolean> = _isSpeakingTts.asStateFlow()

    private val _isSyncBusy = MutableStateFlow(false)
    val isSyncBusy: StateFlow<Boolean> = _isSyncBusy.asStateFlow()

    private var suggestionJob: Job? = null
    private var aiJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lockCheckedOnLaunch = false

    init {
        viewModelScope.launch {
            val initialSettings = prefs.settingsFlow.first()
            if (!lockCheckedOnLaunch) {
                lockCheckedOnLaunch = true
                if (initialSettings.pinLockEnabled || initialSettings.biometricLockEnabled) {
                    _isAppLocked.value = true
                }
            }
            if (initialSettings.proxyHostPort.isNotBlank()) {
                networkManager.applyWebViewProxy(initialSettings.proxyHostPort)
            }
        }
        scheduleFilterListPeriodicWork()
    }

    private fun scheduleFilterListPeriodicWork() {
        val work = PeriodicWorkRequestBuilder<FilterListUpdateWorker>(24, TimeUnit.HOURS).build()
        runCatching {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                "r8_filter_list_refresh",
                ExistingPeriodicWorkPolicy.KEEP,
                work
            )
        }
    }

    fun triggerImmediateFilterUpdate() {
        val work = OneTimeWorkRequestBuilder<FilterListUpdateWorker>().build()
        runCatching {
            WorkManager.getInstance(appContext).enqueue(work)
        }
        showStatus("Ad & tracker filter lists refreshed")
    }

    fun showStatus(msg: String) {
        _statusMessage.value = msg
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun unlockWithPin(pin: String): Boolean {
        val s = settings.value
        val valid = SecurityUtils.verifyPin(pin, s.pinSalt, s.pinHash)
        if (valid) {
            _isAppLocked.value = false
            _pinError.value = null
        } else {
            _pinError.value = "Incorrect PIN"
        }
        return valid
    }

    fun unlockWithBiometric() {
        _isAppLocked.value = false
        _pinError.value = null
    }

    fun lockNowIfConfigured() {
        val s = settings.value
        if (s.pinLockEnabled || s.biometricLockEnabled) {
            _isAppLocked.value = true
        }
    }

    // --- Navigation & Omnibar ---
    fun resolveAndLoadInput(rawInput: String, openInNewTab: Boolean = false, incognito: Boolean = false): String {
        val s = settings.value
        val resolvedUrl = SearchEngineCatalog.resolveInputToUrl(
            rawInput = rawInput,
            engineId = s.searchEngineId,
            customTemplate = s.customSearchUrlTemplate,
            httpsOnly = s.httpsOnlyEnabled
        )
        if (openInNewTab) {
            tabManager.createTab(
                url = resolvedUrl,
                title = resolvedUrl,
                isIncognito = incognito,
                desktopMode = s.defaultDesktopMode,
                switchTo = true
            )
        } else {
            val active = tabManager.state.value.activeTab
            if (active == null) {
                tabManager.createTab(
                    url = resolvedUrl,
                    title = resolvedUrl,
                    isIncognito = incognito,
                    desktopMode = s.defaultDesktopMode,
                    switchTo = true
                )
            } else {
                tabManager.updateTab(active.id) {
                    it.copy(
                        url = resolvedUrl,
                        sslWarning = null,
                        networkError = null,
                        isLoading = true,
                        progress = 10
                    )
                }
                tabManager.getWebView(active.id)?.loadUrl(resolvedUrl)
            }
        }
        _suggestions.value = emptyList()
        return resolvedUrl
    }

    fun updateOmnibarSuggestions(query: String) {
        suggestionJob?.cancel()
        if (query.isBlank()) {
            _suggestions.value = emptyList()
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(180L)
            val snapshotBookmarks = bookmarks.value
            val snapshotHistory = history.value
            val localMatches = withContext(Dispatchers.Default) {
                buildList {
                    val seen = HashSet<String>()
                    for (bm in snapshotBookmarks) {
                        if (bm.url.contains(query, ignoreCase = true) && seen.add(bm.url)) {
                            add(bm.url)
                            if (size >= 3) break
                        }
                    }
                    if (size < 3) {
                        for (entry in snapshotHistory) {
                            if (entry.url.contains(query, ignoreCase = true) && seen.add(entry.url)) {
                                add(entry.url)
                                if (size >= 3) break
                            }
                        }
                    }
                }
            }
            val remote = container.searchSuggestionService.fetchSuggestions(
                query = query,
                dataSaver = settings.value.dataSaverEnabled
            )
            _suggestions.value = (localMatches + remote).distinct().take(7)
        }
    }

    fun recordPageVisit(tab: BrowserTab, title: String, url: String) {
        if (tab.isIncognito || !settings.value.saveBrowsingHistory) return
        if (url.isBlank() || url.startsWith("about:")) return
        viewModelScope.launch(Dispatchers.IO) {
            val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
            container.database.historyDao().insert(
                HistoryEntity(
                    title = title.ifBlank { host.ifBlank { url } }.take(250),
                    url = url.take(2000),
                    host = host
                )
            )
        }
    }

    // --- Bookmarks, Shortcuts & Reading List ---
    fun toggleBookmark(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        viewModelScope.launch(Dispatchers.IO) {
            val dao = container.database.bookmarkDao()
            val existing = dao.getByUrl(url)
            if (existing != null) {
                dao.deleteById(existing.id)
                showStatus("Bookmark removed")
            } else {
                dao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
                showStatus("Bookmarked")
            }
        }
    }

    fun addOrUpdateBookmark(id: Long = 0L, title: String, url: String, folder: String, isFavorite: Boolean) {
        if (url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dao = container.database.bookmarkDao()
            if (id == 0L) {
                dao.insert(
                    BookmarkEntity(
                        title = title.ifBlank { url },
                        url = url.trim(),
                        folder = folder.ifBlank { "General" },
                        isFavorite = isFavorite
                    )
                )
            } else {
                dao.update(
                    BookmarkEntity(
                        id = id,
                        title = title.ifBlank { url },
                        url = url.trim(),
                        folder = folder.ifBlank { "General" },
                        isFavorite = isFavorite,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.database.bookmarkDao().deleteById(id) }
    }

    fun addShortcut(title: String, url: String) {
        if (url.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val normalized = if (url.startsWith("http")) url else "https://$url"
            val badge = title.trim().take(2).uppercase().ifBlank { "R8" }
            container.database.shortcutDao().insert(
                ShortcutEntity(
                    title = title.ifBlank { normalized },
                    url = normalized,
                    badgeText = badge,
                    accentColorHex = 0xFF0099CC,
                    orderIndex = shortcuts.value.size
                )
            )
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.database.shortcutDao().deleteById(id) }
    }

    fun updateTelegramChannel(title: String, rawUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalizedUrl = SecurityUtils.normalizeTelegramUrl(rawUrl)
            val cleanTitle = title.trim().ifBlank { "R8 World Official Channel" }
            prefs.setTelegramChannel(cleanTitle, normalizedUrl)
            val currentShortcuts = shortcuts.value
            val existingTg = currentShortcuts.firstOrNull { it.isTelegram }
            if (existingTg != null) {
                container.database.shortcutDao().insert(
                    existingTg.copy(title = cleanTitle.take(18), url = normalizedUrl)
                )
            } else {
                container.database.shortcutDao().insert(
                    ShortcutEntity(
                        title = cleanTitle.take(18),
                        url = normalizedUrl,
                        badgeText = "TG",
                        accentColorHex = 0xFF2AABEE,
                        isTelegram = true,
                        orderIndex = 1
                    )
                )
            }
            showStatus("Telegram channel updated: $cleanTitle")
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.database.historyDao().deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.historyDao().clearAll()
            showStatus("Browsing history cleared")
        }
    }

    fun saveCurrentPageToReadingList(webView: WebView?, url: String, title: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        if (webView == null) {
            viewModelScope.launch(Dispatchers.IO) {
                container.database.readingListDao().insert(
                    ReadingListEntity(title = title.ifBlank { url }, url = url)
                )
                showStatus("Saved to Reading List")
            }
            return
        }
        R8WebViewFactory.extractReadablePageSnapshot(webView) { extractedTitle, bodyText, _ ->
            viewModelScope.launch(Dispatchers.IO) {
                val offlineDir = downloadManager.storageManager.getOfflinePagesDir()
                val file = File(offlineDir, "page_${System.currentTimeMillis()}.txt")
                file.writeText("$extractedTitle\n$url\n\n$bodyText")
                container.database.readingListDao().insert(
                    ReadingListEntity(
                        title = extractedTitle.ifBlank { title.ifBlank { url } },
                        url = url,
                        excerpt = bodyText.take(240),
                        offlineFilePath = file.absolutePath
                    )
                )
                showStatus("Saved for offline reading")
            }
        }
    }

    fun toggleReadingItemRead(item: ReadingListEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.readingListDao().update(item.copy(isRead = !item.isRead))
        }
    }

    fun deleteReadingItem(item: ReadingListEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (item.offlineFilePath.isNotBlank()) {
                runCatching { File(item.offlineFilePath).delete() }
            }
            container.database.readingListDao().deleteById(item.id)
        }
    }

    fun openOfflineReadingItem(item: ReadingListEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = if (item.offlineFilePath.isNotBlank() && File(item.offlineFilePath).exists()) {
                File(item.offlineFilePath).readText()
            } else {
                item.excerpt.ifBlank { "Offline copy unavailable. Open URL while online." }
            }
            _readerModeState.value = ReaderModeState(
                isActive = true,
                title = item.title,
                bodyText = text,
                sourceUrl = item.url
            )
        }
    }

    // --- Downloads (Two-Destination Prompt) ---
    fun requestDownloadWithPrompt(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        userAgent: String = "",
        refererUrl: String = ""
    ) {
        val (name, resolvedMime) = downloadManager.guessFileNameAndMime(url, contentDisposition, mimeType)
        val isMedia = resolvedMime.startsWith("image/") || resolvedMime.startsWith("video/")
        _pendingDownloadPrompt.value = PendingDownloadPrompt(
            url = url,
            suggestedFileName = name,
            mimeType = resolvedMime,
            contentLength = contentLength,
            isMediaPreviewAvailable = isMedia,
            userAgent = userAgent,
            refererUrl = refererUrl
        )
    }

    fun confirmDownload(destination: DownloadDestination, customFileName: String? = null) {
        val prompt = _pendingDownloadPrompt.value ?: return
        _pendingDownloadPrompt.value = null
        downloadManager.startDownload(
            url = prompt.url,
            fileName = customFileName?.ifBlank { prompt.suggestedFileName } ?: prompt.suggestedFileName,
            mimeType = prompt.mimeType,
            destination = destination,
            notificationsEnabled = settings.value.notificationsEnabled,
            userAgent = prompt.userAgent,
            refererUrl = prompt.refererUrl
        )
        val label = if (destination == DownloadDestination.PRIVATE_R8) "R8 World Private" else "Phone Gallery / Public"
        showStatus("Downloading to $label")
    }

    fun dismissDownloadPrompt() {
        _pendingDownloadPrompt.value = null
    }

    fun saveCapturedBitmap(bitmap: Bitmap, label: String, destination: DownloadDestination) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = downloadManager.storageManager.saveBitmapToDestination(bitmap, label, destination)
            result.onSuccess { (localPath, mediaUri) ->
                container.database.downloadDao().insert(
                    DownloadRecordEntity(
                        fileName = "$label.png",
                        sourceUrl = tabManager.state.value.activeTab?.url.orEmpty(),
                        mimeType = "image/png",
                        destination = destination.name,
                        localPath = localPath,
                        mediaStoreUri = mediaUri,
                        totalBytes = if (localPath.isNotBlank()) File(localPath).length() else 0L,
                        downloadedBytes = if (localPath.isNotBlank()) File(localPath).length() else 0L,
                        status = com.example.database.DownloadStatus.COMPLETED.name
                    )
                )
                val destName = if (destination == DownloadDestination.PRIVATE_R8) "R8 World Private" else "Phone Gallery"
                showStatus("Saved capture to $destName")
            }.onFailure { err ->
                showStatus("Save failed: ${err.localizedMessage}")
            }
        }
    }

    // --- Reader Mode & TTS ---
    fun enterReaderMode(webView: WebView?, url: String, fallbackTitle: String) {
        if (webView == null) return
        R8WebViewFactory.extractReadablePageSnapshot(webView) { title, bodyText, _ ->
            _readerModeState.value = ReaderModeState(
                isActive = true,
                title = title.ifBlank { fallbackTitle },
                bodyText = bodyText.ifBlank { "No readable article text detected on this page." },
                sourceUrl = url
            )
        }
    }

    fun exitReaderMode() {
        stopTts()
        _readerModeState.value = ReaderModeState()
    }

    fun toggleTtsSpeak(text: String) {
        if (_isSpeakingTts.value) {
            stopTts()
            return
        }
        val clipped = text.take(3900)
        if (clipped.isBlank()) return
        if (tts == null) {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    tts?.language = Locale.getDefault()
                    speakTextInternal(clipped)
                }
            }
        } else if (ttsReady) {
            speakTextInternal(clipped)
        }
    }

    private fun speakTextInternal(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "r8_tts_utt")
        _isSpeakingTts.value = true
    }

    fun stopTts() {
        tts?.stop()
        _isSpeakingTts.value = false
    }

    // --- Find in Page ---
    fun toggleFindInPage(visible: Boolean) {
        if (!visible) {
            val activeId = tabManager.state.value.activeTabId
            if (activeId != null) {
                tabManager.getWebView(activeId)?.clearMatches()
            }
            _findInPageState.value = FindInPageState()
        } else {
            _findInPageState.update { it.copy(isVisible = true) }
        }
    }

    fun updateFindQuery(query: String) {
        _findInPageState.update { it.copy(query = query) }
        val activeId = tabManager.state.value.activeTabId ?: return
        val wv = tabManager.getWebView(activeId) ?: return
        wv.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            _findInPageState.update {
                it.copy(
                    activeMatchIndex = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                    totalMatches = numberOfMatches
                )
            }
        }
        if (query.isBlank()) {
            wv.clearMatches()
            _findInPageState.update { it.copy(activeMatchIndex = 0, totalMatches = 0) }
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        val activeId = tabManager.state.value.activeTabId ?: return
        tabManager.getWebView(activeId)?.findNext(forward)
    }

    // --- R8 AI Assistant ---
    fun openAiSheet(selectedText: String = "") {
        _aiState.update { it.copy(isVisible = true, selectedText = selectedText) }
    }

    fun closeAiSheet() {
        _aiState.update { it.copy(isVisible = false) }
    }

    fun grantAiTransmissionConsent() {
        _aiState.update { it.copy(hasUserConsentForCurrentSend = true) }
    }

    fun updateAiTargetLanguage(lang: String) {
        _aiState.update { it.copy(targetLanguage = lang) }
    }

    fun runAiAction(
        action: AiActionType,
        webView: WebView?,
        customInput: String = ""
    ) {
        val activeTab = tabManager.state.value.activeTab
        val title = activeTab?.title ?: "R8 World Home"
        val url = activeTab?.url ?: ""

        if (!_aiState.value.hasUserConsentForCurrentSend) {
            _aiState.update { it.copy(pendingAction = action, pendingInput = customInput) }
            return
        }

        val canExtractDom = webView != null &&
            url.startsWith("http") &&
            activeTab?.sslWarning == null &&
            activeTab?.networkError == null &&
            settings.value.javaScriptEnabled

        if (canExtractDom) {
            R8WebViewFactory.extractReadablePageSnapshot(webView!!) { extractedTitle, bodyText, _ ->
                executeAiStream(
                    action = action,
                    title = extractedTitle.ifBlank { title },
                    url = url,
                    pageText = bodyText,
                    customInput = customInput
                )
            }
        } else {
            executeAiStream(
                action = action,
                title = title,
                url = url,
                pageText = _readerModeState.value.bodyText,
                customInput = customInput
            )
        }
    }

    private fun executeAiStream(
        action: AiActionType,
        title: String,
        url: String,
        pageText: String,
        customInput: String
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val priorHistory = _aiState.value.chatMessages
            _aiState.update {
                it.copy(
                    responseState = AiResponseState.Loading,
                    pendingAction = null,
                    pendingInput = ""
                )
            }
            if (action == AiActionType.ASK && customInput.isNotBlank()) {
                _aiState.update {
                    it.copy(chatMessages = it.chatMessages + AiChatMessage(isUser = true, text = customInput))
                }
            }
            try {
                var latest = ""
                container.aiRepository.streamAction(
                    action = action,
                    pageTitle = title,
                    pageUrl = url,
                    pageText = pageText,
                    customInput = customInput,
                    targetLanguage = _aiState.value.targetLanguage,
                    chatHistory = priorHistory
                ).collect { accumulated ->
                    latest = accumulated
                    _aiState.update { it.copy(responseState = AiResponseState.Streaming(accumulated)) }
                }
                _aiState.update { state ->
                    val updatedHistory = if (action == AiActionType.ASK && latest.isNotBlank()) {
                        state.chatMessages + AiChatMessage(isUser = false, text = latest)
                    } else state.chatMessages
                    state.copy(
                        responseState = AiResponseState.Success(latest),
                        chatMessages = updatedHistory
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BrowserViewModel", "R8 AI request failed", e)
                _aiState.update {
                    it.copy(responseState = AiResponseState.Error(e.localizedMessage ?: "R8 AI request failed."))
                }
            }
        }
    }

    fun clearAiChat() {
        _aiState.update { it.copy(chatMessages = emptyList(), responseState = AiResponseState.Idle) }
    }

    // --- Developer Tools ---
    fun inspectCurrentPage(url: String, webView: WebView?, includeLiveDom: Boolean) {
        viewModelScope.launch {
            _devToolsState.update { it.copy(isLoading = true, error = null) }
            val result = container.developerToolkitService.inspectUrlSource(url)
            _devToolsState.update {
                it.copy(
                    isLoading = false,
                    inspectionResult = result,
                    liveDomStatsJson = if (result.isR8Protected) R8_SOURCE_GUARD_MESSAGE else it.liveDomStatsJson,
                    error = result.error
                )
            }
            if (includeLiveDom && !result.isR8Protected && webView != null && url.startsWith("http")) {
                R8WebViewFactory.extractReadablePageSnapshot(webView) { _, _, domStatsJson ->
                    _devToolsState.update { it.copy(liveDomStatsJson = domStatsJson) }
                }
            }
        }
    }

    fun saveHtmlSourceToDownloads(
        htmlContent: String,
        pageUrl: String,
        onResult: (String) -> Unit
    ) {
        if (DeveloperToolkitService.isProtectedR8Url(pageUrl)) {
            onResult(R8_SOURCE_GUARD_MESSAGE)
            showStatus(R8_SOURCE_GUARD_MESSAGE)
            return
        }
        if (htmlContent.isBlank()) {
            val msg = "No HTML code available to download."
            onResult(msg)
            showStatus(msg)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val rawHost = runCatching { Uri.parse(pageUrl).host }.getOrNull().orEmpty()
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "webpage" }
            val fileName = "${rawHost}_source_${System.currentTimeMillis() / 1000}.html"
            val result = downloadManager.storageManager.saveTextToDestination(
                content = htmlContent,
                rawFileName = fileName,
                mimeType = "text/html",
                destination = DownloadDestination.PUBLIC_GALLERY
            )
            result.onSuccess { (localPath, mediaUri) ->
                val savedDest = if (mediaUri.isNotBlank()) DownloadDestination.PUBLIC_GALLERY else DownloadDestination.PRIVATE_R8
                val sizeBytes = htmlContent.toByteArray(Charsets.UTF_8).size.toLong()
                container.database.downloadDao().insert(
                    DownloadRecordEntity(
                        fileName = fileName,
                        sourceUrl = pageUrl,
                        mimeType = "text/html",
                        destination = savedDest.name,
                        localPath = localPath,
                        mediaStoreUri = mediaUri,
                        totalBytes = sizeBytes,
                        downloadedBytes = sizeBytes,
                        status = com.example.database.DownloadStatus.COMPLETED.name
                    )
                )
                val msg = if (mediaUri.isNotBlank()) {
                    "Downloaded $fileName to Downloads/R8 World"
                } else {
                    "Downloaded $fileName to R8 World Downloads"
                }
                withContext(Dispatchers.Main) { onResult(msg) }
                showStatus(msg)
            }.onFailure { err ->
                val msg = "Download failed: ${err.localizedMessage ?: "Unknown error"}"
                withContext(Dispatchers.Main) { onResult(msg) }
                showStatus(msg)
            }
        }
    }

    fun testDohLookup(host: String) {
        viewModelScope.launch {
            val res = networkManager.testDnsOverHttps(host, settings.value.customDnsUrl)
            _devToolsState.update { it.copy(dohResult = res) }
        }
    }

    // --- Privacy & Data Clearing ---
    fun clearWebCache() {
        val activeId = tabManager.state.value.activeTabId
        activeId?.let { tabManager.getWebView(it)?.clearCache(true) }
        showStatus("Web cache cleared")
    }

    fun clearCookiesAndSiteData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        showStatus("Cookies and website storage cleared")
    }

    fun clearAllBrowsingData() {
        clearAllHistory()
        clearWebCache()
        clearCookiesAndSiteData()
        showStatus("All browsing history, cache, and cookies cleared")
    }

    // --- Cloud Sync & Auth ---
    fun attemptSilentSignIn(activityContext: Context) {
        viewModelScope.launch {
            cloudSync.attemptSilentSignIn(activityContext)
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _isSyncBusy.value = true
            val res = cloudSync.signInWithGoogle(activityContext)
            _isSyncBusy.value = false
            res.onSuccess { user ->
                showStatus("Signed in as ${user.email ?: user.displayName ?: "Google User"}")
            }.onFailure { err ->
                if (err !is androidx.credentials.exceptions.GetCredentialCancellationException) {
                    showStatus("Sign-in failed: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    fun signOut(activityContext: Context) {
        viewModelScope.launch {
            cloudSync.signOut(activityContext)
            showStatus("Signed out (Guest mode active)")
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            _isSyncBusy.value = true
            val res = cloudSync.syncUpNow(settings.value)
            _isSyncBusy.value = false
            res.onSuccess { showStatus(it) }
                .onFailure { showStatus("Sync failed: ${it.localizedMessage}") }
        }
    }

    fun restoreCloudNow() {
        viewModelScope.launch {
            _isSyncBusy.value = true
            val res = cloudSync.restoreFromCloud()
            _isSyncBusy.value = false
            res.onSuccess { showStatus(it) }
                .onFailure { showStatus("Restore failed: ${it.localizedMessage}") }
        }
    }

    suspend fun exportLocalBackupJson(): String = withContext(Dispatchers.IO) {
        cloudSync.exportLocalBackupJson()
    }

    fun importLocalBackupJson(raw: String) {
        viewModelScope.launch {
            val res = cloudSync.importLocalBackupJson(raw)
            res.onSuccess { showStatus(it) }
                .onFailure { showStatus("Backup restore failed: ${it.localizedMessage}") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tts?.stop()
        tts?.shutdown()
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    BrowserViewModel(appContext.applicationContext, container)
                }
            }
    }
}
