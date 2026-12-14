package com.example.browser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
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
    val onOpenInNewTab: (url: String) -> Unit
)

object R8WebViewFactory {

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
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
        }

        applySettings(webView, tab, settings)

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
                val pageHost = runCatching { Uri.parse(tab.url).host }.getOrNull()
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
                    callbacks.onPageStarted(url)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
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
                val cert = error.certificate
                callbacks.onSslError(
                    SslWarningInfo(
                        failingUrl = error.url.orEmpty(),
                        primaryError = error.primaryError,
                        issuedTo = cert?.issuedTo?.dName ?: "Unknown subject",
                        issuedBy = cert?.issuedBy?.dName ?: "Unknown issuer"
                    )
                )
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
                callbacks.onDownloadRequested(
                    url,
                    userAgent.orEmpty(),
                    contentDisposition.orEmpty(),
                    mimeType.orEmpty(),
                    contentLength
                )
            }
        }

        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, tab: BrowserTab, settings: BrowserSettingsState) {
        val ws = webView.settings
        ws.javaScriptEnabled = settings.javaScriptEnabled
        ws.domStorageEnabled = !tab.isIncognito
        ws.databaseEnabled = !tab.isIncognito
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.setSupportZoom(true)
        ws.loadWithOverviewMode = true
        ws.useWideViewPort = true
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

        // Data saver & font zoom
        ws.loadsImagesAutomatically = !settings.dataSaverEnabled
        ws.textZoom = (settings.fontSizePercent * tab.zoomPercent) / 100

        // User-Agent: desktop vs mobile vs custom
        val defaultUa = WebSettings.getDefaultUserAgent(webView.context)
        ws.userAgentString = when {
            settings.customUserAgent.isNotBlank() -> settings.customUserAgent
            tab.isDesktopMode -> DESKTOP_USER_AGENT
            else -> defaultUa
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
