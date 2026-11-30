// RelativeTime - Compact "now / 3m / 2h / 4d / —" labels for last-contact times.
package com.asylo.nexa.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R

/** A coarse relative time, computed purely so it can be unit-tested. */
sealed interface RelativeTime {
    data object None : RelativeTime
    data object Now : RelativeTime
    data class Minutes(val value: Long) : RelativeTime
    data class Hours(val value: Long) : RelativeTime
    data class Days(val value: Long) : RelativeTime

    companion object {
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR

        /**
         * Under a minute (or a timestamp slightly in the future from clock skew) is [Now];
         * a null timestamp is [None].
         */
        fun of(thenMillis: Long?, nowMillis: Long): RelativeTime {
            if (thenMillis == null || thenMillis <= 0L) return None
            val elapsed = nowMillis - thenMillis
            return when {
                elapsed < MINUTE -> Now
                elapsed < HOUR -> Minutes(elapsed / MINUTE)
                elapsed < DAY -> Hours(elapsed / HOUR)
                else -> Days(elapsed / DAY)
            }
        }
    }
}

/** Compact label: "now", "3m", "2h", "4d" or "—". */
@Composable
fun RelativeTime.label(): String = when (this) {
    RelativeTime.None -> stringResource(R.string.common_time_none)
    RelativeTime.Now -> stringResource(R.string.common_time_now)
    is RelativeTime.Minutes -> stringResource(R.string.common_time_minutes, value)
    is RelativeTime.Hours -> stringResource(R.string.common_time_hours, value)
    is RelativeTime.Days -> stringResource(R.string.common_time_days, value)
}

/** Spoken form for TalkBack: "just now", "3 minutes ago", "no contact yet". */
@Composable
fun RelativeTime.spokenLabel(): String = when (this) {
    RelativeTime.None -> stringResource(R.string.common_time_spoken_none)
    RelativeTime.Now -> stringResource(R.string.common_time_spoken_now)
    is RelativeTime.Minutes -> pluralStringResource(R.plurals.common_time_spoken_minutes, value.toInt(), value)
    is RelativeTime.Hours -> pluralStringResource(R.plurals.common_time_spoken_hours, value.toInt(), value)
    is RelativeTime.Days -> pluralStringResource(R.plurals.common_time_spoken_days, value.toInt(), value)
}
