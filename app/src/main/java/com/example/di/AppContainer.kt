package com.example.di

import android.content.Context
import com.example.adblock.AdBlockEngine
import com.example.ai.AiAssistantRepository
import com.example.browser.engine.SearchSuggestionService
import com.example.browser.tabs.TabManager
import com.example.core.BrowserPreferencesRepository
import com.example.database.R8WorldDatabase
import com.example.developer.DeveloperToolkitService
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadStorageManager
import com.example.network.NetworkManager
import com.example.sync.CloudSyncRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: R8WorldDatabase by lazy { R8WorldDatabase.getInstance(appContext) }
    val preferences: BrowserPreferencesRepository by lazy { BrowserPreferencesRepository(appContext) }
    val adBlockEngine: AdBlockEngine by lazy {
        AdBlockEngine(database.adBlockRuleDao(), database.sitePreferenceDao())
    }
    val networkManager: NetworkManager by lazy { NetworkManager(appContext) }
    val downloadStorageManager: DownloadStorageManager by lazy { DownloadStorageManager(appContext) }
    val downloadManager: BrowserDownloadManager by lazy {
        BrowserDownloadManager(appContext, database.downloadDao(), downloadStorageManager)
    }
    val tabManager: TabManager by lazy { TabManager(database.tabDao()) }
    val searchSuggestionService: SearchSuggestionService by lazy { SearchSuggestionService() }
    val aiRepository: AiAssistantRepository by lazy { AiAssistantRepository() }
    val developerToolkitService: DeveloperToolkitService by lazy { DeveloperToolkitService() }
    val cloudSyncRepository: CloudSyncRepository by lazy {
        CloudSyncRepository(
            context = appContext,
            bookmarkDao = database.bookmarkDao(),
            readingListDao = database.readingListDao(),
            historyDao = database.historyDao(),
            preferencesRepo = preferences
        )
    }
}
