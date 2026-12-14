package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.adblock.AdBlockStats
import com.example.browser.engine.SearchEngineCatalog
import com.example.core.BrowserSettingsState
import com.example.core.DownloadDestinationPreference
import com.example.database.AdBlockRuleEntity
import com.example.database.AdBlockRuleType
import com.example.network.DohQueryResult
import com.example.network.NetworkStatusState
import com.example.sync.CloudBackupRecord
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Success
import com.example.ui.theme.R8TelegramBlue
import com.example.ui.theme.ThemePreference
import com.google.firebase.auth.FirebaseUser

enum class SettingsSection(val title: String) {
    MAIN("Settings & Hubs"),
    APPEARANCE("Appearance & Display"),
    SEARCH_ENGINE("Search Engine"),
    TELEGRAM("Telegram Channel"),
    ADBLOCK("Ad Blocker Dashboard"),
    PRIVACY_SECURITY("Privacy & Security Center"),
    DOWNLOADS("Downloads & Media"),
    NETWORK_VPN("Network & VPN"),
    CLOUD_SYNC("Cloud Sync & Backup"),
    ABOUT("About R8 World")
}

@Composable
fun SettingsScreen(
    section: SettingsSection,
    onSelectSection: (SettingsSection) -> Unit,
    settings: BrowserSettingsState,
    adBlockStats: AdBlockStats,
    adBlockRules: List<AdBlockRuleEntity>,
    networkStatus: NetworkStatusState,
    dohResult: DohQueryResult?,
    currentUser: FirebaseUser?,
    cloudBackups: List<CloudBackupRecord>,
    isSyncBusy: Boolean,
    onSetTheme: (ThemePreference) -> Unit,
    onSetFontPercent: (Int) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetDesktopDefault: (Boolean) -> Unit,
    onSetCustomUa: (String) -> Unit,
    onSetHomepageOptions: (Boolean?, Boolean?, String?) -> Unit,
    onSelectEngine: (String, String?) -> Unit,
    onSaveTelegram: (String, String) -> Unit,
    onOpenInWebView: (String) -> Unit,
    onOpenTelegramExternal: (String) -> Unit,
    onGenerateQr: (String) -> Unit,
    onToggleAdBlockGlobal: (Boolean) -> Unit,
    onAddAdRule: (String, AdBlockRuleType) -> Unit,
    onToggleAdRule: (AdBlockRuleEntity) -> Unit,
    onDeleteAdRule: (Long) -> Unit,
    onRefreshFilterLists: () -> Unit,
    onResetAdCounters: () -> Unit,
    onSetHttpsOnly: (Boolean) -> Unit,
    onSetSafeBrowsing: (Boolean) -> Unit,
    onSetBlock3pCookies: (Boolean) -> Unit,
    onSetJavaScript: (Boolean) -> Unit,
    onSetSaveHistory: (Boolean) -> Unit,
    onSetSitePermissions: (Boolean?, Boolean?, Boolean?) -> Unit,
    onConfigurePin: (Boolean, String?) -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
    onClearCookies: () -> Unit,
    onClearAllData: () -> Unit,
    onSetDownloadSettings: (DownloadDestinationPreference?, Boolean?) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetBackgroundAudio: (Boolean) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSaveNetworkConfig: (String?, String?) -> Unit,
    onApplyProxy: (String) -> Unit,
    onTestDoh: (String) -> Unit,
    onOpenSystemVpn: () -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreCloud: () -> Unit,
    onSetHistorySyncConsent: (Boolean) -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onReplayIntro: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (section != SettingsSection.MAIN) {
        BackHandler { onSelectSection(SettingsSection.MAIN) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (section != SettingsSection.MAIN) {
                        IconButton(onClick = { onSelectSection(SettingsSection.MAIN) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Settings")
                        }
                    }
                    Column {
                        Text(section.title, style = MaterialTheme.typography.headlineMedium)
                        if (section == SettingsSection.MAIN) {
                            Text(
                                "R8 WORLD • ULTIMATE EDITION • RAFI HASAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = R8Cyan
                            )
                        }
                    }
                }
            }

            if (section == SettingsSection.MAIN) {
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.Palette,
                        accent = R8Cyan,
                        title = "Appearance & Homepage",
                        subtitle = "${settings.themePreference.name} theme • Font ${settings.fontSizePercent}% • Wallpaper",
                        onClick = { onSelectSection(SettingsSection.APPEARANCE) },
                        testTag = "settings_appearance_card"
                    )
                }
                item {
                    val engine = SearchEngineCatalog.findById(settings.searchEngineId)
                    SettingsMenuCard(
                        icon = Icons.Default.Search,
                        accent = R8Cyan,
                        title = "Search Engine",
                        subtitle = "Default: ${engine.name}",
                        onClick = { onSelectSection(SettingsSection.SEARCH_ENGINE) },
                        testTag = "settings_search_card"
                    )
                }
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.Send,
                        accent = R8TelegramBlue,
                        title = "Telegram Channel",
                        subtitle = "${settings.telegramChannelTitle} (${settings.telegramChannelUrl})",
                        onClick = { onSelectSection(SettingsSection.TELEGRAM) },
                        testTag = "settings_telegram_card"
                    )
                }
                item {
                    val blockedTotal = adBlockStats.blockedAdsCount + adBlockStats.blockedTrackersCount
                    SettingsMenuCard(
                        icon = Icons.Default.Shield,
                        accent = R8Success,
                        title = "Ad Blocker Dashboard",
                        subtitle = if (settings.adBlockEnabled) "Enabled • $blockedTotal ads & trackers blocked" else "Disabled",
                        onClick = { onSelectSection(SettingsSection.ADBLOCK) },
                        testTag = "settings_adblock_card"
                    )
                }
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.Security,
                        accent = R8Cyan,
                        title = "Privacy & Security Center",
                        subtitle = "HTTPS-only, Safe Browsing, Site Permissions, PIN & Biometric Lock",
                        onClick = { onSelectSection(SettingsSection.PRIVACY_SECURITY) },
                        testTag = "settings_privacy_card"
                    )
                }
                item {
                    val destLabel = if (settings.defaultDownloadDestination == DownloadDestinationPreference.PRIVATE_R8) {
                        "R8 Private Folder"
                    } else {
                        "Phone Gallery"
                    }
                    SettingsMenuCard(
                        icon = Icons.Default.Download,
                        accent = R8Cyan,
                        title = "Downloads & Media",
                        subtitle = "Default: $destLabel • Notifications ${if (settings.notificationsEnabled) "ON" else "OFF"}",
                        onClick = { onSelectSection(SettingsSection.DOWNLOADS) },
                        testTag = "settings_downloads_card"
                    )
                }
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.Wifi,
                        accent = R8Cyan,
                        title = "Network, Proxy & VPN",
                        subtitle = "${networkStatus.transportLabel} • Data Saver ${if (settings.dataSaverEnabled) "ON" else "OFF"}",
                        onClick = { onSelectSection(SettingsSection.NETWORK_VPN) },
                        testTag = "settings_network_card"
                    )
                }
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.CloudSync,
                        accent = R8Cyan,
                        title = "Cloud Sync & JSON Backup",
                        subtitle = currentUser?.email ?: "Guest Mode (Optional Google Sync + Local Backup)",
                        onClick = { onSelectSection(SettingsSection.CLOUD_SYNC) },
                        testTag = "settings_sync_card"
                    )
                }
                item {
                    SettingsMenuCard(
                        icon = Icons.Default.Info,
                        accent = R8Cyan,
                        title = "About R8 World & Privacy Policy",
                        subtitle = "EXPLORE BEYOND LIMITS. • Developed by RAFI HASAN",
                        onClick = { onSelectSection(SettingsSection.ABOUT) },
                        testTag = "settings_about_card"
                    )
                }
            } else {
                item {
                    when (section) {
                        SettingsSection.APPEARANCE -> AppearanceSubScreen(
                            settings = settings,
                            onSetTheme = onSetTheme,
                            onSetFontPercent = onSetFontPercent,
                            onSetLanguage = onSetLanguage,
                            onSetDesktopDefault = onSetDesktopDefault,
                            onSetCustomUa = onSetCustomUa,
                            onSetHomepageOptions = onSetHomepageOptions
                        )
                        SettingsSection.SEARCH_ENGINE -> SearchEngineSubScreen(
                            settings = settings,
                            onSelectEngine = onSelectEngine
                        )
                        SettingsSection.TELEGRAM -> TelegramSubScreen(
                            settings = settings,
                            onSaveTelegram = onSaveTelegram,
                            onOpenInWebView = onOpenInWebView,
                            onOpenExternalApp = onOpenTelegramExternal,
                            onGenerateQr = onGenerateQr
                        )
                        SettingsSection.ADBLOCK -> AdBlockDashboardSubScreen(
                            settings = settings,
                            stats = adBlockStats,
                            rules = adBlockRules,
                            onToggleGlobal = onToggleAdBlockGlobal,
                            onAddRule = onAddAdRule,
                            onToggleRule = onToggleAdRule,
                            onDeleteRule = onDeleteAdRule,
                            onRefreshFilterLists = onRefreshFilterLists,
                            onResetCounters = onResetAdCounters
                        )
                        SettingsSection.PRIVACY_SECURITY -> PrivacySecuritySubScreen(
                            settings = settings,
                            onSetHttpsOnly = onSetHttpsOnly,
                            onSetSafeBrowsing = onSetSafeBrowsing,
                            onSetBlock3pCookies = onSetBlock3pCookies,
                            onSetJavaScript = onSetJavaScript,
                            onSetSaveHistory = onSetSaveHistory,
                            onSetSitePermissions = onSetSitePermissions,
                            onConfigurePin = onConfigurePin,
                            onSetBiometric = onSetBiometric,
                            onLockNow = onLockNow,
                            onClearHistory = onClearHistory,
                            onClearCache = onClearCache,
                            onClearCookies = onClearCookies,
                            onClearAllData = onClearAllData
                        )
                        SettingsSection.DOWNLOADS -> DownloadsSettingsSubScreen(
                            settings = settings,
                            onSetDownloadSettings = onSetDownloadSettings,
                            onSetNotifications = onSetNotifications,
                            onSetBackgroundAudio = onSetBackgroundAudio
                        )
                        SettingsSection.NETWORK_VPN -> NetworkVpnSubScreen(
                            settings = settings,
                            networkStatus = networkStatus,
                            dohResult = dohResult,
                            onSetDataSaver = onSetDataSaver,
                            onSaveNetworkConfig = onSaveNetworkConfig,
                            onApplyProxy = onApplyProxy,
                            onTestDoh = onTestDoh,
                            onOpenSystemVpn = onOpenSystemVpn
                        )
                        SettingsSection.CLOUD_SYNC -> CloudSyncSubScreen(
                            currentUser = currentUser,
                            settings = settings,
                            cloudBackups = cloudBackups,
                            isSyncBusy = isSyncBusy,
                            onSignInGoogle = onSignInGoogle,
                            onSignOut = onSignOut,
                            onSyncNow = onSyncNow,
                            onRestoreCloud = onRestoreCloud,
                            onSetHistorySyncConsent = onSetHistorySyncConsent,
                            onExportLocalBackup = onExportLocalBackup,
                            onImportLocalBackup = onImportLocalBackup
                        )
                        SettingsSection.ABOUT -> AboutR8WorldSubScreen(onReplayIntro = onReplayIntro)
                        SettingsSection.MAIN -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}
