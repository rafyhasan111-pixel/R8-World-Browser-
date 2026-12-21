package com.example

import com.example.browser.engine.SearchEngineCatalog
import com.example.core.SecurityUtils
import com.example.developer.DeveloperToolkitService
import com.example.developer.R8_SOURCE_GUARD_MESSAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R8WorldCoreTests {

    @Test
    fun `search engine catalog contains default Google and alternate engines`() {
        assertEquals("Google", SearchEngineCatalog.findById("google").name)
        assertEquals("DuckDuckGo", SearchEngineCatalog.findById("duckduckgo").name)
        assertEquals("Bing", SearchEngineCatalog.findById("bing").name)
        assertEquals("Brave Search", SearchEngineCatalog.findById("brave").name)
        assertEquals("Wikipedia", SearchEngineCatalog.findById("wikipedia").name)
        assertEquals("Google", SearchEngineCatalog.findById("non_existent").name)
    }

    @Test
    fun `telegram url normalization supports handles, t_me, and tg links`() {
        assertEquals("https://t.me/my_channel", SecurityUtils.normalizeTelegramUrl("@my_channel"))
        assertEquals("https://t.me/my_channel", SecurityUtils.normalizeTelegramUrl("t.me/my_channel"))
        assertEquals("https://t.me/my_channel", SecurityUtils.normalizeTelegramUrl("tg://resolve?domain=my_channel"))
        assertEquals("https://t.me/r8world", SecurityUtils.normalizeTelegramUrl("   "))
    }

    @Test
    fun `pin hashing uses salted SHA-256 and verifies correctly`() {
        val salt = "r8_world_test_salt_123"
        val hash = SecurityUtils.hashPin("2580", salt)
        assertEquals(64, hash.length)
        assertNotEquals("2580", hash)
        assertTrue(SecurityUtils.verifyPin("2580", salt, hash))
        assertFalse(SecurityUtils.verifyPin("0000", salt, hash))
        assertFalse(SecurityUtils.verifyPin("2580", "", hash))
    }

    @Test
    fun `r8 source guard detects r8 anywhere in url`() {
        assertTrue(DeveloperToolkitService.isProtectedR8Url("https://r8world.com"))
        assertTrue(DeveloperToolkitService.isProtectedR8Url("https://example.com/R8/app"))
        assertTrue(DeveloperToolkitService.isProtectedR8Url("https://site.org/?ref=r8"))
        assertFalse(DeveloperToolkitService.isProtectedR8Url("https://example.com/index.html"))
        assertTrue(R8_SOURCE_GUARD_MESSAGE.contains("I FUCK YOU Bro"))
    }

    @Test
    fun `unified html bundles linked css and js inside html tags`() {
        val raw = """
            <html><head>
            <link rel="stylesheet" href="/css/app.css">
            </head><body><h1>Hello</h1>
            <script src="/js/main.js"></script>
            </body></html>
        """.trimIndent()
        val unified = DeveloperToolkitService.buildUnifiedHtml(raw, "https://example.com/page") { assetUrl ->
            when (assetUrl) {
                "https://example.com/css/app.css" -> "body { color: #00e5ff; }"
                "https://example.com/js/main.js" -> "console.log('ready');"
                else -> null
            }
        }
        assertTrue(unified.contains("<style data-r8-inlined=\"https://example.com/css/app.css\">"))
        assertTrue(unified.contains("body { color: #00e5ff; }"))
        assertTrue(unified.contains("<script data-r8-inlined=\"https://example.com/js/main.js\">"))
        assertTrue(unified.contains("console.log('ready');"))
    }

    @Test
    fun `ai chat history sanitization alternates user and model and drops trailing user turn`() {
        val raw = listOf(
            com.example.ai.AiChatMessage(isUser = false, text = "orphan model"),
            com.example.ai.AiChatMessage(isUser = true, text = "first q"),
            com.example.ai.AiChatMessage(isUser = true, text = "dup q"),
            com.example.ai.AiChatMessage(isUser = false, text = "first a"),
            com.example.ai.AiChatMessage(isUser = true, text = "trailing q")
        )
        val cleaned = com.example.ai.AiAssistantRepository.sanitizeChatHistory(raw)
        assertEquals(2, cleaned.size)
        assertTrue(cleaned[0].isUser)
        assertEquals("first q", cleaned[0].text)
        assertFalse(cleaned[1].isUser)
        assertEquals("first a", cleaned[1].text)
    }
}
