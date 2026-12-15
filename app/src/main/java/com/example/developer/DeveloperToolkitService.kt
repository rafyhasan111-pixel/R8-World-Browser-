package com.example.developer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit

const val R8_SOURCE_GUARD_MESSAGE =
    "কীরে চুদির ভাই, তুই আমাকে ব্যবহার করে আমার বসের ওয়েবসাইটের কোড চুরি করতে চাস | I FUCK YOU Bro"

data class SslCertificateDetails(
    val subject: String = "Unavailable",
    val issuer: String = "Unavailable",
    val validFrom: String = "Unavailable",
    val validUntil: String = "Unavailable",
    val tlsProtocol: String = "Unavailable",
    val cipherSuite: String = "Unavailable",
    val sha256Fingerprint: String = "Unavailable"
)

data class DeveloperInspectionResult(
    val url: String,
    val statusCode: Int,
    val latencyMs: Long,
    val contentType: String,
    val contentLengthBytes: Long,
    val headers: Map<String, String>,
    val rawHtmlSource: String,
    val extractedCssSnippets: List<String>,
    val extractedJsSnippets: List<String>,
    val formattedJson: String?,
    val sslDetails: SslCertificateDetails?,
    val isR8Protected: Boolean = false,
    val error: String? = null
)

class DeveloperToolkitService {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val assetClient = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun inspectUrlSource(url: String): DeveloperInspectionResult = withContext(Dispatchers.IO) {
        if (isProtectedR8Url(url)) {
            return@withContext protectedR8Result(url)
        }

        if (url.isBlank() || !url.startsWith("http", ignoreCase = true)) {
            return@withContext DeveloperInspectionResult(
                url = url,
                statusCode = 0,
                latencyMs = 0L,
                contentType = "",
                contentLengthBytes = 0L,
                headers = emptyMap(),
                rawHtmlSource = "",
                extractedCssSnippets = emptyList(),
                extractedJsSnippets = emptyList(),
                formattedJson = null,
                sslDetails = null,
                error = "Open an HTTP/HTTPS webpage first to inspect HTML source and headers."
            )
        }

        val startMs = System.currentTimeMillis()
        try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startMs
                val finalUrl = response.request.url.toString()
                if (isProtectedR8Url(finalUrl)) {
                    return@withContext protectedR8Result(finalUrl, latency)
                }

                val rawBody = response.body?.string().orEmpty().take(1_500_000)
                val contentType = response.header("Content-Type").orEmpty()
                val headerMap = response.headers.toMultimap()
                    .mapValues { it.value.joinToString(", ") }

                val sslDetails = response.handshake?.let { hs ->
                    val leaf = hs.peerCertificates.firstOrNull() as? X509Certificate
                    SslCertificateDetails(
                        subject = leaf?.subjectX500Principal?.name ?: "Unknown",
                        issuer = leaf?.issuerX500Principal?.name ?: "Unknown",
                        validFrom = leaf?.notBefore?.toString() ?: "Unknown",
                        validUntil = leaf?.notAfter?.toString() ?: "Unknown",
                        tlsProtocol = hs.tlsVersion.javaName,
                        cipherSuite = hs.cipherSuite.javaName,
                        sha256Fingerprint = leaf?.let { certSha256(it.encoded) } ?: "Unavailable"
                    )
                }

                val isJsonOrPlain = contentType.contains("json", ignoreCase = true) ||
                    (rawBody.trimStart().startsWith("{") || rawBody.trimStart().startsWith("["))

                val unifiedHtml = if (isJsonOrPlain) {
                    rawBody
                } else {
                    buildUnifiedHtml(rawBody, finalUrl) { assetUrl ->
                        if (isProtectedR8Url(assetUrl)) null else fetchAssetText(assetUrl)
                    }
                }
                val formattedJson = tryPrettyJson(rawBody)

                DeveloperInspectionResult(
                    url = finalUrl,
                    statusCode = response.code,
                    latencyMs = latency,
                    contentType = contentType,
                    contentLengthBytes = unifiedHtml.toByteArray(Charsets.UTF_8).size.toLong(),
                    headers = headerMap,
                    rawHtmlSource = unifiedHtml,
                    extractedCssSnippets = emptyList(),
                    extractedJsSnippets = emptyList(),
                    formattedJson = formattedJson,
                    sslDetails = sslDetails,
                    isR8Protected = false
                )
            }
        } catch (e: Exception) {
            DeveloperInspectionResult(
                url = url,
                statusCode = 0,
                latencyMs = System.currentTimeMillis() - startMs,
                contentType = "",
                contentLengthBytes = 0L,
                headers = emptyMap(),
                rawHtmlSource = "",
                extractedCssSnippets = emptyList(),
                extractedJsSnippets = emptyList(),
                formattedJson = null,
                sslDetails = null,
                error = e.localizedMessage ?: "Inspection request failed"
            )
        }
    }

    private fun protectedR8Result(url: String, latencyMs: Long = 0L): DeveloperInspectionResult {
        return DeveloperInspectionResult(
            url = url,
            statusCode = 403,
            latencyMs = latencyMs,
            contentType = "text/plain; charset=utf-8",
            contentLengthBytes = R8_SOURCE_GUARD_MESSAGE.toByteArray(Charsets.UTF_8).size.toLong(),
            headers = emptyMap(),
            rawHtmlSource = R8_SOURCE_GUARD_MESSAGE,
            extractedCssSnippets = emptyList(),
            extractedJsSnippets = emptyList(),
            formattedJson = null,
            sslDetails = null,
            isR8Protected = true,
            error = null
        )
    }

    private fun fetchAssetText(assetUrl: String): String? {
        return try {
            val req = Request.Builder().url(assetUrl).build()
            assetClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()?.take(250_000)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun certSha256(encoded: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    fun tryPrettyJson(raw: String): String? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
        return try {
            if (trimmed.startsWith("{")) JSONObject(trimmed).toString(2)
            else JSONArray(trimmed).toString(2)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val LINK_STYLESHEET_REGEX = Regex(
            "<link\\b[^>]*?>",
            setOf(RegexOption.IGNORE_CASE)
        )
        private val REL_STYLESHEET_REGEX = Regex(
            "\\brel\\s*=\\s*[\"']?stylesheet[\"']?",
            setOf(RegexOption.IGNORE_CASE)
        )
        private val HREF_REGEX = Regex(
            "\\bhref\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))",
            setOf(RegexOption.IGNORE_CASE)
        )
        private val SCRIPT_SRC_REGEX = Regex(
            "<script\\b([^>]*?)\\bsrc\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))([^>]*)>([\\s\\S]*?)</script>",
            setOf(RegexOption.IGNORE_CASE)
        )

        fun isProtectedR8Url(url: String): Boolean {
            return url.contains("r8", ignoreCase = true)
        }

        /**
         * Combines HTML with external CSS (<link rel="stylesheet">) and external JS (<script src=...>)
         * into a single self-contained HTML document so CSS and JS stay unified in HTML format.
         */
        fun buildUnifiedHtml(
            rawHtml: String,
            baseUrl: String,
            fetchAsset: (String) -> String?
        ): String {
            if (rawHtml.isBlank()) return rawHtml
            val parsedBase = baseUrl.toHttpUrlOrNull()
            var cssCount = 0
            var jsCount = 0
            val maxEach = 8

            val withInlineCss = LINK_STYLESHEET_REGEX.replace(rawHtml) { match ->
                if (cssCount >= maxEach) return@replace match.value
                val tag = match.value
                if (!REL_STYLESHEET_REGEX.containsMatchIn(tag)) return@replace tag
                val hrefMatch = HREF_REGEX.find(tag) ?: return@replace tag
                val rawHref = listOf(hrefMatch.groupValues[1], hrefMatch.groupValues[2], hrefMatch.groupValues[3])
                    .firstOrNull { it.isNotBlank() } ?: return@replace tag
                val resolved = resolveUrl(parsedBase, rawHref) ?: return@replace tag
                val cssContent = fetchAsset(resolved) ?: return@replace tag
                cssCount++
                val safeCss = cssContent.replace("</style", "<\\/style", ignoreCase = true)
                "<style data-r8-inlined=\"$resolved\">\n$safeCss\n</style>"
            }

            return SCRIPT_SRC_REGEX.replace(withInlineCss) { match ->
                if (jsCount >= maxEach) return@replace match.value
                val rawSrc = listOf(match.groupValues[2], match.groupValues[3], match.groupValues[4])
                    .firstOrNull { it.isNotBlank() } ?: return@replace match.value
                val resolved = resolveUrl(parsedBase, rawSrc) ?: return@replace match.value
                val jsContent = fetchAsset(resolved) ?: return@replace match.value
                jsCount++
                val safeJs = jsContent.replace("</script", "<\\/script", ignoreCase = true)
                "<script data-r8-inlined=\"$resolved\">\n$safeJs\n</script>"
            }.take(2_000_000)
        }

        private fun resolveUrl(base: okhttp3.HttpUrl?, ref: String): String? {
            if (ref.startsWith("data:", ignoreCase = true) || ref.startsWith("javascript:", ignoreCase = true)) {
                return null
            }
            return try {
                base?.resolve(ref)?.toString() ?: ref.toHttpUrlOrNull()?.toString()
            } catch (_: Exception) {
                null
            }
        }
    }
}
