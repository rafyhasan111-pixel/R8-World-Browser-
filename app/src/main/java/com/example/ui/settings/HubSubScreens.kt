package com.example.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.adblock.AdBlockStats
import com.example.browser.engine.SearchEngineCatalog
import com.example.core.BrowserSettingsState
import com.example.core.DownloadDestinationPreference
import com.example.core.HomepageWallpaper
import com.example.core.SecurityUtils
import com.example.database.AdBlockRuleEntity
import com.example.database.AdBlockRuleType
import com.example.network.DohQueryResult
import com.example.network.NetworkStatusState
import com.example.sync.CloudBackupRecord
import com.example.ui.components.formatBytes
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Error
import com.example.ui.theme.R8Success
import com.example.ui.theme.R8TelegramBlue
import com.example.ui.theme.R8Warning
import com.example.ui.theme.ThemePreference
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
fun AppearanceSubScreen(
    settings: BrowserSettingsState,
    onSetTheme: (ThemePreference) -> Unit,
    onSetFontPercent: (Int) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetDesktopDefault: (Boolean) -> Unit,
    onSetCustomUa: (String) -> Unit,
    onSetHomepageOptions: (Boolean?, Boolean?, String?) -> Unit
) {
    var uaInput by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePreference.entries.forEach { pref ->
                FilterChip(
                    selected = settings.themePreference == pref,
                    onClick = { onSetTheme(pref) },
                    label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Webpage Font Size: ${settings.fontSizePercent}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = settings.fontSizePercent.toFloat(),
                    onValueChange = { onSetFontPercent((it.toInt() / 5) * 5) },
                    valueRange = 75f..160f
                )
            }
        }

        Text("Preferred Language", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("en" to "English", "bn" to "বাংলা", "es" to "Español", "ar" to "العربية").forEach { (code, name) ->
                FilterChip(
                    selected = settings.languageCode == code,
                    onClick = { onSetLanguage(code) },
                    label = { Text(name) }
                )
            }
        }

        SettingsToggleRow(
            title = "Default Desktop Mode",
            subtitle = "Request desktop versions of websites by default on new tabs",
            checked = settings.defaultDesktopMode,
            onCheckedChange = onSetDesktopDefault
        )
        SettingsToggleRow(
            title = "Homepage Clock & Date",
            subtitle = "Display live clock and date below the R8 WORLD banner",
            checked = settings.homepageShowClock,
            onCheckedChange = { onSetHomepageOptions(it, null, null) }
        )
        SettingsToggleRow(
            title = "Homepage Quick Shortcuts",
            subtitle = "Show quick website shortcuts grid on Home",
            checked = settings.homepageShowShortcuts,
            onCheckedChange = { onSetHomepageOptions(null, it, null) }
        )

        Text("Homepage Wallpaper", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomepageWallpaper.entries.forEach { wp ->
                val selected = settings.homepageWallpaperId == wp.id
                val previewRes = when (wp) {
                    HomepageWallpaper.AURORA_CYAN -> R.drawable.img_wallpaper_aurora
                    HomepageWallpaper.ICE_HORIZON -> R.drawable.img_wallpaper_horizon
                    HomepageWallpaper.COBALT_NEBULA -> R.drawable.img_wallpaper_nebula
                    HomepageWallpaper.MINIMAL_SLATE -> null
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) R8Cyan else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onSetHomepageOptions(null, null, wp.id) }
                        .padding(6.dp)
                ) {
                    if (previewRes != null) {
                        Image(
                            painter = painterResource(id = previewRes),
                            contentDescription = wp.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(wp.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        OutlinedTextField(
            value = uaInput,
            onValueChange = { uaInput = it },
            label = { Text("Custom User-Agent (leave blank for default)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSetCustomUa(uaInput.trim()) }) { Text("Apply User-Agent") }
            OutlinedButton(onClick = { uaInput = ""; onSetCustomUa("") }) { Text("Reset") }
        }
    }
}

@Composable
fun SearchEngineSubScreen(
    settings: BrowserSettingsState,
    onSelectEngine: (id: String, customTemplate: String?) -> Unit
) {
    var customTemplate by remember(settings.customSearchUrlTemplate) { mutableStateOf(settings.customSearchUrlTemplate) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Default Search Engine", style = MaterialTheme.typography.titleSmall)
        SearchEngineCatalog.builtInEngines.forEach { engine ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectEngine(engine.id, null) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.searchEngineId == engine.id,
                        onClick = { onSelectEngine(engine.id, null) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(engine.name, style = MaterialTheme.typography.titleSmall)
                        Text(engine.searchTemplate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        OutlinedTextField(
            value = customTemplate,
            onValueChange = { customTemplate = it },
            label = { Text("Custom Search URL Template (use %s for query)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { onSelectEngine("custom", customTemplate.trim()) }) {
            Text("Use Custom Engine")
        }
    }
}

@Composable
fun TelegramSubScreen(
    settings: BrowserSettingsState,
    onSaveTelegram: (title: String, url: String) -> Unit,
    onOpenInWebView: (String) -> Unit,
    onOpenExternalApp: (String) -> Unit,
    onGenerateQr: (String) -> Unit
) {
    var title by remember(settings.telegramChannelTitle) { mutableStateOf(settings.telegramChannelTitle) }
    var urlInput by remember(settings.telegramChannelUrl) { mutableStateOf(settings.telegramChannelUrl) }
    val normalized = SecurityUtils.normalizeTelegramUrl(urlInput)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = R8TelegramBlue.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Send, contentDescription = null, tint = R8TelegramBlue)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("Telegram Channel Integration", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Connect your official Telegram channel to the Home card, quick shortcut, QR share, and Cloud Sync.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Channel Display Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_telegram_title")
        )
        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = { Text("Telegram @username or t.me URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_telegram_url")
        )
        Text("Normalized link: $normalized", style = MaterialTheme.typography.labelSmall, color = R8TelegramBlue)

        Button(
            onClick = { onSaveTelegram(title, urlInput) },
            colors = ButtonDefaults.buttonColors(containerColor = R8TelegramBlue),
            modifier = Modifier.fillMaxWidth().testTag("settings_save_telegram")
        ) {
            Text("Save Telegram Channel", color = Color.White)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onOpenInWebView(normalized) }, modifier = Modifier.weight(1f)) {
                Text("Open WebView")
            }
            OutlinedButton(onClick = { onOpenExternalApp(normalized) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Telegram App")
            }
            IconButton(onClick = { onGenerateQr(normalized) }) {
                Icon(Icons.Default.QrCode2, contentDescription = "Telegram QR Code")
            }
        }
    }
}

@Composable
fun AdBlockDashboardSubScreen(
    settings: BrowserSettingsState,
    stats: AdBlockStats,
    rules: List<AdBlockRuleEntity>,
    onToggleGlobal: (Boolean) -> Unit,
    onAddRule: (String, AdBlockRuleType) -> Unit,
    onToggleRule: (AdBlockRuleEntity) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onRefreshFilterLists: () -> Unit,
    onResetCounters: () -> Unit
) {
    var domainInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AdBlockRuleType.BLOCK_AD) }
    val dateFmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggleRow(
            title = "R8 Ad & Tracker Shield",
            subtitle = "Intercept third-party ad & tracker requests inside WebView",
            checked = settings.adBlockEnabled,
            onCheckedChange = onToggleGlobal,
            modifier = Modifier.testTag("adblock_global_toggle")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCounterCard("Blocked Ads", stats.blockedAdsCount.toString(), R8Cyan, Modifier.weight(1f))
            StatCounterCard("Trackers Stopped", stats.blockedTrackersCount.toString(), R8Success, Modifier.weight(1f))
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Filter Lists: ${stats.builtInRuleCount} EasyList/EasyPrivacy rules + ${stats.customRuleCount} custom rules",
                    style = MaterialTheme.typography.titleSmall
                )
                val updatedLabel = if (settings.filterListLastUpdatedMs > 0L) {
                    "Last refreshed: ${dateFmt.format(Date(settings.filterListLastUpdatedMs))}"
                } else {
                    "Built-in filter lists ready (periodic refresh active)"
                }
                Text(updatedLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRefreshFilterLists) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Update Lists")
                    }
                    OutlinedButton(onClick = onResetCounters) { Text("Reset Counts") }
                }
            }
        }

        Text("Add Custom Rule / Whitelist", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                AdBlockRuleType.BLOCK_AD to "Block Ad",
                AdBlockRuleType.BLOCK_TRACKER to "Block Tracker",
                AdBlockRuleType.WHITELIST_SITE to "Whitelist Site"
            ).forEach { (type, label) ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    label = { Text(label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = domainInput,
                onValueChange = { domainInput = it },
                label = { Text("Domain (e.g. ads.example.com)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                if (domainInput.isNotBlank()) {
                    onAddRule(domainInput, selectedType)
                    domainInput = ""
                }
            }) { Text("Add") }
        }

        if (rules.isNotEmpty()) {
            Text("Custom & Whitelist Rules (${rules.size})", style = MaterialTheme.typography.titleSmall)
            rules.forEach { rule ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.pattern, style = MaterialTheme.typography.titleSmall)
                            Text(rule.ruleType, style = MaterialTheme.typography.labelSmall, color = R8Cyan)
                        }
                        Switch(checked = rule.isEnabled, onCheckedChange = { onToggleRule(rule) })
                        IconButton(onClick = { onDeleteRule(rule.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete rule")
                        }
                    }
                }
            }
        }

        if (stats.recentEvents.isNotEmpty()) {
            Text("Recent Blocked Requests", style = MaterialTheme.typography.titleSmall)
            stats.recentEvents.take(10).forEach { ev ->
                Text(
                    text = "[${ev.category}] ${ev.host} (on ${ev.pageHost.ifBlank { "page" }})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = R8Warning.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = R8Warning)
                Text(
                    text = stringResource(R.string.adblock_limitation_note),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatCounterCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.14f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun PrivacySecuritySubScreen(
    settings: BrowserSettingsState,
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
    onClearAllData: () -> Unit
) {
    var showPinDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingsToggleRow("HTTPS-Only Mode", "Upgrade HTTP navigations to HTTPS automatically", settings.httpsOnlyEnabled, onSetHttpsOnly)
        SettingsToggleRow("Safe Browsing", "Warn against known phishing and malware sites in WebView", settings.safeBrowsingEnabled, onSetSafeBrowsing)
        SettingsToggleRow("Block Third-Party Cookies", "Prevent cross-site cookie tracking", settings.blockThirdPartyCookies, onSetBlock3pCookies)
        SettingsToggleRow("Enable JavaScript", "Required by most modern interactive websites", settings.javaScriptEnabled, onSetJavaScript)
        SettingsToggleRow("Save Browsing History", "Incognito tabs never save history regardless of this setting", settings.saveBrowsingHistory, onSetSaveHistory)

        Text("Website Hardware Permissions", style = MaterialTheme.typography.titleSmall)
        SettingsToggleRow(
            title = "Allow Site Camera Requests",
            subtitle = "Websites can prompt for camera when granted",
            checked = settings.siteCameraAllowed,
            onCheckedChange = { onSetSitePermissions(it, null, null) }
        )
        SettingsToggleRow(
            title = "Allow Site Microphone Requests",
            subtitle = "Websites can prompt for microphone when granted",
            checked = settings.siteMicAllowed,
            onCheckedChange = { onSetSitePermissions(null, it, null) }
        )
        SettingsToggleRow(
            title = "Allow Site Location Requests",
            subtitle = "Websites can prompt for geolocation when granted",
            checked = settings.siteLocationAllowed,
            onCheckedChange = { onSetSitePermissions(null, null, it) }
        )

        Text("App Lock Vault", style = MaterialTheme.typography.titleSmall)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("PIN Lock", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.pinLockEnabled) "Enabled (salted SHA-256 hash)" else "Disabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { showPinDialog = true }) {
                            Text(if (settings.pinLockEnabled) "Change" else "Set PIN")
                        }
                        if (settings.pinLockEnabled) {
                            TextButton(onClick = { onConfigurePin(false, null) }) { Text("Disable") }
                        }
                    }
                }
            }
        }
        SettingsToggleRow("Biometric Unlock", "Unlock R8 World with fingerprint or device screen lock", settings.biometricLockEnabled, onSetBiometric)
        if (settings.pinLockEnabled || settings.biometricLockEnabled) {
            OutlinedButton(onClick = onLockNow, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lock R8 World Now")
            }
        }

        Text("Clear Browsing Data", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClearHistory, modifier = Modifier.weight(1f)) { Text("History") }
            OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f)) { Text("Cache") }
            OutlinedButton(onClick = onClearCookies, modifier = Modifier.weight(1f)) { Text("Cookies") }
        }
        Button(
            onClick = onClearAllData,
            colors = ButtonDefaults.buttonColors(containerColor = R8Error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Clear All Browsing Data", color = Color.White)
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Configure R8 Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8) newPin = it },
                        label = { Text("PIN (4-8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8) confirmPin = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = err != null,
                        supportingText = err?.let { { Text(it) } }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        newPin.length < 4 -> err = "Enter at least 4 digits"
                        newPin != confirmPin -> err = "PINs do not match"
                        else -> {
                            onConfigurePin(true, newPin)
                            showPinDialog = false
                        }
                    }
                }) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun DownloadsSettingsSubScreen(
    settings: BrowserSettingsState,
    onSetDownloadSettings: (DownloadDestinationPreference?, Boolean?) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetBackgroundAudio: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Default Download Folder", style = MaterialTheme.typography.titleSmall)
        DownloadDestinationPreference.entries.forEach { dest ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSetDownloadSettings(dest, null) }
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = settings.defaultDownloadDestination == dest,
                        onClick = { onSetDownloadSettings(dest, null) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            if (dest == DownloadDestinationPreference.PRIVATE_R8) "R8 World Private Storage" else "Phone Gallery / Public Storage",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (dest == DownloadDestinationPreference.PRIVATE_R8) {
                                "Stored in app-private files/downloads/ and hidden from Gallery"
                            } else {
                                "Stored in MediaStore Pictures/Movies/Downloads under R8 World"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        SettingsToggleRow(
            title = "Ask Where to Save Each Download",
            subtitle = "Prompt between Private R8 Folder and Phone Gallery before every download",
            checked = settings.askDownloadDestinationEachTime,
            onCheckedChange = { onSetDownloadSettings(null, it) }
        )
        SettingsToggleRow(
            title = "Download Notifications",
            subtitle = "Show progress and completion alerts in notification shade",
            checked = settings.notificationsEnabled,
            onCheckedChange = onSetNotifications
        )
        SettingsToggleRow(
            title = "Background Web Media Audio",
            subtitle = "Allow WebView media audio to keep playing when switching views",
            checked = settings.backgroundAudioEnabled,
            onCheckedChange = onSetBackgroundAudio
        )
    }
}

@Composable
fun NetworkVpnSubScreen(
    settings: BrowserSettingsState,
    networkStatus: NetworkStatusState,
    dohResult: DohQueryResult?,
    onSetDataSaver: (Boolean) -> Unit,
    onSaveNetworkConfig: (customDns: String?, proxyHostPort: String?) -> Unit,
    onApplyProxy: (String) -> Unit,
    onTestDoh: (String) -> Unit,
    onOpenSystemVpn: () -> Unit
) {
    val context = LocalContext.current
    var dnsInput by remember(settings.customDnsUrl) { mutableStateOf(settings.customDnsUrl) }
    var proxyInput by remember(settings.proxyHostPort) { mutableStateOf(settings.proxyHostPort) }
    var testHost by remember { mutableStateOf("wikipedia.org") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Live Network Telemetry", style = MaterialTheme.typography.titleSmall, color = R8Cyan)
                Text("Connection: ${networkStatus.transportLabel}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "VPN Transport: ${if (networkStatus.isVpnActive) "Active" else "Not Detected"} • Metered: ${if (networkStatus.isMetered) "Yes" else "No"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Session Data: ↓ ${formatBytes(networkStatus.sessionRxBytes)}  •  ↑ ${formatBytes(networkStatus.sessionTxBytes)}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        SettingsToggleRow(
            title = "Data Saver Mode",
            subtitle = "Disable automatic image loading and remote search suggestions to save bandwidth",
            checked = settings.dataSaverEnabled,
            onCheckedChange = onSetDataSaver
        )

        OutlinedTextField(
            value = dnsInput,
            onValueChange = { dnsInput = it },
            label = { Text("DNS-over-HTTPS (DoH) Endpoint") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = testHost,
                onValueChange = { testHost = it },
                label = { Text("Lookup host") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onSaveNetworkConfig(dnsInput, null)
                onTestDoh(testHost)
            }) {
                Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test DoH")
            }
        }
        dohResult?.let { doh ->
            Text(
                text = if (doh.error != null) "DoH Error: ${doh.error}" else "${doh.host} -> ${doh.resolvedIps.joinToString()} (${doh.latencyMs} ms)",
                style = MaterialTheme.typography.labelSmall,
                color = if (doh.error != null) R8Error else R8Success
            )
        }

        OutlinedTextField(
            value = proxyInput,
            onValueChange = { proxyInput = it },
            label = { Text("WebView Proxy (host:port, blank for direct)") },
            enabled = networkStatus.proxySupported,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onSaveNetworkConfig(null, proxyInput)
                    onApplyProxy(proxyInput)
                },
                enabled = networkStatus.proxySupported
            ) { Text("Apply Proxy") }
            if (!networkStatus.proxySupported) {
                Text(
                    "WebView proxy override is not supported on this Android WebView version.",
                    style = MaterialTheme.typography.labelSmall,
                    color = R8Warning
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("System VPN & Private DNS", style = MaterialTheme.typography.titleSmall)
                Text(
                    "R8 World does not bundle a built-in VPN server. Manage real device VPN profiles or Android Private DNS in system settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenSystemVpn, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("VPN Settings")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Network") }
                }
            }
        }
    }
}

@Composable
fun CloudSyncSubScreen(
    currentUser: FirebaseUser?,
    settings: BrowserSettingsState,
    cloudBackups: List<CloudBackupRecord>,
    isSyncBusy: Boolean,
    onSignInGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreCloud: () -> Unit,
    onSetHistorySyncConsent: (Boolean) -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (currentUser == null) {
                    Text("Guest Mode Active", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "All core browsing, downloads, ad blocking, and local backups work without signing in. Sign in with Google only if you want optional Firestore Cloud Sync across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onSignInGoogle,
                        enabled = !isSyncBusy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("google_sign_in_button")
                    ) {
                        if (isSyncBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Continue with Google")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(R8Cyan.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = R8Cyan)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(currentUser.displayName ?: "Google Account", style = MaterialTheme.typography.titleSmall)
                                Text(currentUser.email.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = onSignOut) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !isSyncBusy,
                            modifier = Modifier.weight(1f).testTag("cloud_sync_now_button")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Up")
                        }
                        OutlinedButton(
                            onClick = onRestoreCloud,
                            enabled = !isSyncBusy,
                            modifier = Modifier.weight(1f).testTag("cloud_restore_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                }
            }
        }

        SettingsToggleRow(
            title = "Include Recent History in Cloud Sync",
            subtitle = "Disabled by default for privacy. Incognito tabs & private downloads are never synced.",
            checked = settings.historySyncConsent,
            onCheckedChange = onSetHistorySyncConsent
        )

        if (cloudBackups.isNotEmpty()) {
            Text("Recent Cloud Checkpoints (${cloudBackups.size})", style = MaterialTheme.typography.titleSmall)
            cloudBackups.take(5).forEach { bk ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(bk.label.ifBlank { "Cloud Backup" }, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${bk.bookmarkCount} bookmarks • ${bk.readingCount} reading items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val sec = bk.createdAt?.seconds
                        if (sec != null) {
                            Text(dateFmt.format(Date(sec * 1000L)), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        Text("Local Backup & Export (Offline JSON)", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onExportLocalBackup,
                modifier = Modifier.weight(1f).testTag("export_local_backup_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export JSON")
            }
            OutlinedButton(
                onClick = onImportLocalBackup,
                modifier = Modifier.weight(1f).testTag("import_local_backup_button")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import JSON")
            }
        }
    }
}

@Composable
fun AboutR8WorldSubScreen(
    onReplayIntro: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_r8_logo),
                    contentDescription = "R8 World Logo",
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                )
                Text("R8 WORLD", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("EXPLORE BEYOND LIMITS.", style = MaterialTheme.typography.labelLarge, color = R8Cyan)
                Text("ULTIMATE EDITION", style = MaterialTheme.typography.labelMedium)
                Text("Developed by RAFI HASAN", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onReplayIntro,
                    modifier = Modifier.testTag("about_replay_intro_button")
                ) {
                    Text("Watch R8 World Intro Video")
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Privacy & Security Architecture", style = MaterialTheme.typography.titleSmall)
                Text(
                    "• Private R8 Downloads stay inside files/downloads/ with .nomedia isolation and never enter MediaStore Gallery unless you explicitly export them.\n" +
                        "• SSL certificate errors are always blocked and never bypassed.\n" +
                        "• Incognito tabs do not record history or sync to Cloud.\n" +
                        "• R8 AI sends webpage excerpts only after explicit consent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
