package com.example

import com.example.browser.engine.SearchEngineCatalog
import com.example.core.SecurityUtils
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
}
