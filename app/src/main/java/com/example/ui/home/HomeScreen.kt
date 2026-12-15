package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.adblock.AdBlockStats
import com.example.browser.engine.SearchEngineCatalog
import com.example.core.BrowserSettingsState
import com.example.core.HomepageWallpaper
import com.example.database.BookmarkEntity
import com.example.database.HistoryEntity
import com.example.database.ShortcutEntity
import com.example.network.NetworkStatusState
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8IncognitoAccent
import com.example.ui.theme.R8Sapphire
import com.example.ui.theme.R8TelegramBlue
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    settings: BrowserSettingsState,
    shortcuts: List<ShortcutEntity>,
    recentHistory: List<HistoryEntity>,
    bookmarks: List<BookmarkEntity>,
    suggestions: List<String>,
    adBlockStats: AdBlockStats,
    networkStatus: NetworkStatusState,
    onSearchQueryChanged: (String) -> Unit,
    onNavigate: (urlOrQuery: String, incognito: Boolean) -> Unit,
    onSelectSearchEngine: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onQrScan: () -> Unit,
    onAddShortcut: (title: String, url: String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onEditTelegramChannel: () -> Unit,
    onOpenTelegramExternal: () -> Unit,
    onShowTelegramQr: () -> Unit,
    onOpenAdBlockDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchInput by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    var showEngineMenu by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }

    var currentClock by remember { mutableStateOf(Date()) }
    LaunchedEffect(settings.homepageShowClock) {
        while (settings.homepageShowClock) {
            currentClock = Date()
            delay(15_000L)
        }
    }

    val wallpaperRes = when (settings.homepageWallpaperId) {
        HomepageWallpaper.AURORA_CYAN.id -> R.drawable.img_wallpaper_aurora
        HomepageWallpaper.ICE_HORIZON.id -> R.drawable.img_wallpaper_horizon
        HomepageWallpaper.COBALT_NEBULA.id -> R.drawable.img_wallpaper_nebula
        else -> null
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (wallpaperRes != null) {
            Image(
                painter = painterResource(id = wallpaperRes),
                contentDescription = "Homepage wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Status Bar: Network + AdBlock Shield + Incognito Launch
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onOpenAdBlockDashboard,
                        label = {
                            val total = adBlockStats.blockedAdsCount + adBlockStats.blockedTrackersCount
                            Text(
                                text = if (settings.adBlockEnabled) "Shield ON • $total blocked" else "Shield OFF",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Ad Blocker",
                                tint = if (settings.adBlockEnabled) R8Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("home_adblock_chip")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        ) {
                            Text(
                                text = networkStatus.transportLabel,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        FilledTonalButton(
                            onClick = { onNavigate("", true) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("home_incognito_button")
                        ) {
                            Icon(
                                Icons.Default.VisibilityOff,
                                contentDescription = "Open Incognito Tab",
                                tint = R8IncognitoAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Incognito", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // R8 WORLD Brand Identity + Optional Clock
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_r8_logo),
                            contentDescription = "R8 World Logo",
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "R8 WORLD",
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "EXPLORE BEYOND LIMITS. • ULTIMATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = R8Cyan,
                                letterSpacing = 1.1.sp
                            )
                        }
                    }

                    if (settings.homepageShowClock) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
                        val dateFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }
                        Text(
                            text = "${timeFmt.format(currentClock)}  •  ${dateFmt.format(currentClock)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Smart Omnibar with Search Engine Selector, Voice Search & QR Scanner
            item {
                val activeEngine = SearchEngineCatalog.findById(settings.searchEngineId)
                Column {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                Brush.horizontalGradient(listOf(R8Cyan.copy(alpha = 0.5f), R8Sapphire.copy(alpha = 0.5f))),
                                RoundedCornerShape(24.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    onClick = { showEngineMenu = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.testTag("search_engine_selector")
                                ) {
                                    Text(
                                        text = activeEngine.name.take(3).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showEngineMenu,
                                    onDismissRequest = { showEngineMenu = false }
                                ) {
                                    SearchEngineCatalog.builtInEngines.forEach { engine ->
                                        DropdownMenuItem(
                                            text = { Text(engine.name) },
                                            onClick = {
                                                onSelectSearchEngine(engine.id)
                                                showEngineMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = searchInput,
                                onValueChange = {
                                    searchInput = it
                                    onSearchQueryChanged(it)
                                },
                                placeholder = {
                                    Text(
                                        "Search ${activeEngine.name} or enter URL / @channel",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        if (searchInput.isNotBlank()) {
                                            onNavigate(searchInput, false)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                                    .testTag("home_search_input")
                            )

                            if (searchInput.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchInput = ""
                                        onSearchQueryChanged("")
                                        runCatching { searchFocusRequester.requestFocus() }
                                    },
                                    modifier = Modifier.testTag("home_search_clear_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            } else {
                                IconButton(
                                    onClick = onVoiceSearch,
                                    modifier = Modifier.testTag("home_voice_search_button")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice search")
                                }
                                IconButton(
                                    onClick = onQrScan,
                                    modifier = Modifier.testTag("home_qr_scan_button")
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR code")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = suggestions.isNotEmpty() && searchInput.isNotBlank()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                suggestions.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                searchInput = item
                                                onNavigate(item, false)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Telegram Channel Featured Hub (User Request: Telegram channel add kore korte chai)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, R8TelegramBlue.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .testTag("home_telegram_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(R8TelegramBlue.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Send,
                                        contentDescription = "Telegram Channel",
                                        tint = R8TelegramBlue
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = settings.telegramChannelTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = settings.telegramChannelUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = R8TelegramBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = onShowTelegramQr,
                                    modifier = Modifier.testTag("home_telegram_qr_button")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "Telegram Channel QR")
                                }
                                IconButton(
                                    onClick = onEditTelegramChannel,
                                    modifier = Modifier.testTag("home_telegram_edit_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Configure Telegram Channel")
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onNavigate(settings.telegramChannelUrl, false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_telegram_open_web_button")
                            ) {
                                Text("Open Channel")
                            }
                            FilledTonalButton(
                                onClick = onOpenTelegramExternal,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_telegram_open_app_button")
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Telegram App")
                            }
                        }
                    }
                }
            }

            // Website Shortcuts
            if (settings.homepageShowShortcuts) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Quick Shortcuts", style = MaterialTheme.typography.titleMedium)
                            TextButton(
                                onClick = { showAddShortcutDialog = true },
                                modifier = Modifier.testTag("add_shortcut_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        val shortcutRows = remember(shortcuts) { shortcuts.chunked(4) }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            shortcutRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { shortcut ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onNavigate(shortcut.url, false) }
                                                .padding(6.dp)
                                                .testTag("shortcut_item_${shortcut.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(shortcut.accentColorHex).copy(alpha = 0.2f))
                                                    .border(
                                                        1.dp,
                                                        Color(shortcut.accentColorHex).copy(alpha = 0.6f),
                                                        RoundedCornerShape(14.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = shortcut.badgeText,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = Color(shortcut.accentColorHex)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = shortcut.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                    repeat(4 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Favorite Bookmarks Strip
            if (bookmarks.isNotEmpty()) {
                item {
                    val pinnedBookmarks = remember(bookmarks) { bookmarks.take(8) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pinned Bookmarks", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(pinnedBookmarks, key = { it.id }) { bm ->
                                AssistChip(
                                    onClick = { onNavigate(bm.url, false) },
                                    label = { Text(bm.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Recently Visited Websites
            if (recentHistory.isNotEmpty()) {
                item {
                    val topHistory = remember(recentHistory) { recentHistory.take(8) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Recently Visited", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(topHistory, key = { it.id }) { entry ->
                                Card(
                                    onClick = { onNavigate(entry.url, false) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                                    ),
                                    modifier = Modifier.width(170.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = entry.host.ifBlank { entry.url },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Developer Credit Footer
            item {
                Text(
                    text = "R8 WORLD • Developed by RAFI HASAN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }

    if (showAddShortcutDialog) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddShortcutDialog = false },
            title = { Text("Add Website Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL (e.g. https://example.com)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (url.isNotBlank()) {
                        onAddShortcut(title, url)
                        showAddShortcutDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddShortcutDialog = false }) { Text("Cancel") }
            }
        )
    }
}
