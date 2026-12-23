package com.appblocker.ui

import android.content.Context
import android.text.format.DateUtils
import java.util.Calendar

/**
 * When something ends, as this phone writes it: the clock time alone if that is today, and with the
 * weekday and date if it is not. "Strict until 22:15" on a session that runs until Friday was true
 * of the clock and wrong about the day.
 */
internal fun momentText(context: Context, at: Long, now: Long = System.currentTimeMillis()): String =
    DateUtils.formatDateTime(
        context, at,
        if (sameDay(at, now)) DateUtils.FORMAT_SHOW_TIME
        else DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY,
    )

/**
 * The same for a moment that is always within a day of now: past midnight it needs no date, because
 * "until 6:00" said at eleven in the evening can only mean one six o'clock.
 */
internal fun soonText(context: Context, at: Long, now: Long = System.currentTimeMillis()): String =
    if (at - now in 0..DAY_MS) DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_TIME)
    else momentText(context, at, now)

internal fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

private const val DAY_MS = 24 * 60 * 60_000L
