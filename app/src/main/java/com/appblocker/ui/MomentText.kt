package com.appblocker.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.appblocker.data.PhoneClock
import com.appblocker.data.SmartSuggestions
import java.util.Calendar
import java.util.Locale

/** How the phone writes times, asked again whenever the app comes back to the front. */
@Composable
internal fun rememberPhoneClock(): PhoneClock {
    val context = LocalContext.current
    val tick = resumeTick()
    return remember(context, tick) { PhoneClock.of(context) }
}

/** The language a date on this page is written in. */
@Composable
internal fun rememberTextLocale(): Locale {
    val context = LocalContext.current
    return remember(context) { PhoneClock.textLocale(context) }
}

/**
 * When something ends, as this phone writes it: the clock time alone if that is today, and with the
 * weekday and date if it is not. "Strict until 22:15" on a session that runs until Friday was true
 * of the clock and wrong about the day.
 */
internal fun momentText(context: Context, at: Long, now: Long = System.currentTimeMillis()): String =
    PhoneClock.of(context).let {
        if (sameDay(at, now)) it.ofMoment(at) else it.withDay(at, PhoneClock.WEEKDAY_AND_DATE)
    }

/**
 * The same for a moment that is always within a day of now: past midnight it needs no date, because
 * "until 6:00" said at eleven in the evening can only mean one six o'clock.
 */
internal fun soonText(context: Context, at: Long, now: Long = System.currentTimeMillis()): String =
    if (at - now in 0..DAY_MS) PhoneClock.of(context).ofMoment(at)
    else momentText(context, at, now)

/** When a lock "until morning" ends. */
internal fun PhoneClock.morning(): String = ofMinute(SmartSuggestions.MORNING_HOUR * 60)

internal fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

private const val DAY_MS = 24 * 60 * 60_000L
