package com.example.browser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Base64
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.BuildConfig
import com.example.adblock.AdBlockEngine
import com.example.adblock.BlockCategory
import com.example.browser.tabs.BrowserTab
import com.example.browser.tabs.NetworkErrorInfo
import com.example.browser.tabs.SslWarningInfo
import com.example.core.BrowserSettingsState
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

data class WebViewCallbacks(
    val onPageStarted: (url: String) -> Unit,
    val onPageFinished: (url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onProgressChanged: (progress: Int) -> Unit,
    val onTitleReceived: (title: String) -> Unit,
    val onSslError: (SslWarningInfo) -> Unit,
    val onNetworkError: (NetworkErrorInfo) -> Unit,
    val onDownloadRequested: (url: String, userAgent: String, contentDisposition: String, mimeType: String, contentLength: Long) -> Unit,
    val onExternalSchemeRequested: (url: String) -> Unit,
    val onFileChooserRequested: (filePathCallback: ValueCallback<Array<Uri>>, acceptTypes: Array<String>) -> Unit,
    val onShowCustomView: (view: View, callback: WebChromeClient.CustomViewCallback) -> Unit,
    val onHideCustomView: () -> Unit,
    val onWebPermissionRequest: (request: PermissionRequest) -> Unit,
    val onGeolocationRequest: (origin: String, callback: GeolocationPermissions.Callback) -> Unit,
    val onBlockedResource: (category: BlockCategory) -> Unit,
    val onOpenInNewTab: (url: String) -> Unit,
    val onMediaLongPressed: (url: String, isVideo: Boolean) -> Unit = { _, _ -> },
    val onDownloadError: (String) -> Unit = {}
)

private class R8BlobDownloadBridge(
    private val context: Context,
    private val onReadyForDownload: (stagedUri: String, userAgent: String, contentDisposition: String, mimeType: String, contentLength: Long) -> Unit,
    private val onError: (String) -> Unit
) {
    private data class BlobSession(
        val file: File,
        val output: FileOutputStream,
        val userAgent: String,
        val contentDisposition: String,
        val fallbackMime: String,
        var totalWritten: Long = 0L
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessions = ConcurrentHashMap<String, BlobSession>()

    private fun isSafeToken(token: String): Boolean =
        token.matches(Regex("^[a-zA-Z0-9_-]{8,64}$"))

    fun captureBlobUrl(
        webView: WebView,
        blobUrl: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        val token = UUID.randomUUID().toString().replace("-", "")
        val blobDir = File(context.cacheDir, "r8_blobs").apply { mkdirs() }
        val targetFile = File(blobDir, "$token.tmp")
        try {
            val out = FileOutputStream(targetFile)
            sessions[token] = BlobSession(
                file = targetFile,
                output = out,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                fallbackMime = mimeType
            )
        } catch (e: Exception) {
            mainHandler.post { onError("Failed to prepare blob download: ${e.localizedMessage}") }
            return
        }

        val quotedUrl = JSONObject.quote(blobUrl)
        val quotedToken = JSONObject.quote(token)
        val js = """
            (function() {
                var blobUrl = $quotedUrl;
                var token = $quotedToken;
                function processBlob(blob) {
                    if (!blob) {
                        R8BlobBridge.onBlobError(token, 'Blob media is no longer available on this page.');
                        return;
                    }
                    var chunkSize = 262144;
                    var offset = 0;
                    var mime = blob.type || '';
                    function readNext() {
                        if (offset >= blob.size) {
                            R8BlobBridge.onBlobComplete(token, mime);
                            return;
                        }
                        var slice = blob.slice(offset, offset + chunkSize);
                        var reader = new FileReader();
                        reader.onloadend = function() {
                            var res = reader.result || '';
                            var comma = res.indexOf(',');
                            if (comma >= 0) {
                                R8BlobBridge.onBlobChunk(token, res.substring(comma + 1));
                            }
                            offset += chunkSize;
                            readNext();
                        };
                        reader.onerror = function() {
                            R8BlobBridge.onBlobError(token, 'Failed reading media blob chunk.');
                        };
                        reader.readAsDataURL(slice);
                    }
                    readNext();
                }
                var cached = window.__r8BlobCache && window.__r8BlobCache[blobUrl];
                if (cached) {
                    processBlob(cached);
                } else {
                    fetch(blobUrl).then(function(r) { return r.blob(); }).then(processBlob).catch(function(err) {
                        R8BlobBridge.onBlobError(token, (err && err.message) ? err.message : 'Unable to fetch blob media.');
                    });
                }
            })();
        """.trimIndent()

        mainHandler.post {
            webView.evaluateJavascript(js, null)
        }
    }

    @JavascriptInterface
    fun onBlobChunk(token: String, base64Chunk: String) {
        if (!isSafeToken(token)) return
        val session = sessions[token] ?: return
        try {
            val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
            if (session.totalWritten + bytes.size > 500L * 1024L * 1024L) {
                throw IllegalStateException("Blob exceeds maximum supported size")
            }
            session.output.write(bytes)
            session.totalWritten += bytes.size
        } catch (e: Exception) {
            onBlobError(token, e.localizedMessage ?: "Failed writing media chunk")
        }
    }

    @JavascriptInterface
    fun onBlobComplete(token: String, detectedMime: String) {
        if (!isSafeToken(token)) return
        val session = sessions.remove(token) ?: return
        runCatching {
            session.output.flush()
            session.output.close()
        }
        val effectiveMime = detectedMime.takeIf { it.contains("/") } ?: session.fallbackMime
        val uriString = Uri.fromFile(session.file).toString()
        val length = session.file.length()
        mainHandler.post {
            onReadyForDownload(
                uriString,
                session.userAgent,
                session.contentDisposition,
                effectiveMime,
                length
            )
        }
    }

    @JavascriptInterface
    fun onBlobError(token: String, errorMsg: String) {
        if (!isSafeToken(token)) return
        val session = sessions.remove(token) ?: return
        runCatching { session.output.close() }
        runCatching { session.file.delete() }
        mainHandler.post {
            onError(errorMsg.ifBlank { "Unable to extract blob photo/video." })
        }
    }
}

object R8WebViewFactory {

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private data class AppliedWebConfig(
        val isIncognito: Boolean,
        val isDesktopMode: Boolean,
        val zoomPercent: Int,
        val javaScriptEnabled: Boolean,
        val dataSaverEnabled: Boolean,
        val fontSizePercent: Int,
        val customUserAgent: String,
        val safeBrowsingEnabled: Boolean,
        val blockThirdPartyCookies: Boolean
    )

    private val blobBridges = WeakHashMap<WebView, R8BlobDownloadBridge>()
    private val appliedConfigs = WeakHashMap<WebView, AppliedWebConfig>()
    private val desktopModeByWebView = WeakHashMap<WebView, Boolean>()
    private val currentPageHosts = ConcurrentHashMap<Int, String>()
    @Volatile
    private var cachedDefaultUserAgent: String? = null

    private val DESKTOP_VIEWPORT_JS = """
        (function() {
            try {
                var head = document.head || document.getElementsByTagName('head')[0];
                if (!head) return;
                var vp = document.querySelector('meta[name="viewport"]');
                if (!vp) {
                    vp = document.createElement('meta');
                    vp.name = 'viewport';
                    head.appendChild(vp);
                }
                vp.setAttribute('content', 'width=1280, initial-scale=0.35, minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes');
                if (document.documentElement) {
                    document.documentElement.style.webkitTextSizeAdjust = 'none';
                    document.documentElement.style.textSizeAdjust = 'none';
                }
                if (document.body) {
                    document.body.style.webkitTextSizeAdjust = 'none';
                    document.body.style.textSizeAdjust = 'none';
                }
                if (!window.__r8DesktopSpoofed) {
                    window.__r8DesktopSpoofed = true;
                    try { Object.defineProperty(navigator, 'platform', { get: function() { return 'Win32'; } }); } catch(e) {}
                    try { Object.defineProperty(navigator, 'maxTouchPoints', { get: function() { return 0; } }); } catch(e) {}
                }
            } catch(e) {}
        })();
    """.trimIndent()

    fun applyDesktopViewportIfEnabled(webView: WebView) {
        if (desktopModeByWebView[webView] == true && webView.settings.javaScriptEnabled) {
            webView.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
        }
    }

    fun triggerBlobDownload(webView: WebView, blobUrl: String, fallbackMime: String) {
        val bridge = blobBridges[webView] ?: return
        bridge.captureBlobUrl(
            webView = webView,
            blobUrl = blobUrl,
            userAgent = webView.settings.userAgentString.orEmpty(),
            contentDisposition = "",
            mimeType = fallbackMime
        )
    }

    private val BLOB_HOOK_JS = """
        (function() {
            if (window.__r8BlobPatched || !window.URL || !window.URL.createObjectURL) return;
            window.__r8BlobPatched = true;
            window.__r8BlobCache = {};
            window.__r8BlobOrder = [];
            var origCreate = window.URL.createObjectURL.bind(window.URL);
            window.URL.createObjectURL = function(obj) {
                var url = origCreate(obj);
                try {
                    if (obj instanceof Blob && obj.size <= 35 * 1024 * 1024) {
                        window.__r8BlobCache[url] = obj;
                        window.__r8BlobOrder.push(url);
                        if (window.__r8BlobOrder.length > 4) {
                            var oldest = window.__r8BlobOrder.shift();
                            delete window.__r8BlobCache[oldest];
                        }
                    }
                } catch(e) {}
                return url;
            };
        })();
    """.trimIndent()

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun createConfiguredWebView(
        context: Context,
        tab: BrowserTab,
        settings: BrowserSettingsState,
        adBlockEngine: AdBlockEngine,
        callbacks: WebViewCallbacks
    ): WebView {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isScrollbarFadingEnabled = true
        }

        val blobBridge = R8BlobDownloadBridge(
            context = context.applicationContext,
            onReadyForDownload = { stagedUri, ua, disp, mime, len ->
                callbacks.onDownloadRequested(stagedUri, ua, disp, mime, len)
            },
            onError = { err ->
                callbacks.onDownloadError(err)
            }
        )
        webView.addJavascriptInterface(blobBridge, "R8BlobBridge")
        blobBridges[webView] = blobBridge

        applySettings(webView, tab, settings)

        var lastTouchX = 0f
        var lastTouchY = 0f
        webView.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) {
                lastTouchX = event.x
                lastTouchY = event.y
            }
            false
        }

        webView.setOnLongClickListener { view ->
            val hit = (view as? WebView)?.hitTestResult
            val hitType = hit?.type ?: WebView.HitTestResult.UNKNOWN_TYPE
            val hitExtra = hit?.extra.orEmpty()
            if ((hitType == WebView.HitTestResult.IMAGE_TYPE ||
                    hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) &&
                hitExtra.isNotBlank()
            ) {
                callbacks.onMediaLongPressed(hitExtra, false)
                return@setOnLongClickListener true
            }

            // Detect <video> or overlaid <img> elements under the touch point via JS
            val density = view.resources.displayMetrics.density.coerceAtLeast(1f)
            val cssX = (lastTouchX / density)
            val cssY = (lastTouchY / density)
            val probeJs = """
                (function() {
                    var els = document.elementsFromPoint($cssX, $cssY) || [];
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        if (!el || !el.tagName) continue;
                        var tag = el.tagName.toUpperCase();
                        if (tag === 'VIDEO') {
                            var src = el.currentSrc || el.src || '';
                            if (!src) {
                                var s = el.querySelector('source[src]');
                                if (s) src = s.src || '';
                            }
                            if (src) return JSON.stringify({ url: src, video: true });
                        }
                        if (tag === 'IMG') {
                            var isrc = el.currentSrc || el.src || '';
                            if (isrc) return JSON.stringify({ url: isrc, video: false });
                        }
                    }
                    return '';
                })();
            """.trimIndent()
            webView.evaluateJavascript(probeJs) { raw ->
                runCatching {
                    val jsonText = org.json.JSONTokener(raw).nextValue()?.toString().orEmpty()
                    if (jsonText.startsWith("{")) {
                        val obj = JSONObject(jsonText)
                        val mediaUrl = obj.optString("url")
                        val isVideo = obj.optBoolean("video", false)
                        if (mediaUrl.isNotBlank()) {
                            callbacks.onMediaLongPressed(mediaUrl, isVideo)
                        }
                    }
                }
            }
            false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about") {
                    if (scheme == "http" && settings.httpsOnlyEnabled && request.isForMainFrame) {
                        val upgraded = uri.buildUpon().scheme("https").build().toString()
                        view.loadUrl(upgraded)
                        return true
                    }
                    return false
                }
                // External schemes like tg://, mailto:, tel:, intent:// handled safely via confirmation
                callbacks.onExternalSchemeRequested(uri.toString())
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val reqUrl = request.url?.toString() ?: return super.shouldInterceptRequest(view, request)
                val pageHost = currentPageHosts[System.identityHashCode(view)]
                    ?: runCatching { Uri.parse(tab.url).host }.getOrNull()
                    ?: runCatching { Uri.parse(request.requestHeaders["Referer"]).host }.getOrNull()
                val blocked = adBlockEngine.shouldBlockRequest(reqUrl, pageHost, settings.adBlockEnabled)
                if (blocked != BlockCategory.NONE) {
                    callbacks.onBlockedResource(blocked)
                    return adBlockEngine.createEmptyBlockedResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) {
                    runCatching { Uri.parse(url).host }.getOrNull()?.let { host ->
                        currentPageHosts[System.identityHashCode(view)] = host
                    }
                    callbacks.onPageStarted(url)
                }
                if (settings.javaScriptEnabled) {
                    view.evaluateJavascript(BLOB_HOOK_JS, null)
                    applyDesktopViewportIfEnabled(view)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                if (settings.javaScriptEnabled) {
                    view.evaluateJavascript(BLOB_HOOK_JS, null)
                    applyDesktopViewportIfEnabled(view)
                }
                callbacks.onPageFinished(
                    url.orEmpty(),
                    view.title.orEmpty().ifBlank { url.orEmpty() },
                    view.canGoBack(),
                    view.canGoForward()
                )
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                // SECURITY INVARIANT: Never call handler.proceed() or bypass SSL certificate validation
                handler.cancel()
                val failingUrl = error.url.orEmpty()
                val failingHost = runCatching { Uri.parse(failingUrl).host?.lowercase() }.getOrNull()
                val activeHost = (currentPageHosts[System.identityHashCode(view)]
                    ?: runCatching { Uri.parse(view.url).host }.getOrNull()
                    ?: runCatching { Uri.parse(tab.url).host }.getOrNull())?.lowercase()

                // Only block the entire page if the main site's own certificate failed (ignore broken 3rd-party subresources)
                val isMainSiteError = failingHost.isNullOrBlank() ||
                    activeHost.isNullOrBlank() ||
                    failingHost == activeHost ||
                    failingHost.endsWith(".$activeHost") ||
                    activeHost.endsWith(".$failingHost")

                if (isMainSiteError) {
                    val cert = error.certificate
                    callbacks.onSslError(
                        SslWarningInfo(
                            failingUrl = failingUrl,
                            primaryError = error.primaryError,
                            issuedTo = cert?.issuedTo?.dName ?: "Unknown subject",
                            issuedBy = cert?.issuedBy?.dName ?: "Unknown issuer"
                        )
                    )
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame) {
                    callbacks.onNetworkError(
                        NetworkErrorInfo(
                            failingUrl = request.url?.toString().orEmpty(),
                            errorCode = error.errorCode,
                            description = error.description?.toString().orEmpty().ifBlank { "Network connection error" }
                        )
                    )
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                callbacks.onProgressChanged(newProgress)
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleReceived(title)
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                callbacks.onFileChooserRequested(filePathCallback, fileChooserParams.acceptTypes)
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    callbacks.onShowCustomView(view, callback)
                }
            }

            override fun onHideCustomView() {
                callbacks.onHideCustomView()
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request != null) {
                    callbacks.onWebPermissionRequest(request)
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (origin != null && callback != null) {
                    callbacks.onGeolocationRequest(origin, callback)
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val hit = view?.hitTestResult
                val url = hit?.extra
                if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                    callbacks.onOpenInNewTab(url)
                    return true
                }
                return false
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            if (!url.isNullOrBlank()) {
                val effectiveUa = userAgent.orEmpty().ifBlank { webView.settings.userAgentString.orEmpty() }
                if (url.startsWith("blob:", ignoreCase = true)) {
                    blobBridge.captureBlobUrl(
                        webView = webView,
                        blobUrl = url,
                        userAgent = effectiveUa,
                        contentDisposition = contentDisposition.orEmpty(),
                        mimeType = mimeType.orEmpty()
                    )
                } else {
                    callbacks.onDownloadRequested(
                        url,
                        effectiveUa,
                        contentDisposition.orEmpty(),
                        mimeType.orEmpty(),
                        contentLength
                    )
                }
            }
        }

        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, tab: BrowserTab, settings: BrowserSettingsState) {
        val nextConfig = AppliedWebConfig(
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            zoomPercent = tab.zoomPercent,
            javaScriptEnabled = settings.javaScriptEnabled,
            dataSaverEnabled = settings.dataSaverEnabled,
            fontSizePercent = settings.fontSizePercent,
            customUserAgent = settings.customUserAgent,
            safeBrowsingEnabled = settings.safeBrowsingEnabled,
            blockThirdPartyCookies = settings.blockThirdPartyCookies
        )
        if (appliedConfigs[webView] == nextConfig) {
            return
        }
        val previousConfig = appliedConfigs[webView]
        appliedConfigs[webView] = nextConfig
        desktopModeByWebView[webView] = tab.isDesktopMode

        val ws = webView.settings
        ws.javaScriptEnabled = settings.javaScriptEnabled
        ws.domStorageEnabled = !tab.isIncognito
        ws.databaseEnabled = !tab.isIncognito
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.setSupportZoom(true)
        ws.loadWithOverviewMode = true
        ws.useWideViewPort = true
        ws.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        ws.mediaPlaybackRequiresUserGesture = true
        ws.setSupportMultipleWindows(true)
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        // Hardened file access restrictions
        ws.allowFileAccess = false
        ws.allowContentAccess = true
        @Suppress("DEPRECATION")
        ws.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        ws.allowUniversalAccessFromFileURLs = false

        // Data saver & font zoom (Via Browser style: avoid mobile font inflation in Desktop Mode)
        ws.loadsImagesAutomatically = !settings.dataSaverEnabled
        ws.textZoom = if (tab.isDesktopMode) {
            tab.zoomPercent
        } else {
            (settings.fontSizePercent * tab.zoomPercent) / 100
        }

        // User-Agent: desktop (Windows Chrome) vs mobile vs custom (cached default UA avoids repeated WebView IPC)
        val defaultUa = cachedDefaultUserAgent ?: WebSettings.getDefaultUserAgent(webView.context).also {
            cachedDefaultUserAgent = it
        }
        ws.userAgentString = when {
            settings.customUserAgent.isNotBlank() -> settings.customUserAgent
            tab.isDesktopMode -> DESKTOP_USER_AGENT
            else -> defaultUa
        }

        if (previousConfig != null && previousConfig.isDesktopMode != tab.isDesktopMode) {
            webView.setInitialScale(0)
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(ws, settings.safeBrowsingEnabled)
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(!tab.isIncognito)
        cookieManager.setAcceptThirdPartyCookies(
            webView,
            !tab.isIncognito && !settings.blockThirdPartyCookies
        )
    }

    fun captureTabThumbnailBitmap(webView: WebView): Bitmap? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return try {
            val scale = 0.35f
            val targetW = (webView.width * scale).toInt().coerceAtLeast(120)
            val targetH = (webView.height * scale).toInt().coerceAtLeast(160)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(targetW.toFloat() / webView.width, targetH.toFloat() / webView.height)
            webView.draw(canvas)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    fun captureViewportBitmap(webView: WebView): Bitmap? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return try {
            val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    fun captureFullPageBitmap(webView: WebView): Bitmap? {
        if (webView.width <= 0 || webView.contentHeight <= 0) return captureViewportBitmap(webView)
        return try {
            val density = webView.resources.displayMetrics.density
            val fullHeight = (webView.contentHeight * density).toInt().coerceIn(webView.height, webView.height * 6)
            val bitmap = Bitmap.createBitmap(webView.width, fullHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)
            bitmap
        } catch (_: Throwable) {
            captureViewportBitmap(webView)
        }
    }

    fun extractReadablePageSnapshot(webView: WebView, onExtracted: (title: String, text: String, domStatsJson: String) -> Unit) {
        val script = """
            (function() {
                var title = document.title || '';
                var selection = window.getSelection ? window.getSelection().toString() : '';
                var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
                var stats = {
                    links: document.querySelectorAll('a').length,
                    images: document.querySelectorAll('img').length,
                    scripts: document.querySelectorAll('script').length,
                    stylesheets: document.querySelectorAll('link[rel="stylesheet"], style').length,
                    nodes: document.querySelectorAll('*').length,
                    viewport: window.innerWidth + 'x' + window.innerHeight,
                    charset: document.characterSet || 'UTF-8',
                    selection: selection.substring(0, 2000)
                };
                return JSON.stringify({ title: title, text: bodyText.substring(0, 18000), stats: stats });
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            try {
                // evaluateJavascript returns a JSON-encoded string literal
                val unwrapped = org.json.JSONTokener(raw).nextValue()?.toString().orEmpty()
                val obj = JSONObject(unwrapped)
                val title = obj.optString("title")
                val text = obj.optString("text")
                val stats = obj.optJSONObject("stats")?.toString(2).orEmpty()
                onExtracted(title, text, stats)
            } catch (_: Exception) {
                onExtracted(webView.title.orEmpty(), "", "{}")
            }
        }
    }
}
