package com.lm.ll.nerdcontrol.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * How old the on-screen numbers are.
 *
 * Both panels serve *cached* usage figures — the ctrl panel can return the exact
 * same `bw` bytes for minutes on end, and KiwiVM only refreshes `data_counter`
 * on its own schedule — so a percentage without an age invites the reader to
 * assume it is live. The age line is what makes that honest.
 *
 * Kept as a pure function over a millisecond delta so it can be unit tested
 * without a device clock.
 */
fun formatAge(ageMillis: Long, strings: Strings): String {
    val seconds = (ageMillis / 1000L).coerceAtLeast(0L)
    if (seconds < 5L) return strings.ageJustNow
    val body = when {
        seconds < 60L -> "${seconds}${strings.ageSeconds}"
        seconds < 3600L -> "${seconds / 60L}${strings.ageMinutes}"
        seconds < 86_400L -> "${seconds / 3600L}${strings.ageHours}"
        else -> "${seconds / 86_400L}${strings.ageDays}"
    }
    return strings.ageAgo.format(body)
}

/**
 * A clock that ticks every [periodMs] so an age line keeps counting up while the
 * user stares at the screen, instead of freezing at whatever it read when the
 * data arrived.
 */
@Composable
fun rememberNow(periodMs: Long = 15_000L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}
