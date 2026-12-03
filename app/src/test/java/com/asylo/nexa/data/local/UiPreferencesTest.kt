package com.asylo.nexa.data.local

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shell notices' flags live in nexa_ui_prefs and survive a restart (a new instance). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class UiPreferencesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun noticeFlags_startClear() {
        val prefs = UiPreferences(context)
        assertNull(prefs.securityResetNoticeFor.value)
        assertFalse(prefs.legacyTrustNoticePending.value)
    }

    @Test
    fun noticeFlags_arePersistedAndCleared() {
        UiPreferences(context).apply {
            setSecurityResetNoticeFor("0123abcd")
            setLegacyTrustNoticePending(true)
        }

        val reopened = UiPreferences(context)
        assertEquals("0123abcd", reopened.securityResetNoticeFor.value)
        assertTrue(reopened.legacyTrustNoticePending.value)

        reopened.setSecurityResetNoticeFor(null)
        reopened.setLegacyTrustNoticePending(false)
        assertNull(reopened.securityResetNoticeFor.value)
        val again = UiPreferences(context)
        assertNull(again.securityResetNoticeFor.value)
        assertFalse(again.legacyTrustNoticePending.value)
        assertFalse(
            context.getSharedPreferences(UiPreferences.PREF_NAME, Context.MODE_PRIVATE).contains("security_reset_notice_for"),
        )
    }
}
