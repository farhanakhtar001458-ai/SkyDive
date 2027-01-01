package com.skydive.agent.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveContentRedactorTest {

    @Test
    fun `redacts Gemini and OpenAI API keys`() {
        val sample = "key1=AIzaSyDummyKeyValue1234567890abcdef and key2=sk-proj-1234567890abcdef1234"
        val clean = SensitiveContentRedactor.redact(sample)
        assertFalse(clean.contains("AIzaSy"))
        assertFalse(clean.contains("sk-proj-"))
        assertTrue(clean.contains("[REDACTED_KEY]"))
    }

    @Test
    fun `redacts Bearer token`() {
        val clean = SensitiveContentRedactor.redact("Authorization: Bearer abcDEF123.xyz-456==")
        assertEquals("Authorization: Bearer [REDACTED_TOKEN]", clean)
    }

    @Test
    fun `redacts English and Hindi OTPs`() {
        assertTrue(SensitiveContentRedactor.redact("Your OTP: 482910").contains("[REDACTED_CODE]"))
        assertFalse(SensitiveContentRedactor.redact("Your OTP: 482910").contains("482910"))
        assertTrue(SensitiveContentRedactor.redact("ओटीपी: 991234").contains("[REDACTED_CODE]"))
    }

    @Test
    fun `redacts Luhn-valid card number and leaves regular IDs untouched`() {
        val withCard = "Card 4532 0151 1283 0366 charged"
        val cleanCard = SensitiveContentRedactor.redact(withCard)
        assertTrue(cleanCard.contains("[REDACTED_CARD_****0366]"))
        assertFalse(cleanCard.contains("4532"))

        val regularNumber = "Order id 12345678901234" // fails Luhn check
        assertEquals(regularNumber, SensitiveContentRedactor.redact(regularNumber))
    }

    @Test
    fun `detects sensitive packages and fields`() {
        assertTrue(SensitiveContentRedactor.isSensitivePackage("com.google.android.apps.nbu.paisa.user"))
        assertTrue(SensitiveContentRedactor.isSensitivePackage("com.phonepe.app"))
        assertTrue(SensitiveContentRedactor.isSensitivePackage("com.android.vending.billing"))
        assertFalse(SensitiveContentRedactor.isSensitivePackage("com.google.android.youtube"))

        assertTrue(SensitiveContentRedactor.looksLikeSensitiveField("", "et_upi_pin", ""))
        assertTrue(SensitiveContentRedactor.looksLikeSensitiveField("Enter OTP", "", ""))
        assertFalse(SensitiveContentRedactor.looksLikeSensitiveField("Search videos", "search_edit_text", ""))
    }
}
