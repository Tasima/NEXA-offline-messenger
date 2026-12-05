package com.asylo.nexa.feature.about

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric: the licence texts shipped in res/raw and the list that points to them. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class OpenSourceLicensesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun raw(text: LicenceText): String =
        context.resources.openRawResource(text.raw).bufferedReader().use { it.readText() }.replace("\r\n", "\n")

    @Test
    fun every_licence_text_is_complete() {
        val apache = raw(LicenceText.Apache2)
        assertTrue(apache.contains("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"))
        assertTrue(apache.contains("END OF TERMS AND CONDITIONS"))
        val mpl = raw(LicenceText.Mpl2)
        assertTrue(mpl.contains("Mozilla Public License Version 2.0"))
        assertTrue(mpl.contains("Exhibit B - \"Incompatible With Secondary Licenses\" Notice"))
        val lgpl = raw(LicenceText.Lgpl21)
        assertTrue(lgpl.contains("GNU LESSER GENERAL PUBLIC LICENSE"))
        assertTrue(lgpl.contains("Version 2.1, February 1999"))
        assertTrue(lgpl.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test
    fun isc_text_carries_the_libsodium_copyright_notice_and_the_permission_notice() {
        val isc = raw(LicenceText.IscLibsodium)
        assertTrue(isc.contains("libsodium 1.0.20:\nCopyright (c) 2013-2024\nFrank Denis <j at pureftpd dot org>"))
        assertFalse(isc.contains("1.0.17"))
        assertTrue(isc.contains("provided that the above\ncopyright notice and this permission notice appear in all copies."))
    }

    @Test
    fun every_copyright_notice_shown_in_the_list_is_in_the_text_it_opens() {
        OpenSourceLicenses.filter { it.copyright != null && it.licence != R.string.licenses_isc }.forEach { entry ->
            val notice = context.getString(entry.copyright!!)
            assertTrue(notice, entry.texts.isNotEmpty())
            assertTrue(notice, raw(entry.texts.first()).contains(notice))
        }
    }

    @Test
    fun only_play_services_has_no_text_in_the_app() {
        val withoutText = OpenSourceLicenses.filter { it.texts.isEmpty() }.map { context.getString(it.name) }
        assertEquals(listOf("Google Play services: Nearby Connections"), withoutText)
        OpenSourceLicenses.filter { it.licence == R.string.licenses_apache2 }
            .forEach { assertEquals(context.getString(it.name), listOf(LicenceText.Apache2), it.texts) }
    }

    @Test
    fun libsodium_comes_through_lazysodium_and_jna_and_no_text_is_the_gpl() {
        val names = OpenSourceLicenses.map { context.getString(it.name) }
        assertTrue(names.containsAll(listOf("libsodium", "Lazysodium for Android", "Java Native Access (JNA)")))
        assertFalse(names.contains("libsodium-jni"))
        assertEquals(listOf(LicenceText.Mpl2), OpenSourceLicenses.single { it.name == R.string.licenses_lazysodium_name }.texts)
        LicenceText.entries.forEach { assertFalse(it.name, raw(it).contains("GNU GENERAL PUBLIC LICENSE\n")) }
    }

    @Test
    fun paragraphs_reflow_wrapped_lines_and_drop_rule_lines() {
        val text = "Title\r\n=====\r\n\r\n  1. First line\r\n     wraps here.\r\n\r\n\r\n----\r\nEnd\r\n"
        assertEquals(listOf("Title", "1. First line wraps here.", "End"), licenceParagraphs(text))
    }

    @Test
    fun the_apache_text_reads_as_paragraphs() {
        val paragraphs = context.readLicenceParagraphs(LicenceText.Apache2)
        assertEquals("Apache License 2.0", paragraphs.first())
        assertTrue(paragraphs.contains("Apache License Version 2.0, January 2004 http://www.apache.org/licenses/"))
        assertTrue(paragraphs.contains("END OF TERMS AND CONDITIONS"))
    }
}
