package com.example.ui.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.provider.Settings
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.adblock.AdBlockEngine
import com.example.adblock.BlockCategory
import com.example.browser.FindInPageState
import com.example.browser.ReaderModeState
import com.example.browser.engine.R8WebViewFactory
import com.example.browser.engine.WebViewCallbacks
import com.example.browser.tabs.BrowserTab
import com.example.browser.tabs.TabManager
import com.example.core.BrowserSettingsState
import com.example.database.DownloadDestination
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Error
import com.example.ui.theme.R8IncognitoAccent
import com.example.ui.theme.R8IncognitoSurface
import com.example.ui.theme.R8Success
import com.example.ui.theme.R8Warning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserWorkspaceScreen(
    tab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettingsState,
    isBookmarked: Boolean,
    suggestions: List<String>,
    readerMode: ReaderModeState,
    findState: FindInPageState,
    isSpeakingTts: Boolean,
    adBlockEngine: AdBlockEngine,
    tabManager: TabManager,
    onOmnibarChanged: (String) -> Unit,
    onLoadUrlOrSearch: (String) -> Unit,
    onGoHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onShareUrl: (String) -> Unit,
    onOpenAi: (WebView?) -> Unit,
    onTranslateWithAi: (WebView?) -> Unit,
    onOpenDevTools: (WebView?) -> Unit,
    onRequestDownload: (url: String, contentDisposition: String?, mimeType: String?, length: Long, userAgent: String, refererUrl: String) -> Unit,
    onDownloadError: (String) -> Unit = {},
    onExternalScheme: (String) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>, Array<String>) -> Unit,
    onWebPermissionRequest: (PermissionRequest) -> Unit,
    onGeolocationRequest: (String, GeolocationPermissions.Callback) -> Unit,
    onEnterReaderMode: (WebView?, String, String) -> Unit,
    onExitReaderMode: () -> Unit,
    onSaveOffline: (WebView?, String, String) -> Unit,
    onToggleTts: (String) -> Unit,
    onToggleFindInPage: (Boolean) -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCaptureBitmap: (Bitmap, String, DownloadDestination) -> Unit,
    onGeneratePageQr: (String) -> Unit,
    onOpenNewTab: (url: String, incognito: Boolean) -> Unit,
    onToggleSiteAdBlock: (host: String, enabled: Boolean) -> Unit,
    onRecordHistory: (BrowserTab, String, String) -> Unit,
    onEnterPip: () -> Unit,
    onOpenNetworkDiagnostics: () -> Unit,
    onAddToPhoneHomeScreen: (title: String, url: String, favicon: Bitmap?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var omnibarText by remember(tab.id) { mutableStateOf(tab.url) }
    var isEditingUrl by remember(tab.id) { mutableStateOf(false) }
    val omnibarFocusRequester = remember { FocusRequester() }
    LaunchedEffect(tab.url) {
        if (!isEditingUrl) {
            omnibarText = tab.url
        }
    }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showAddHomeDialog by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }
    var isFullscreenLayout by remember { mutableStateOf(false) }
    var pendingCaptureBitmap by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var longPressedMedia by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var readerFontSizeSp by remember { mutableStateOf(16) }
    var isSiteShieldEnabled by remember(tab.url, settings.adBlockEnabled) {
        val host = runCatching { Uri.parse(tab.url).host }.getOrNull()
        mutableStateOf(adBlockEngine.isSiteShieldEnabled(host, settings.adBlockEnabled))
    }

    val activeWebView = tabManager.getWebView(tab.id)

    BackHandler {
        when {
            customFullscreenView != null -> {
                customFullscreenView?.second?.onCustomViewHidden()
                customFullscreenView = null
            }
            readerMode.isActive -> onExitReaderMode()
            findState.isVisible -> onToggleFindInPage(false)
            isFullscreenLayout -> isFullscreenLayout = false
            activeWebView?.canGoBack() == true -> activeWebView.goBack()
            else -> onGoHome()
        }
    }

    if (customFullscreenView != null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { customFullscreenView!!.first },
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onEnterPip) {
                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in Picture")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PiP")
                }
                IconButton(onClick = {
                    customFullscreenView?.second?.onCustomViewHidden()
                    customFullscreenView = null
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Exit fullscreen", tint = Color.White)
                }
            }
        }
        return
    }

    val barContainerColor = if (tab.isIncognito) R8IncognitoSurface else MaterialTheme.colorScheme.surface

    Column(modifier = modifier.fillMaxSize()) {
        // Top Omnibar
        AnimatedVisibility(visible = !isFullscreenLayout) {
            Surface(
                color = barContainerColor,
                tonalElevation = 4.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isHttps = tab.url.startsWith("https://", ignoreCase = true)
                        IconButton(
                            onClick = { onToggleSiteAdBlock(Uri.parse(tab.url).host.orEmpty(), !isSiteShieldEnabled) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (tab.isIncognito) Icons.Default.VisibilityOff
                                else if (tab.sslWarning != null) Icons.Default.Warning
                                else if (isHttps) Icons.Default.Lock
                                else Icons.Default.Shield,
                                contentDescription = "Security and shield status",
                                tint = when {
                                    tab.isIncognito -> R8IncognitoAccent
                                    tab.sslWarning != null -> R8Error
                                    isHttps -> R8Success
                                    else -> R8Warning
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        OutlinedTextField(
                            value = omnibarText,
                            onValueChange = {
                                isEditingUrl = true
                                omnibarText = it
                                onOmnibarChanged(it)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            placeholder = { Text("Search or enter URL") },
                            trailingIcon = if (omnibarText.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = {
                                            omnibarText = ""
                                            isEditingUrl = true
                                            onOmnibarChanged("")
                                            runCatching { omnibarFocusRequester.requestFocus() }
                                        },
                                        modifier = Modifier.testTag("browser_omnibar_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear link from search bar",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            shape = RoundedCornerShape(18.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    isEditingUrl = false
                                    onLoadUrlOrSearch(omnibarText)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .focusRequester(omnibarFocusRequester)
                                .testTag("browser_omnibar_input")
                        )

                        // Blocked badge
                        val blockedCount = tab.blockedAdsCount + tab.blockedTrackersCount
                        if (settings.adBlockEnabled && blockedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = R8Cyan.copy(alpha = 0.16f),
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                Text(
                                    text = "$blockedCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = R8Cyan,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (tab.isLoading) activeWebView?.stopLoading()
                                else activeWebView?.reload()
                            },
                            modifier = Modifier.testTag("browser_refresh_button")
                        ) {
                            Icon(
                                imageVector = if (tab.isLoading) Icons.Default.Stop else Icons.Default.Refresh,
                                contentDescription = if (tab.isLoading) "Stop loading" else "Reload page"
                            )
                        }

                        IconButton(
                            onClick = { onToggleBookmark(tab.title, tab.url) },
                            modifier = Modifier.testTag("browser_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Bookmark page",
                                tint = if (isBookmarked) R8Cyan else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (tab.isLoading && tab.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { tab.progress / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.5.dp),
                            color = R8Cyan
                        )
                    }
                }
            }
        }

        // Autocomplete Suggestions
        AnimatedVisibility(visible = isEditingUrl && suggestions.isNotEmpty()) {
            Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                Column {
                    suggestions.forEach { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    isEditingUrl = false
                                    omnibarText = suggestion
                                    onLoadUrlOrSearch(suggestion)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Find In Page Bar
        AnimatedVisibility(visible = findState.isVisible) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, tonalElevation = 4.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findState.query,
                        onValueChange = onFindQueryChange,
                        placeholder = { Text("Find in page...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${findState.activeMatchIndex}/${findState.totalMatches}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    IconButton(onClick = { onFindNext(false) }) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { onFindNext(true) }) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(onClick = { onToggleFindInPage(false) }) {
                        Icon(Icons.Default.Close, contentDescription = "Close find")
                    }
                }
            }
        }

        // Main Content Area: Reader Mode OR SSL Warning OR Network Error OR WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                readerMode.isActive -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("R8 READER MODE", style = MaterialTheme.typography.labelSmall, color = R8Cyan)
                            Row {
                                IconButton(onClick = { onToggleTts(readerMode.bodyText) }) {
                                    Icon(
                                        imageVector = if (isSpeakingTts) Icons.Default.Stop else Icons.Default.RecordVoiceOver,
                                        contentDescription = "Read aloud"
                                    )
                                }
                                IconButton(onClick = onExitReaderMode) {
                                    Icon(Icons.Default.Close, contentDescription = "Exit Reader Mode")
                                }
                            }
                        }
                        Text(readerMode.title, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            readerMode.sourceUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Slider(
                            value = readerFontSizeSp.toFloat(),
                            onValueChange = { readerFontSizeSp = it.toInt() },
                            valueRange = 13f..24f
                        )
                        Text(
                            text = readerMode.bodyText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = readerFontSizeSp.sp,
                                lineHeight = (readerFontSizeSp + 8).sp
                            )
                        )
                    }
                }

                tab.sslWarning != null -> {
                    val ssl = tab.sslWarning
                    val reasonText = when (ssl.primaryError) {
                        SslError.SSL_DATE_INVALID ->
                            "The certificate date is invalid (Error 4). This usually happens if your phone's date & time is incorrect or the website's SSL certificate needs renewal."
                        SslError.SSL_EXPIRED ->
                            "The website's SSL certificate has expired (Error 1). Check your phone's date & time or try again later."
                        SslError.SSL_NOTYETVALID ->
                            "The website's SSL certificate is not valid yet (Error 0). Please check your phone's date & time."
                        SslError.SSL_IDMISMATCH ->
                            "The certificate hostname does not match this website (Error 2)."
                        SslError.SSL_UNTRUSTED ->
                            "The certificate authority is not trusted by this device (Error 3)."
                        else ->
                            "Its SSL certificate failed validation (Error ${ssl.primaryError})."
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = R8Error,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Your Connection Is Not Private",
                            style = MaterialTheme.typography.headlineMedium,
                            color = R8Error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "R8 World blocked ${ssl.failingUrl} for your security. $reasonText",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Issued to: ${ssl.issuedTo}", style = MaterialTheme.typography.labelSmall)
                                Text("Issued by: ${ssl.issuedBy}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onGoHome,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to Safety (Home)")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    tabManager.updateTab(tab.id) { it.copy(sslWarning = null, isLoading = true) }
                                    activeWebView?.loadUrl(ssl.failingUrl.ifBlank { tab.url })
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Retry")
                            }
                            if (ssl.primaryError == SslError.SSL_DATE_INVALID ||
                                ssl.primaryError == SslError.SSL_EXPIRED ||
                                ssl.primaryError == SslError.SSL_NOTYETVALID
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_DATE_SETTINGS)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Date & Time")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { onExternalScheme(ssl.failingUrl.ifBlank { tab.url }) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open in System Browser")
                        }
                    }
                }

                tab.networkError != null -> {
                    val err = tab.networkError
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = R8Warning,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Page Could Not Be Loaded", style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${err.description} (Code ${err.errorCode})\n${err.failingUrl}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = {
                                tabManager.updateTab(tab.id) { it.copy(networkError = null, isLoading = true) }
                                activeWebView?.reload()
                            }) {
                                Text("Retry")
                            }
                            OutlinedButton(onClick = onOpenNetworkDiagnostics) {
                                Text("Network Check")
                            }
                        }
                    }
                }

                else -> {
                    PullToRefreshBox(
                        isRefreshing = tab.isLoading && tab.progress < 80,
                        onRefresh = { activeWebView?.reload() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        key(tab.id) {
                            AndroidView(
                                factory = { ctx ->
                                    val existing = tabManager.getWebView(tab.id)
                                    val wv = existing ?: R8WebViewFactory.createConfiguredWebView(
                                        context = ctx,
                                        tab = tab,
                                        settings = settings,
                                        adBlockEngine = adBlockEngine,
                                        callbacks = WebViewCallbacks(
                                            onPageStarted = { url ->
                                                if (!isEditingUrl) omnibarText = url
                                                tabManager.updateTab(tab.id) {
                                                    it.copy(
                                                        url = url,
                                                        isLoading = true,
                                                        progress = 10,
                                                        sslWarning = null,
                                                        networkError = null,
                                                        blockedAdsCount = 0,
                                                        blockedTrackersCount = 0
                                                    )
                                                }
                                            },
                                            onPageFinished = { url, title, back, forward ->
                                                if (!isEditingUrl) omnibarText = url
                                                val bmp = tabManager.getWebView(tab.id)?.let {
                                                    R8WebViewFactory.captureTabThumbnailBitmap(it)
                                                }
                                                tabManager.updateTab(tab.id) {
                                                    it.copy(
                                                        url = url,
                                                        title = title,
                                                        isLoading = false,
                                                        progress = 100,
                                                        canGoBack = back,
                                                        canGoForward = forward,
                                                        previewBitmap = bmp ?: it.previewBitmap
                                                    )
                                                }
                                                onRecordHistory(tab, title, url)
                                            },
                                            onProgressChanged = { prog ->
                                                tabManager.updateTab(tab.id) {
                                                    it.copy(progress = prog, isLoading = prog < 100)
                                                }
                                            },
                                            onTitleReceived = { title ->
                                                tabManager.updateTab(tab.id) { it.copy(title = title) }
                                            },
                                            onSslError = { sslInfo ->
                                                tabManager.updateTab(tab.id) {
                                                    it.copy(sslWarning = sslInfo, isLoading = false)
                                                }
                                            },
                                            onNetworkError = { errInfo ->
                                                tabManager.updateTab(tab.id) {
                                                    it.copy(networkError = errInfo, isLoading = false)
                                                }
                                            },
                                            onDownloadRequested = { url, ua, disp, mime, len ->
                                                val ref = tabManager.getWebView(tab.id)?.url ?: tab.url
                                                onRequestDownload(url, disp, mime, len, ua, ref)
                                            },
                                            onExternalSchemeRequested = onExternalScheme,
                                            onFileChooserRequested = onFileChooser,
                                            onShowCustomView = { view, cb -> customFullscreenView = view to cb },
                                            onHideCustomView = { customFullscreenView = null },
                                            onWebPermissionRequest = onWebPermissionRequest,
                                            onGeolocationRequest = onGeolocationRequest,
                                            onBlockedResource = { category ->
                                                tabManager.updateTab(tab.id) {
                                                    when (category) {
                                                        BlockCategory.AD -> it.copy(blockedAdsCount = it.blockedAdsCount + 1)
                                                        BlockCategory.TRACKER -> it.copy(blockedTrackersCount = it.blockedTrackersCount + 1)
                                                        BlockCategory.NONE -> it
                                                    }
                                                }
                                            },
                                            onOpenInNewTab = { newUrl -> onOpenNewTab(newUrl, tab.isIncognito) },
                                            onMediaLongPressed = { mediaUrl, isVideo ->
                                                longPressedMedia = mediaUrl to isVideo
                                            },
                                            onDownloadError = { errMsg ->
                                                onDownloadError(errMsg)
                                            }
                                        )
                                    ).also { created ->
                                        tabManager.registerWebView(tab.id, created)
                                        if (tab.savedWebViewState != null) {
                                            created.restoreState(tab.savedWebViewState)
                                        } else if (tab.url.isNotBlank()) {
                                            created.loadUrl(tab.url)
                                        }
                                    }
                                    wv
                                },
                                update = { wv ->
                                    R8WebViewFactory.applySettings(wv, tab, settings)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            if (isFullscreenLayout) {
                Surface(
                    onClick = { isFullscreenLayout = false },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    Text(
                        "Exit Fullscreen",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Bottom Browser Toolbar
        AnimatedVisibility(visible = !isFullscreenLayout) {
            Surface(color = barContainerColor, tonalElevation = 6.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { activeWebView?.goBack() },
                        enabled = tab.canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    IconButton(
                        onClick = { activeWebView?.goForward() },
                        enabled = tab.canGoForward,
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                    }
                    IconButton(
                        onClick = onGoHome,
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = "Home")
                    }
                    IconButton(
                        onClick = { onOpenAi(activeWebView) },
                        modifier = Modifier.testTag("browser_ai_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "R8 AI Assistant", tint = R8Cyan)
                    }
                    Surface(
                        onClick = onOpenTabs,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .size(width = 34.dp, height = 28.dp)
                            .testTag("browser_tabs_count_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tabCount.toString(),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    IconButton(
                        onClick = { showToolsSheet = true },
                        modifier = Modifier.testTag("browser_tools_button")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Browser tools")
                    }
                }
            }
        }
    }

    if (showToolsSheet) {
        ModalBottomSheet(onDismissRequest = { showToolsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("R8 Browser Tools", style = MaterialTheme.typography.titleLarge)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (tab.isDesktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Desktop Site Mode")
                    }
                    Switch(
                        checked = tab.isDesktopMode,
                        onCheckedChange = { enabled ->
                            val updatedTab = tab.copy(isDesktopMode = enabled, zoomPercent = 100)
                            tabManager.updateTab(tab.id) { updatedTab }
                            activeWebView?.let { wv ->
                                R8WebViewFactory.applySettings(wv, updatedTab, settings)
                                if (enabled) {
                                    R8WebViewFactory.applyDesktopViewportIfEnabled(wv)
                                }
                                wv.reload()
                            }
                            showToolsSheet = false
                        }
                    )
                }

                // Website Zoom Control
                Column {
                    Text("Page Zoom: ${tab.zoomPercent}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = tab.zoomPercent.toFloat(),
                        onValueChange = { z ->
                            val rounded = (z.toInt() / 10) * 10
                            tabManager.updateTab(tab.id) { it.copy(zoomPercent = rounded) }
                            activeWebView?.let { wv ->
                                R8WebViewFactory.applySettings(wv, tab.copy(zoomPercent = rounded), settings)
                            }
                        },
                        valueRange = 50f..200f
                    )
                }

                // Quick Tool Grid
                val actions: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, () -> Unit>> = listOf(
                    Triple("Reader Mode", Icons.Default.MenuBook) {
                        showToolsSheet = false
                        onEnterReaderMode(activeWebView, tab.url, tab.title)
                    },
                    Triple("Save Offline", Icons.Default.Save) {
                        showToolsSheet = false
                        onSaveOffline(activeWebView, tab.url, tab.title)
                    },
                    Triple("Find in Page", Icons.Default.FindInPage) {
                        showToolsSheet = false
                        onToggleFindInPage(true)
                    },
                    Triple("Share Link", Icons.Default.Share) {
                        showToolsSheet = false
                        onShareUrl(tab.url)
                    },
                    Triple("Add to Home", Icons.Default.AddToHomeScreen) {
                        showToolsSheet = false
                        showAddHomeDialog = true
                    },
                    Triple("Translate AI", Icons.Default.Translate) {
                        showToolsSheet = false
                        onTranslateWithAi(activeWebView)
                    },
                    Triple("DevTools", Icons.Default.Code) {
                        showToolsSheet = false
                        onOpenDevTools(activeWebView)
                    },
                    Triple("Screenshot", Icons.Default.Screenshot) {
                        showToolsSheet = false
                        activeWebView?.let { R8WebViewFactory.captureViewportBitmap(it) }?.let { bmp ->
                            pendingCaptureBitmap = bmp to "R8_Screenshot_${System.currentTimeMillis()}"
                        }
                        Unit
                    },
                    Triple("Full-Page", Icons.Default.Download) {
                        showToolsSheet = false
                        activeWebView?.let { R8WebViewFactory.captureFullPageBitmap(it) }?.let { bmp ->
                            pendingCaptureBitmap = bmp to "R8_FullPage_${System.currentTimeMillis()}"
                        }
                        Unit
                    },
                    Triple("Page QR", Icons.Default.QrCode2) {
                        showToolsSheet = false
                        onGeneratePageQr(tab.url)
                    },
                    Triple("Fullscreen", Icons.Default.Fullscreen) {
                        showToolsSheet = false
                        isFullscreenLayout = true
                    },
                    Triple("Picture-in-Pic", Icons.Default.PictureInPictureAlt) {
                        showToolsSheet = false
                        onEnterPip()
                    },
                    Triple("New Incognito", Icons.Default.VisibilityOff) {
                        showToolsSheet = false
                        onOpenNewTab("", true)
                    }
                )

                actions.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (label, icon, onClick) ->
                            FilledTonalButton(
                                onClick = onClick,
                                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tool_${label.lowercase().replace(" ", "_").replace("-", "_")}")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAddHomeDialog) {
        val currentUrl = activeWebView?.url?.takeIf { it.isNotBlank() } ?: tab.url
        val defaultLabel = tab.title.ifBlank {
            runCatching { Uri.parse(currentUrl).host }.getOrNull().orEmpty()
        }.ifBlank { "Website" }
        var shortcutTitle by remember(currentUrl, defaultLabel) { mutableStateOf(defaultLabel) }

        AlertDialog(
            onDismissRequest = { showAddHomeDialog = false },
            title = { Text("Add to Home screen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Add a shortcut icon for this website to your phone's Home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = shortcutTitle,
                        onValueChange = { shortcutTitle = it },
                        label = { Text("Shortcut name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_home_shortcut_title_input")
                    )
                    Text(
                        text = currentUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddToPhoneHomeScreen(shortcutTitle.trim(), currentUrl, activeWebView?.favicon)
                        showAddHomeDialog = false
                    },
                    enabled = shortcutTitle.isNotBlank(),
                    modifier = Modifier.testTag("confirm_add_home_shortcut_button")
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddHomeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingCaptureBitmap?.let { (bmp, name) ->
        AlertDialog(
            onDismissRequest = { pendingCaptureBitmap = null },
            title = { Text("Save Capture Destination") },
            text = { Text("Choose where to store $name.png") },
            confirmButton = {
                Button(onClick = {
                    onCaptureBitmap(bmp, name, DownloadDestination.PUBLIC_GALLERY)
                    pendingCaptureBitmap = null
                }) { Text("Phone Gallery") }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    onCaptureBitmap(bmp, name, DownloadDestination.PRIVATE_R8)
                    pendingCaptureBitmap = null
                }) { Text("R8 Private") }
            }
        )
    }

    longPressedMedia?.let { (mediaUrl, isVideo) ->
        val mediaLabel = if (isVideo) "Video" else "Photo"
        AlertDialog(
            onDismissRequest = { longPressedMedia = null },
            title = { Text("Save or Open $mediaLabel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = mediaUrl.take(180),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    FilledTonalButton(
                        onClick = {
                            longPressedMedia = null
                            if (!mediaUrl.startsWith("blob:", ignoreCase = true) && !mediaUrl.startsWith("data:", ignoreCase = true)) {
                                onOpenNewTab(mediaUrl, tab.isIncognito)
                            }
                        },
                        enabled = !mediaUrl.startsWith("blob:", ignoreCase = true) && !mediaUrl.startsWith("data:", ignoreCase = true),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open $mediaLabel in New Tab")
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Media URL", mediaUrl))
                            longPressedMedia = null
                            onDownloadError("Media link copied")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Copy Link")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        longPressedMedia = null
                        val defaultMime = if (isVideo) "video/mp4" else "image/jpeg"
                        if (mediaUrl.startsWith("blob:", ignoreCase = true)) {
                            val wv = activeWebView
                            if (wv != null) {
                                R8WebViewFactory.triggerBlobDownload(wv, mediaUrl, defaultMime)
                            } else {
                                onDownloadError("Active page unavailable for blob download")
                            }
                        } else {
                            val ua = activeWebView?.settings?.userAgentString.orEmpty()
                            val ref = activeWebView?.url ?: tab.url
                            onRequestDownload(mediaUrl, null, defaultMime, -1L, ua, ref)
                        }
                    },
                    modifier = Modifier.testTag("long_press_download_media_button")
                ) {
                    Text("Download $mediaLabel")
                }
            },
            dismissButton = {
                TextButton(onClick = { longPressedMedia = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
