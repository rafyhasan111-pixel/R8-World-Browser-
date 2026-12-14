package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "r8_world_prefs")

enum class DownloadDestinationPreference {
    PRIVATE_R8,
    PUBLIC_GALLERY
}

enum class HomepageWallpaper(val id: String, val label: String) {
    AURORA_CYAN("aurora_cyan", "Aurora Cyan"),
    ICE_HORIZON("ice_horizon", "Ice Horizon"),
    COBALT_NEBULA("cobalt_nebula", "Cobalt Nebula"),
    MINIMAL_SLATE("minimal_slate", "Minimal Slate")
}

data class BrowserSettingsState(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val searchEngineId: String = "google",
    val customSearchUrlTemplate: String = "https://www.google.com/search?q=%s",
    val homepageShowClock: Boolean = true,
    val homepageShowShortcuts: Boolean = true,
    val homepageWallpaperId: String = HomepageWallpaper.AURORA_CYAN.id,
    val defaultDesktopMode: Boolean = false,
    val customUserAgent: String = "",
    val adBlockEnabled: Boolean = true,
    val httpsOnlyEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val saveBrowsingHistory: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val siteCameraAllowed: Boolean = false,
    val siteMicAllowed: Boolean = false,
    val siteLocationAllowed: Boolean = false,
    val dataSaverEnabled: Boolean = false,
    val defaultDownloadDestination: DownloadDestinationPreference = DownloadDestinationPreference.PRIVATE_R8,
    val askDownloadDestinationEachTime: Boolean = true,
    val pinLockEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricLockEnabled: Boolean = false,
    val fontSizePercent: Int = 100,
    val notificationsEnabled: Boolean = true,
    val languageCode: String = "en",
    val backgroundAudioEnabled: Boolean = true,
    val historySyncConsent: Boolean = false,
    val telegramChannelTitle: String = "R8 World Official Channel",
    val telegramChannelUrl: String = "https://t.me/r8world",
    val customDnsUrl: String = "https://dns.google/dns-query",
    val proxyHostPort: String = "",
    val filterListLastUpdatedMs: Long = 0L
)

class BrowserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine_id")
        val CUSTOM_SEARCH_URL = stringPreferencesKey("custom_search_url")
        val SHOW_CLOCK = booleanPreferencesKey("homepage_show_clock")
        val SHOW_SHORTCUTS = booleanPreferencesKey("homepage_show_shortcuts")
        val WALLPAPER_ID = stringPreferencesKey("homepage_wallpaper_id")
        val DEFAULT_DESKTOP = booleanPreferencesKey("default_desktop_mode")
        val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")
        val ADBLOCK_ENABLED = booleanPreferencesKey("adblock_enabled")
        val HTTPS_ONLY = booleanPreferencesKey("https_only_enabled")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val JS_ENABLED = booleanPreferencesKey("js_enabled")
        val SAVE_HISTORY = booleanPreferencesKey("save_browsing_history")
        val SAFE_BROWSING = booleanPreferencesKey("safe_browsing_enabled")
        val SITE_CAMERA = booleanPreferencesKey("site_camera_allowed")
        val SITE_MIC = booleanPreferencesKey("site_mic_allowed")
        val SITE_LOCATION = booleanPreferencesKey("site_location_allowed")
        val DATA_SAVER = booleanPreferencesKey("data_saver_enabled")
        val DOWNLOAD_DEST = stringPreferencesKey("default_download_dest")
        val ASK_DOWNLOAD_DEST = booleanPreferencesKey("ask_download_dest")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val FONT_SIZE_PERCENT = intPreferencesKey("font_size_percent")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val BACKGROUND_AUDIO = booleanPreferencesKey("background_audio_enabled")
        val HISTORY_SYNC_CONSENT = booleanPreferencesKey("history_sync_consent")
        val TELEGRAM_TITLE = stringPreferencesKey("telegram_channel_title")
        val TELEGRAM_URL = stringPreferencesKey("telegram_channel_url")
        val CUSTOM_DNS = stringPreferencesKey("custom_dns_url")
        val PROXY_HOST_PORT = stringPreferencesKey("proxy_host_port")
        val FILTER_LIST_UPDATED = longPreferencesKey("filter_list_updated_ms")
    }

    val settingsFlow: Flow<BrowserSettingsState> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME] ?: ThemePreference.DARK.name
        val theme = ThemePreference.entries.firstOrNull { it.name == themeStr } ?: ThemePreference.DARK
        val destStr = prefs[Keys.DOWNLOAD_DEST] ?: DownloadDestinationPreference.PRIVATE_R8.name
        val dest = DownloadDestinationPreference.entries.firstOrNull { it.name == destStr }
            ?: DownloadDestinationPreference.PRIVATE_R8

        BrowserSettingsState(
            themePreference = theme,
            searchEngineId = prefs[Keys.SEARCH_ENGINE] ?: "google",
            customSearchUrlTemplate = prefs[Keys.CUSTOM_SEARCH_URL] ?: "https://www.google.com/search?q=%s",
            homepageShowClock = prefs[Keys.SHOW_CLOCK] ?: true,
            homepageShowShortcuts = prefs[Keys.SHOW_SHORTCUTS] ?: true,
            homepageWallpaperId = prefs[Keys.WALLPAPER_ID] ?: HomepageWallpaper.AURORA_CYAN.id,
            defaultDesktopMode = prefs[Keys.DEFAULT_DESKTOP] ?: false,
            customUserAgent = prefs[Keys.CUSTOM_USER_AGENT] ?: "",
            adBlockEnabled = prefs[Keys.ADBLOCK_ENABLED] ?: true,
            httpsOnlyEnabled = prefs[Keys.HTTPS_ONLY] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: true,
            javaScriptEnabled = prefs[Keys.JS_ENABLED] ?: true,
            saveBrowsingHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            safeBrowsingEnabled = prefs[Keys.SAFE_BROWSING] ?: true,
            siteCameraAllowed = prefs[Keys.SITE_CAMERA] ?: false,
            siteMicAllowed = prefs[Keys.SITE_MIC] ?: false,
            siteLocationAllowed = prefs[Keys.SITE_LOCATION] ?: false,
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            defaultDownloadDestination = dest,
            askDownloadDestinationEachTime = prefs[Keys.ASK_DOWNLOAD_DEST] ?: true,
            pinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            fontSizePercent = prefs[Keys.FONT_SIZE_PERCENT] ?: 100,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO] ?: true,
            historySyncConsent = prefs[Keys.HISTORY_SYNC_CONSENT] ?: false,
            telegramChannelTitle = prefs[Keys.TELEGRAM_TITLE] ?: "R8 World Official Channel",
            telegramChannelUrl = prefs[Keys.TELEGRAM_URL] ?: "https://t.me/r8world",
            customDnsUrl = prefs[Keys.CUSTOM_DNS] ?: "https://dns.google/dns-query",
            proxyHostPort = prefs[Keys.PROXY_HOST_PORT] ?: "",
            filterListLastUpdatedMs = prefs[Keys.FILTER_LIST_UPDATED] ?: 0L
        )
    }

    suspend fun setTheme(theme: ThemePreference) = context.dataStore.edit { it[Keys.THEME] = theme.name }

    suspend fun setSearchEngine(id: String, customTemplate: String? = null) = context.dataStore.edit {
        it[Keys.SEARCH_ENGINE] = id
        if (customTemplate != null) {
            it[Keys.CUSTOM_SEARCH_URL] = customTemplate
        }
    }

    suspend fun setHomepageOptions(showClock: Boolean? = null, showShortcuts: Boolean? = null, wallpaperId: String? = null) =
        context.dataStore.edit {
            if (showClock != null) it[Keys.SHOW_CLOCK] = showClock
            if (showShortcuts != null) it[Keys.SHOW_SHORTCUTS] = showShortcuts
            if (wallpaperId != null) it[Keys.WALLPAPER_ID] = wallpaperId
        }

    suspend fun setDesktopMode(enabled: Boolean) = context.dataStore.edit { it[Keys.DEFAULT_DESKTOP] = enabled }

    suspend fun setCustomUserAgent(ua: String) = context.dataStore.edit { it[Keys.CUSTOM_USER_AGENT] = ua }

    suspend fun setAdBlockEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.ADBLOCK_ENABLED] = enabled }

    suspend fun setHttpsOnly(enabled: Boolean) = context.dataStore.edit { it[Keys.HTTPS_ONLY] = enabled }

    suspend fun setBlockThirdPartyCookies(blocked: Boolean) = context.dataStore.edit { it[Keys.BLOCK_3P_COOKIES] = blocked }

    suspend fun setJavaScriptEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.JS_ENABLED] = enabled }

    suspend fun setSaveHistory(enabled: Boolean) = context.dataStore.edit { it[Keys.SAVE_HISTORY] = enabled }

    suspend fun setSafeBrowsing(enabled: Boolean) = context.dataStore.edit { it[Keys.SAFE_BROWSING] = enabled }

    suspend fun setSitePermissions(camera: Boolean? = null, mic: Boolean? = null, location: Boolean? = null) =
        context.dataStore.edit {
            if (camera != null) it[Keys.SITE_CAMERA] = camera
            if (mic != null) it[Keys.SITE_MIC] = mic
            if (location != null) it[Keys.SITE_LOCATION] = location
        }

    suspend fun setDataSaver(enabled: Boolean) = context.dataStore.edit { it[Keys.DATA_SAVER] = enabled }

    suspend fun setDownloadSettings(defaultDest: DownloadDestinationPreference? = null, askEachTime: Boolean? = null) =
        context.dataStore.edit {
            if (defaultDest != null) it[Keys.DOWNLOAD_DEST] = defaultDest.name
            if (askEachTime != null) it[Keys.ASK_DOWNLOAD_DEST] = askEachTime
        }

    suspend fun configurePinLock(enabled: Boolean, pin: String? = null) = context.dataStore.edit {
        it[Keys.PIN_LOCK_ENABLED] = enabled
        if (enabled && !pin.isNullOrBlank()) {
            val salt = SecurityUtils.generateSalt()
            it[Keys.PIN_SALT] = salt
            it[Keys.PIN_HASH] = SecurityUtils.hashPin(pin, salt)
        } else if (!enabled) {
            it[Keys.PIN_SALT] = ""
            it[Keys.PIN_HASH] = ""
        }
    }

    suspend fun setBiometricLock(enabled: Boolean) = context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }

    suspend fun setFontSizePercent(percent: Int) = context.dataStore.edit {
        it[Keys.FONT_SIZE_PERCENT] = percent.coerceIn(75, 160)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }

    suspend fun setLanguageCode(code: String) = context.dataStore.edit { it[Keys.LANGUAGE_CODE] = code }

    suspend fun setBackgroundAudio(enabled: Boolean) = context.dataStore.edit { it[Keys.BACKGROUND_AUDIO] = enabled }

    suspend fun setHistorySyncConsent(consent: Boolean) = context.dataStore.edit { it[Keys.HISTORY_SYNC_CONSENT] = consent }

    suspend fun setTelegramChannel(title: String, rawUrl: String) = context.dataStore.edit {
        it[Keys.TELEGRAM_TITLE] = title.ifBlank { "R8 World Official Channel" }
        it[Keys.TELEGRAM_URL] = SecurityUtils.normalizeTelegramUrl(rawUrl)
    }

    suspend fun setNetworkConfig(customDns: String? = null, proxyHostPort: String? = null) = context.dataStore.edit {
        if (customDns != null) it[Keys.CUSTOM_DNS] = customDns
        if (proxyHostPort != null) it[Keys.PROXY_HOST_PORT] = proxyHostPort
    }

    suspend fun updateFilterListTimestamp(timestampMs: Long) = context.dataStore.edit {
        it[Keys.FILTER_LIST_UPDATED] = timestampMs
    }

    suspend fun applySyncedSettings(
        searchEngineId: String,
        showClock: Boolean,
        showShortcuts: Boolean,
        wallpaperId: String,
        defaultDesktopMode: Boolean,
        adBlockEnabled: Boolean,
        httpsOnlyEnabled: Boolean,
        historySyncConsent: Boolean,
        telegramTitle: String?,
        telegramUrl: String?
    ) = context.dataStore.edit {
        it[Keys.SEARCH_ENGINE] = searchEngineId
        it[Keys.SHOW_CLOCK] = showClock
        it[Keys.SHOW_SHORTCUTS] = showShortcuts
        it[Keys.WALLPAPER_ID] = wallpaperId
        it[Keys.DEFAULT_DESKTOP] = defaultDesktopMode
        it[Keys.ADBLOCK_ENABLED] = adBlockEnabled
        it[Keys.HTTPS_ONLY] = httpsOnlyEnabled
        it[Keys.HISTORY_SYNC_CONSENT] = historySyncConsent
        if (!telegramTitle.isNullOrBlank()) it[Keys.TELEGRAM_TITLE] = telegramTitle
        if (!telegramUrl.isNullOrBlank()) it[Keys.TELEGRAM_URL] = SecurityUtils.normalizeTelegramUrl(telegramUrl)
    }
}
