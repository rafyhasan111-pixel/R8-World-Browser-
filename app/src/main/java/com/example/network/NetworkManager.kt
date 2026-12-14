package com.example.network

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Process
import android.provider.Settings
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class NetworkStatusState(
    val isOnline: Boolean = true,
    val transportLabel: String = "Connected",
    val isVpnActive: Boolean = false,
    val isMetered: Boolean = false,
    val sessionRxBytes: Long = 0L,
    val sessionTxBytes: Long = 0L,
    val proxySupported: Boolean = false,
    val activeProxy: String = ""
)

data class DohQueryResult(
    val host: String,
    val server: String,
    val resolvedIps: List<String>,
    val latencyMs: Long,
    val error: String? = null
)

class NetworkManager(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val baselineRx = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
    private val baselineTx = TrafficStats.getUidTxBytes(Process.myUid()).coerceAtLeast(0L)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(
        NetworkStatusState(
            proxySupported = runCatching {
                WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
            }.getOrDefault(false)
        )
    )
    val status: StateFlow<NetworkStatusState> = _status.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshStatus()
        override fun onLost(network: Network) = refreshStatus()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refreshStatus()
    }

    init {
        refreshStatus()
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        }
    }

    fun refreshStatus() {
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }

        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isMetered = connectivityManager.isActiveNetworkMetered
        val transport = when {
            !isOnline -> "Offline"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Connected"
        }

        val currentRx = (TrafficStats.getUidRxBytes(Process.myUid()) - baselineRx).coerceAtLeast(0L)
        val currentTx = (TrafficStats.getUidTxBytes(Process.myUid()) - baselineTx).coerceAtLeast(0L)

        _status.update {
            it.copy(
                isOnline = isOnline,
                transportLabel = if (isVpn) "$transport • VPN" else transport,
                isVpnActive = isVpn,
                isMetered = isMetered,
                sessionRxBytes = currentRx,
                sessionTxBytes = currentTx
            )
        }
    }

    fun applyWebViewProxy(hostPort: String): Result<String> {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return Result.failure(UnsupportedOperationException("WebView proxy override is not supported on this device."))
        }
        return try {
            val trimmed = hostPort.trim()
            if (trimmed.isEmpty()) {
                ProxyController.getInstance().clearProxyOverride({ }, Runnable { })
                _status.update { it.copy(activeProxy = "") }
                Result.success("Proxy cleared (using system network)")
            } else {
                val proxyConfig = ProxyConfig.Builder()
                    .addProxyRule(trimmed)
                    .addDirect()
                    .build()
                ProxyController.getInstance().setProxyOverride(proxyConfig, { }, Runnable { })
                _status.update { it.copy(activeProxy = trimmed) }
                Result.success("Proxy applied: $trimmed")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openSystemVpnSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun testDnsOverHttps(hostname: String, dohUrl: String): DohQueryResult = withContext(Dispatchers.IO) {
        val cleanHost = hostname.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        val cleanDoh = dohUrl.trim().ifBlank { "https://dns.google/dns-query" }
        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url("$cleanDoh?name=$cleanHost&type=A")
                .header("Accept", "application/dns-json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                if (!response.isSuccessful) {
                    return@withContext DohQueryResult(
                        host = cleanHost,
                        server = cleanDoh,
                        resolvedIps = emptyList(),
                        latencyMs = latency,
                        error = "HTTP ${response.code}"
                    )
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer")
                val ips = buildList {
                    if (answers != null) {
                        for (i in 0 until answers.length()) {
                            val data = answers.optJSONObject(i)?.optString("data").orEmpty()
                            if (data.isNotBlank()) add(data)
                        }
                    }
                }
                DohQueryResult(
                    host = cleanHost,
                    server = cleanDoh,
                    resolvedIps = ips,
                    latencyMs = latency
                )
            }
        } catch (e: Exception) {
            DohQueryResult(
                host = cleanHost,
                server = cleanDoh,
                resolvedIps = emptyList(),
                latencyMs = System.currentTimeMillis() - start,
                error = e.localizedMessage ?: "DNS lookup failed"
            )
        }
    }
}
