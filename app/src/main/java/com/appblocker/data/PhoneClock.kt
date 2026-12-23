package com.appblocker.data

import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import com.appblocker.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * How this phone writes a time of day: "18:00" or "6:00 PM" (invariant 147).
 *
 * The app had three answers. Schedules, templates, Insights and the clean counter said 6:00 PM whatever the
 * phone was set to, the block screen and the suggestions said 18:00, and only Strict Mode and the locks asked.
 * Every time a person reads is written here now, and `PhoneClockTest` fails on one written anywhere else.
 *
 * Reports, logs and the coach's data are read by machines or by me, and keep one fixed form.
 */
data class PhoneClock(
    /** Whether this phone counts to 24. */
    val h24: Boolean,
    /** From [textLocale]. */
    val locale: Locale,
) {
    private val pattern: String get() = if (h24) "HH:mm" else "h:mm a"

    /** Minutes since midnight, which is how a schedule stores a time. 1440 is midnight again. */
    fun ofMinute(minute: Int): String = written(pattern, minute)

    fun window(start: Int, end: Int): String = "${ofMinute(start)} – ${ofMinute(end)}"

    /** A full hour: "18:00", or "6 PM" where the minutes would only ever say 00. */
    fun ofHour(hour: Int): String = written(if (h24) pattern else "h a", hour * 60)

    /** The same under a chart, where five of them share a line: "18" or "6p". */
    fun onAxis(hour: Int): String =
        if (h24) written("HH", hour * 60) else written("ha", hour * 60).lowercase(locale).removeSuffix("m")

    /** The clock time of a moment, for one that needs no date. */
    fun ofMoment(at: Long): String = SimpleDateFormat(pattern, locale).format(Date(at))

    /** A moment with its day, [day] being one of the kinds below. */
    fun withDay(at: Long, day: String): String {
        val best = DateFormat.getBestDateTimePattern(locale, day + if (h24) "Hm" else "hm")
        // Newer phones put a narrow space before AM and PM that not every font has.
        return SimpleDateFormat(best.replace('\u202F', ' '), locale).format(Date(at))
    }

    // In UTC, where every minute exists: on the night the clocks go forward, 02:30 does not.
    private fun written(pattern: String, minute: Int): String =
        SimpleDateFormat(pattern, locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(minute * 60_000L))

    companion object {
        const val DATE = "MMMd"
        const val WEEKDAY_AND_DATE = "EEEMMMd"
        const val FULL_DATE = "EEEEyMMMMd"

        /** Read fresh each time: the switch is in the phone's settings and can move while the app is open. */
        fun of(context: Context): PhoneClock {
            return PhoneClock(h24 = is24h(context, AppLocale.phone(context)), locale = textLocale(context))
        }

        /** What a date or a weekday without a time is written in: also the page's language, not the phone's. */
        fun textLocale(context: Context): Locale =
            textLocale(Words.of(context).get(R.string.text_language), AppLocale.phone(context).country)

        /**
         * The language the app's texts are in, so an English sentence never gets a German month or an Arabic
         * PM. The phone's [region] decides "14 Aug" or "Aug 14". Digits are Western in every language, as in
         * all of the app's Arabic (the note at the top of `values-ar/strings.xml`).
         */
        internal fun textLocale(language: String, region: String): Locale =
            Locale.forLanguageTag(listOf(language, region).filter { it.isNotEmpty() }.joinToString("-") + "-u-nu-latn")

        /**
         * Until someone has touched the phone's 24-hour switch, Android goes by the language, and it takes the
         * one chosen for the app. English chosen on a German phone then said 6:00 PM under a status bar that
         * says 18:00, so the question is asked in the phone's own language.
         */
        private fun is24h(context: Context, phone: Locale): Boolean {
            val asPhone = Configuration(context.resources.configuration).apply { setLocale(phone) }
            return DateFormat.is24HourFormat(context.createConfigurationContext(asPhone))
        }
    }
}
