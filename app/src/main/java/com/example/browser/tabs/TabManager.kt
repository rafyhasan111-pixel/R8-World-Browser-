package com.example.browser.tabs

import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Bundle
import android.webkit.WebView
import com.example.database.TabDao
import com.example.database.TabMetadataEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class SslWarningInfo(
    val failingUrl: String,
    val primaryError: Int,
    val issuedTo: String,
    val issuedBy: String
)

data class NetworkErrorInfo(
    val failingUrl: String,
    val errorCode: Int,
    val description: String
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val groupName: String = "General",
    val isIncognito: Boolean = false,
    val isPinned: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val zoomPercent: Int = 100,
    val lastAccessedMs: Long = System.currentTimeMillis(),
    val sslWarning: SslWarningInfo? = null,
    val networkError: NetworkErrorInfo? = null,
    val previewBitmap: Bitmap? = null,
    val savedWebViewState: Bundle? = null,
    val blockedAdsCount: Int = 0,
    val blockedTrackersCount: Int = 0
)

data class TabsUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String? = null,
    val recentlyClosed: List<BrowserTab> = emptyList(),
    val activeWebViewCount: Int = 0,
    val memoryPressureNote: String = ""
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}

class TabManager(
    private val tabDao: TabDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(TabsUiState())
    val state: StateFlow<TabsUiState> = _state.asStateFlow()

    // Pool of live WebViews keyed by tab ID (capped for low-memory safety)
    private val liveWebViews = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private var maxLiveWebViews = 5

    init {
        scope.launch {
            val restored = tabDao.getPersistedTabsOnce()
            if (restored.isNotEmpty()) {
                val tabs = restored.map {
                    BrowserTab(
                        id = it.id,
                        title = it.title,
                        url = it.url,
                        groupName = it.groupName,
                        isIncognito = false,
                        isPinned = it.isPinned,
                        lastAccessedMs = it.lastAccessedMs
                    )
                }
                val activeId = restored.firstOrNull { it.isActive }?.id ?: tabs.first().id
                _state.update { it.copy(tabs = tabs, activeTabId = activeId) }
            } else {
                val initial = BrowserTab(title = "Home", url = "")
                _state.update { it.copy(tabs = listOf(initial), activeTabId = initial.id) }
            }
        }
    }

    fun registerWebView(tabId: String, webView: WebView) {
        liveWebViews[tabId] = webView
        enforceMemoryCap()
        _state.update { it.copy(activeWebViewCount = liveWebViews.size) }
    }

    fun getWebView(tabId: String): WebView? = liveWebViews[tabId]

    fun createTab(
        url: String = "",
        title: String = if (url.isBlank()) "Home" else url,
        isIncognito: Boolean = false,
        groupName: String = if (isIncognito) "Incognito" else "General",
        desktopMode: Boolean = false,
        switchTo: Boolean = true
    ): BrowserTab {
        val newTab = BrowserTab(
            id = UUID.randomUUID().toString(),
            title = title,
            url = url,
            groupName = groupName,
            isIncognito = isIncognito,
            isDesktopMode = desktopMode,
            lastAccessedMs = System.currentTimeMillis()
        )
        _state.update { current ->
            current.copy(
                tabs = current.tabs + newTab,
                activeTabId = if (switchTo) newTab.id else current.activeTabId
            )
        }
        persistTabs()
        return newTab
    }

    fun switchTab(tabId: String) {
        _state.update { current ->
            val updated = current.tabs.map {
                if (it.id == tabId) it.copy(lastAccessedMs = System.currentTimeMillis()) else it
            }
            current.copy(tabs = updated, activeTabId = tabId)
        }
        persistTabs()
    }

    fun duplicateTab(tabId: String): BrowserTab? {
        val source = _state.value.tabs.firstOrNull { it.id == tabId } ?: return null
        return createTab(
            url = source.url,
            title = source.title,
            isIncognito = source.isIncognito,
            groupName = source.groupName,
            desktopMode = source.isDesktopMode,
            switchTo = true
        )
    }

    fun closeTab(tabId: String) {
        liveWebViews.remove(tabId)?.let { destroyWebViewSafely(it) }
        _state.update { current ->
            val target = current.tabs.firstOrNull { it.id == tabId }
            val remaining = current.tabs.filterNot { it.id == tabId }
            val nextActive = if (current.activeTabId == tabId) {
                remaining.lastOrNull()?.id
            } else {
                current.activeTabId
            }
            val closedHistory = if (target != null && !target.isIncognito && target.url.isNotBlank()) {
                (listOf(target.copy(previewBitmap = null, savedWebViewState = null)) + current.recentlyClosed).take(15)
            } else {
                current.recentlyClosed
            }
            if (remaining.isEmpty()) {
                val fresh = BrowserTab(title = "Home", url = "")
                current.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    recentlyClosed = closedHistory,
                    activeWebViewCount = liveWebViews.size
                )
            } else {
                current.copy(
                    tabs = remaining,
                    activeTabId = nextActive,
                    recentlyClosed = closedHistory,
                    activeWebViewCount = liveWebViews.size
                )
            }
        }
        persistTabs()
    }

    fun closeAllTabs(incognitoOnly: Boolean = false) {
        val toClose = _state.value.tabs.filter { !incognitoOnly || it.isIncognito }
        toClose.forEach { tab ->
            liveWebViews.remove(tab.id)?.let { destroyWebViewSafely(it) }
        }
        _state.update { current ->
            val remaining = if (incognitoOnly) current.tabs.filterNot { it.isIncognito } else emptyList()
            val closedCandidates = toClose.filter { !it.isIncognito && it.url.isNotBlank() }
                .map { it.copy(previewBitmap = null, savedWebViewState = null) }
            val newClosed = (closedCandidates + current.recentlyClosed).take(15)
            if (remaining.isEmpty()) {
                val fresh = BrowserTab(title = "Home", url = "")
                current.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    recentlyClosed = newClosed,
                    activeWebViewCount = liveWebViews.size
                )
            } else {
                val nextActive = if (remaining.any { it.id == current.activeTabId }) current.activeTabId else remaining.last().id
                current.copy(
                    tabs = remaining,
                    activeTabId = nextActive,
                    recentlyClosed = newClosed,
                    activeWebViewCount = liveWebViews.size
                )
            }
        }
        persistTabs()
    }

    fun reopenLastClosedTab(): BrowserTab? {
        val closed = _state.value.recentlyClosed.firstOrNull() ?: return null
        val reopened = closed.copy(
            id = UUID.randomUUID().toString(),
            lastAccessedMs = System.currentTimeMillis()
        )
        _state.update { current ->
            current.copy(
                tabs = current.tabs + reopened,
                activeTabId = reopened.id,
                recentlyClosed = current.recentlyClosed.drop(1)
            )
        }
        persistTabs()
        return reopened
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        var urlOrTitleChanged = false
        _state.update { current ->
            val updated = current.tabs.map { tab ->
                if (tab.id == tabId) {
                    val next = transform(tab)
                    if (next.url != tab.url || next.title != tab.title || next.groupName != tab.groupName) {
                        urlOrTitleChanged = true
                    }
                    next
                } else {
                    tab
                }
            }
            current.copy(tabs = updated)
        }
        if (urlOrTitleChanged) {
            persistTabs()
        }
    }

    fun setTabGroup(tabId: String, groupName: String) {
        updateTab(tabId) { it.copy(groupName = groupName.ifBlank { "General" }) }
    }

    fun onTrimMemory(level: Int) {
        val targetCap = if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) 2 else 4
        maxLiveWebViews = targetCap
        enforceMemoryCap()
        _state.update {
            it.copy(
                activeWebViewCount = liveWebViews.size,
                memoryPressureNote = "Memory optimizer suspended inactive background WebViews (cap $targetCap)"
            )
        }
    }

    private fun enforceMemoryCap() {
        val activeId = _state.value.activeTabId
        while (liveWebViews.size > maxLiveWebViews) {
            val victimEntry = liveWebViews.entries.firstOrNull { it.key != activeId } ?: break
            val victimId = victimEntry.key
            val victimWebView = liveWebViews.remove(victimId) ?: continue
            val bundle = Bundle()
            runCatching { victimWebView.saveState(bundle) }
            updateTab(victimId) { it.copy(savedWebViewState = bundle) }
            destroyWebViewSafely(victimWebView)
        }
    }

    private fun destroyWebViewSafely(webView: WebView) {
        runCatching {
            webView.stopLoading()
            webView.onPause()
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    private fun persistTabs() {
        val snapshot = _state.value
        scope.launch {
            val entities = snapshot.tabs
                .filter { !it.isIncognito }
                .mapIndexed { index, tab ->
                    TabMetadataEntity(
                        id = tab.id,
                        title = tab.title.take(200),
                        url = tab.url.take(2000),
                        groupName = tab.groupName,
                        isIncognito = false,
                        isPinned = tab.isPinned,
                        isActive = tab.id == snapshot.activeTabId,
                        lastAccessedMs = tab.lastAccessedMs,
                        orderIndex = index
                    )
                }
            tabDao.clearPersistedTabs()
            if (entities.isNotEmpty()) {
                tabDao.upsertAll(entities)
            }
        }
    }
}
