package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom

object SecurityUtils {

    private val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "https", "http", "tg", "mailto", "tel", "sms", "geo", "market"
    )

    tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    tailrec fun Context?.findFragmentActivity(): FragmentActivity? = when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.findFragmentActivity()
        else -> null
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        val hashed = digest.digest(input)
        return hashed.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (salt.isBlank() || expectedHash.isBlank()) return false
        val actual = hashPin(pin, salt)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun normalizeTelegramUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return "https://t.me/r8world"
        return when {
            trimmed.startsWith("@") -> "https://t.me/${trimmed.removePrefix("@")}"
            trimmed.startsWith("tg://resolve?domain=", ignoreCase = true) -> {
                val handle = trimmed.substringAfter("domain=").substringBefore("&")
                "https://t.me/$handle"
            }
            trimmed.startsWith("t.me/", ignoreCase = true) -> "https://$trimmed"
            trimmed.startsWith("https://t.me/", ignoreCase = true) ||
                trimmed.startsWith("http://t.me/", ignoreCase = true) ->
                trimmed.replaceFirst("http://", "https://", ignoreCase = true)
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            else -> "https://t.me/$trimmed"
        }
    }

    fun extractTelegramDomain(url: String): String? {
        val uri = runCatching { Uri.parse(normalizeTelegramUrl(url)) }.getOrNull() ?: return null
        if (!uri.host.orEmpty().contains("t.me", ignoreCase = true)) return null
        val segment = uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return if (segment.startsWith("+") || segment.equals("joinchat", ignoreCase = true)) null else segment
    }

    fun openTelegramChannelExternally(context: Context, channelUrl: String): Boolean {
        val normalized = normalizeTelegramUrl(channelUrl)
        val handle = extractTelegramDomain(normalized)
        if (handle != null) {
            val tgIntent = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$handle")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(tgIntent) }.isSuccess) {
                return true
            }
        }
        return openExternalUrlSafely(context, normalized)
    }

    fun openExternalUrlSafely(context: Context, rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        return try {
            if (rawUrl.startsWith("intent://", ignoreCase = true)) {
                val parsed = Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val dataScheme = parsed.data?.scheme?.lowercase()
                if (dataScheme != null && dataScheme !in ALLOWED_EXTERNAL_SCHEMES) {
                    return false
                }
                if (parsed.resolveActivity(context.packageManager) != null) {
                    context.startActivity(parsed)
                    true
                } else {
                    val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                    if (!fallbackUrl.isNullOrBlank() &&
                        (fallbackUrl.startsWith("https://") || fallbackUrl.startsWith("http://"))
                    ) {
                        val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(fallbackIntent)
                        true
                    } else {
                        false
                    }
                }
            } else {
                val uri = Uri.parse(rawUrl)
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme !in ALLOWED_EXTERNAL_SCHEMES) return false
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
