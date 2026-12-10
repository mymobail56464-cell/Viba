package com.example

import com.example.data.model.AppLanguage
import com.example.data.model.CallQualityMode
import com.example.data.model.PublicProfile
import com.example.data.model.ThemeMode
import com.example.data.appwrite.FounderSpec
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `founder constants match Robin Bro 69 specification`() {
        assertEquals("Robin Bro 69", FounderSpec.FOUNDER_NAME)
        assertEquals("robinbro69", FounderSpec.FOUNDER_HANDLE)
        assertEquals("rsrobinvai01@gmail.com", FounderSpec.FOUNDER_EMAIL)
        assertEquals("+8801724708654", FounderSpec.FOUNDER_PHONE_BD)
        assertEquals("+966508116463", FounderSpec.FOUNDER_PHONE_SA)
        assertEquals("Created by Robin Bro 69", FounderSpec.FOUNDER_ATTRIBUTION)
        assertFalse(FounderSpec.isVerifiedFounderUser(null))
    }

    @Test
    fun `default profile model enforces non-founder unverified defaults`() {
        val user = PublicProfile(userId = "u1", displayName = "Regular User", bivaId = "regular_1")
        assertFalse(user.founder)
        assertFalse(user.verified)
        assertEquals("user", user.role)
        assertTrue(user.discoverable)
    }

    @Test
    fun `enum wire values map accurately`() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromWire("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWire("unknown"))
        assertEquals(AppLanguage.BENGALI, AppLanguage.fromCode("bn"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("invalid"))
        assertEquals(CallQualityMode.AUDIO_ONLY, CallQualityMode.fromWire("audio_only"))
    }

    @Test
    fun `international phone normalization formats Bangladesh and Saudi Arabia numbers`() {
        val bd = InternationalSupport.countries.first { it.isoCode == "BD" }
        val sa = InternationalSupport.countries.first { it.isoCode == "SA" }

        assertEquals("+8801724708654", InternationalSupport.normalizeToE164(bd, "01724708654"))
        assertEquals("+8801724708654", InternationalSupport.normalizeToE164(bd, "1724708654"))
        assertEquals("+966508116463", InternationalSupport.normalizeToE164(sa, "0508116463"))
        assertEquals("+966508116463", InternationalSupport.normalizeToE164(sa, "508116463"))
        assertNull(InternationalSupport.normalizeToE164(sa, "123"))
    }

    @Test
    fun `sha256 phone hashing produces deterministic 64-char hex`() {
        val h1 = InternationalSupport.sha256Hex("+8801724708654")
        val h2 = InternationalSupport.sha256Hex("+966508116463")
        assertEquals(64, h1.length)
        assertEquals(64, h2.length)
        assertNotEquals(h1, h2)
    }

    @Test
    fun `iso timestamp parser handles Postgres timestamptz strings`() {
        val millis = InternationalSupport.parseIsoTimestampMillis("2026-12-08T16:20:02.123456+00:00")
        assertNotNull(millis)
        val millisZ = InternationalSupport.parseIsoTimestampMillis("2026-12-08T16:20:02Z")
        assertNotNull(millisZ)
        assertNull(InternationalSupport.parseIsoTimestampMillis(""))
    }

    @Test
    fun `localization switches cleanly between English and Bengali`() {
        val en = BivaLocalization.forLanguage(AppLanguage.ENGLISH)
        val bn = BivaLocalization.forLanguage(AppLanguage.BENGALI)
        assertEquals("Home", en.homeTab)
        assertEquals("হোম", bn.homeTab)
        assertEquals("Created by Robin Bro 69", en.createdByFounder)
        assertEquals("Created by Robin Bro 69", bn.createdByFounder)
    }
}
