package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AppLanguage
import com.example.localization.BivaLocalization
import com.example.localization.InternationalSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read Biva Connect app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Biva Connect", appName)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("ai-studio-android-bivaconn-88dbb3e7-2c62-4e9d-9c9b-78ca8219a946", dbId)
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
    fun `localization switches cleanly between English and Bengali`() {
        val en = BivaLocalization.forLanguage(AppLanguage.ENGLISH)
        val bn = BivaLocalization.forLanguage(AppLanguage.BENGALI)
        assertEquals("Home", en.homeTab)
        assertEquals("হোম", bn.homeTab)
        assertEquals("Created by Robin Bro 69", en.createdByFounder)
        assertEquals("Created by Robin Bro 69", bn.createdByFounder)
    }
}
