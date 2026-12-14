package com.example.developer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit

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
    val error: String? = null
)

class DeveloperToolkitService {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun inspectUrlSource(url: String): DeveloperInspectionResult = withContext(Dispatchers.IO) {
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
                error = "Open an HTTP/HTTPS webpage first to inspect raw source and headers."
            )
        }

        val startMs = System.currentTimeMillis()
        try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startMs
                val rawBody = response.body?.string().orEmpty().take(120_000)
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

                val cssList = extractTags(rawBody, "style").plus(extractExternalRefs(rawBody, "link", "stylesheet"))
                val jsList = extractTags(rawBody, "script").plus(extractScriptSrcs(rawBody))
                val formattedJson = tryPrettyJson(rawBody)

                DeveloperInspectionResult(
                    url = response.request.url.toString(),
                    statusCode = response.code,
                    latencyMs = latency,
                    contentType = contentType,
                    contentLengthBytes = rawBody.toByteArray().size.toLong(),
                    headers = headerMap,
                    rawHtmlSource = rawBody,
                    extractedCssSnippets = cssList,
                    extractedJsSnippets = jsList,
                    formattedJson = formattedJson,
                    sslDetails = sslDetails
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

    private fun certSha256(encoded: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun extractTags(html: String, tag: String): List<String> {
        val regex = Regex("<$tag[^>]*>([\\s\\S]*?)</$tag>", RegexOption.IGNORE_CASE)
        return regex.findAll(html)
            .mapNotNull { match ->
                val content = match.groupValues[1].trim()
                if (content.isNotBlank()) content.take(1500) else null
            }
            .take(15)
            .toList()
    }

    private fun extractExternalRefs(html: String, tag: String, relFilter: String): List<String> {
        val regex = Regex("<$tag[^>]*rel=[\"']$relFilter[\"'][^>]*href=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
        return regex.findAll(html).map { "External CSS: ${it.groupValues[1]}" }.take(20).toList()
    }

    private fun extractScriptSrcs(html: String): List<String> {
        val regex = Regex("<script[^>]*src=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
        return regex.findAll(html).map { "External JS: ${it.groupValues[1]}" }.take(25).toList()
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
}
