// MessageTime - Local-day bucketing and DateUtils formatting for message times (no java.time on minSdk 24).
package com.asylo.nexa.feature.chat

// TODO(P5-merge): shared with feature/conversations; move to core/ui with MessagingUi.kt (see there).

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import java.util.TimeZone

/** Pure day arithmetic in the device's local time (offset passed in, so tests are zone-free). */
object MessageDays {
    const val DAY_MS = 24 * 60 * 60 * 1000L

    /** Local epoch day of [millis] given the zone offset at that instant. */
    fun localDay(millis: Long, offsetMillis: Int): Long = Math.floorDiv(millis + offsetMillis, DAY_MS)

    /** Offset of the default zone at [millis] (DST-aware). */
    fun defaultOffset(millis: Long): Int = TimeZone.getDefault().getOffset(millis)
}

/** "14:03" in the user's 12/24h preference. */
fun formatClockTime(context: Context, millis: Long): String =
    DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME)

/** Full date and time for Message info ("3 Dec 2026, 14:03"). */
fun formatFullDateTime(context: Context, millis: Long): String =
    DateUtils.formatDateTime(
        context,
        millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME or
            DateUtils.FORMAT_ABBREV_MONTH,
    )

/**
 * Conversation-list timestamp: time today, weekday within the last week, short date this year,
 * numeric date otherwise.
 */
fun formatListTimestamp(context: Context, millis: Long, nowMillis: Long): String {
    val today = MessageDays.localDay(nowMillis, MessageDays.defaultOffset(nowMillis))
    val day = MessageDays.localDay(millis, MessageDays.defaultOffset(millis))
    val flags = when {
        day == today -> DateUtils.FORMAT_SHOW_TIME
        today - day in 1..6 -> DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
        sameYear(millis, nowMillis) -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or
            DateUtils.FORMAT_ABBREV_MONTH
        else -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE
    }
    return DateUtils.formatDateTime(context, millis, flags)
}

private fun sameYear(a: Long, b: Long): Boolean {
    val calendar = java.util.Calendar.getInstance()
    calendar.timeInMillis = a
    val year = calendar.get(java.util.Calendar.YEAR)
    calendar.timeInMillis = b
    return year == calendar.get(java.util.Calendar.YEAR)
}

/** Day header label: "Today", "Yesterday" or a date. */
@Composable
fun dayHeaderLabel(dayMillis: Long, nowMillis: Long): String {
    val today = MessageDays.localDay(nowMillis, MessageDays.defaultOffset(nowMillis))
    val day = MessageDays.localDay(dayMillis, MessageDays.defaultOffset(dayMillis))
    val context = LocalContext.current
    return when (today - day) {
        0L -> stringResource(R.string.chat_today)
        1L -> stringResource(R.string.chat_yesterday)
        else -> remember(dayMillis) {
            DateUtils.formatDateTime(
                context,
                dayMillis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_MONTH,
            )
        }
    }
}
