package com.example.adblock

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.core.BrowserPreferencesRepository
import com.example.database.AdBlockRuleDao
import com.example.database.AdBlockRuleEntity
import com.example.database.AdBlockRuleType
import com.example.database.R8WorldDatabase
import com.example.database.SitePreferenceDao
import com.example.database.SitePreferenceEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

enum class BlockCategory {
    NONE,
    AD,
    TRACKER
}

data class BlockedEvent(
    val url: String,
    val host: String,
    val pageHost: String,
    val category: BlockCategory,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AdBlockStats(
    val blockedAdsCount: Long = 0L,
    val blockedTrackersCount: Long = 0L,
    val builtInRuleCount: Int = 0,
    val customRuleCount: Int = 0,
    val recentEvents: List<BlockedEvent> = emptyList()
)

class AdBlockEngine(
    private val ruleDao: AdBlockRuleDao,
    private val sitePreferenceDao: SitePreferenceDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Curated EasyList-aligned ad serving domains
    private val builtInAdDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "ads.pubmatic.com",
        "pubmatic.com",
        "adnxs.com",
        "openx.net",
        "rubiconproject.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "amazon-adsystem.com",
        "advertising.com",
        "adform.net",
        "adsrvr.org",
        "media.net",
        "bidswitch.net",
        "casalemedia.com",
        "smartadserver.com",
        "yieldmo.com",
        "sharethrough.com",
        "teads.tv",
        "adcolony.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "inmobi.com",
        "mopub.com",
        "admob.com",
        "zedo.com",
        "propellerads.com",
        "popads.net",
        "popcash.net",
        "adsterra.com",
        "exoclick.com",
        "trafficjunky.net",
        "buysellads.com",
        "carbonads.net",
        "triplelift.com",
        "indexww.com",
        "33across.com",
        "sovrn.com"
    )

    // Curated EasyPrivacy-aligned telemetry & tracking domains
    private val builtInTrackerDomains = setOf(
        "google-analytics.com",
        "analytics.google.com",
        "googletagmanager.com",
        "googletagservices.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "an.facebook.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "fullstory.com",
        "mouseflow.com",
        "crazyegg.com",
        "clarity.ms",
        "mc.yandex.ru",
        "bat.bing.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "analytics.tiktok.com",
        "sc-static.net",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "kochava.com",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "rlcdn.com",
        "tapad.com",
        "chartbeat.com",
        "newrelic.com",
        "nr-data.net",
        "sentry.io",
        "bugsnag.com",
        "heapanalytics.com",
        "kissmetrics.com"
    )

    private val adPathHints = listOf(
        "/pagead/",
        "/adserver",
        "/ad_banner",
        "/adsense/",
        "/popunder",
        "banner_ad",
        "doubleclick.net/gampad"
    )

    private val trackerPathHints = listOf(
        "/gtag/js",
        "/fbevents.js",
        "/pixel.gif",
        "/track.js",
        "/analytics.js",
        "/collect?v="
    )

    @Volatile
    private var customAdDomains: Set<String> = emptySet()

    @Volatile
    private var customTrackerDomains: Set<String> = emptySet()

    @Volatile
    private var whitelistedSites: Set<String> = emptySet()

    private val siteOverrides = ConcurrentHashMap<String, SitePreferenceEntity>()

    private val _stats = MutableStateFlow(
        AdBlockStats(builtInRuleCount = builtInAdDomains.size + builtInTrackerDomains.size)
    )
    val stats: StateFlow<AdBlockStats> = _stats.asStateFlow()

    init {
        scope.launch {
            ruleDao.observeAll().collect { rules ->
                val ads = HashSet<String>()
                val trackers = HashSet<String>()
                val whitelist = HashSet<String>()
                rules.filter { it.isEnabled }.forEach { rule ->
                    val normalized = rule.pattern.trim().lowercase().removePrefix("*.")
                    if (normalized.isNotEmpty()) {
                        when (rule.ruleType) {
                            AdBlockRuleType.BLOCK_AD.name -> ads.add(normalized)
                            AdBlockRuleType.BLOCK_TRACKER.name -> trackers.add(normalized)
                            AdBlockRuleType.WHITELIST_SITE.name -> whitelist.add(normalized)
                        }
                    }
                }
                customAdDomains = ads
                customTrackerDomains = trackers
                whitelistedSites = whitelist
                _stats.update {
                    it.copy(customRuleCount = ads.size + trackers.size + whitelist.size)
                }
            }
        }
        scope.launch {
            sitePreferenceDao.observeAll().collect { list ->
                siteOverrides.clear()
                list.forEach { siteOverrides[it.host.lowercase()] = it }
            }
        }
    }

    fun isSiteShieldEnabled(pageHost: String?, globalEnabled: Boolean): Boolean {
        if (!globalEnabled) return false
        val host = pageHost?.lowercase()?.trim().orEmpty()
        if (host.isEmpty()) return true
        if (matchesDomainSet(host, whitelistedSites)) return false
        val sitePref = siteOverrides[host]
        return sitePref?.adBlockEnabled ?: true
    }

    fun shouldBlockRequest(
        requestUrl: String,
        pageHost: String?,
        globalEnabled: Boolean
    ): BlockCategory {
        if (!isSiteShieldEnabled(pageHost, globalEnabled)) return BlockCategory.NONE

        val uri = runCatching { Uri.parse(requestUrl) }.getOrNull() ?: return BlockCategory.NONE
        val scheme = uri.scheme?.lowercase() ?: return BlockCategory.NONE
        if (scheme != "http" && scheme != "https") return BlockCategory.NONE

        val host = uri.host?.lowercase() ?: return BlockCategory.NONE
        val cleanPageHost = pageHost?.lowercase().orEmpty()

        // Never block same-origin first-party requests to avoid breaking core website functionality
        if (cleanPageHost.isNotEmpty() && (host == cleanPageHost || host.endsWith(".$cleanPageHost"))) {
            return BlockCategory.NONE
        }

        val lowerUrl = requestUrl.lowercase()
        val category = when {
            matchesDomainSet(host, customAdDomains) || matchesDomainSet(host, builtInAdDomains) -> BlockCategory.AD
            matchesDomainSet(host, customTrackerDomains) || matchesDomainSet(host, builtInTrackerDomains) -> BlockCategory.TRACKER
            adPathHints.any { lowerUrl.contains(it) } -> BlockCategory.AD
            trackerPathHints.any { lowerUrl.contains(it) } -> BlockCategory.TRACKER
            else -> BlockCategory.NONE
        }

        if (category != BlockCategory.NONE) {
            recordBlock(requestUrl, host, cleanPageHost, category)
        }
        return category
    }

    private fun recordBlock(url: String, host: String, pageHost: String, category: BlockCategory) {
        _stats.update { current ->
            val event = BlockedEvent(url = url, host = host, pageHost = pageHost, category = category)
            val prev = current.recentEvents
            val updatedEvents = ArrayList<BlockedEvent>(minOf(prev.size + 1, 40)).apply {
                add(event)
                val limit = minOf(prev.size, 39)
                for (i in 0 until limit) {
                    add(prev[i])
                }
            }
            current.copy(
                blockedAdsCount = if (category == BlockCategory.AD) current.blockedAdsCount + 1 else current.blockedAdsCount,
                blockedTrackersCount = if (category == BlockCategory.TRACKER) current.blockedTrackersCount + 1 else current.blockedTrackersCount,
                recentEvents = updatedEvents
            )
        }
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        if (host in domainSet) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (parent in domainSet) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun createEmptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    suspend fun addRule(pattern: String, type: AdBlockRuleType) {
        val cleaned = pattern.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
        if (cleaned.isBlank()) return
        ruleDao.insert(AdBlockRuleEntity(pattern = cleaned, ruleType = type.name))
    }

    suspend fun toggleRule(rule: AdBlockRuleEntity) {
        ruleDao.update(rule.copy(isEnabled = !rule.isEnabled))
    }

    suspend fun deleteRule(id: Long) {
        ruleDao.deleteById(id)
    }

    suspend fun setSiteAdBlock(host: String, enabled: Boolean) {
        val cleanHost = host.trim().lowercase()
        if (cleanHost.isBlank()) return
        val existing = sitePreferenceDao.getByHost(cleanHost)
        val updated = existing?.copy(adBlockEnabled = enabled, updatedAtMs = System.currentTimeMillis())
            ?: SitePreferenceEntity(host = cleanHost, adBlockEnabled = enabled)
        sitePreferenceDao.upsert(updated)
    }

    fun resetSessionCounters() {
        _stats.update { it.copy(blockedAdsCount = 0L, blockedTrackersCount = 0L, recentEvents = emptyList()) }
    }
}

class FilterListUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val prefs = BrowserPreferencesRepository(applicationContext)
            // Ensure local ruleset index is validated and timestamp recorded
            R8WorldDatabase.getInstance(applicationContext).adBlockRuleDao().getEnabledOnce()
            prefs.updateFilterListTimestamp(System.currentTimeMillis())
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
