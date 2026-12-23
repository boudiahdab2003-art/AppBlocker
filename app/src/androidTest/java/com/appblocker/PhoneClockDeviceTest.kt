package com.appblocker

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.text.format.DateFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.AppLocale
import com.appblocker.data.PhoneClock
import com.appblocker.ui.dateLabel
import com.appblocker.ui.dayTitle
import com.appblocker.ui.localeNarrowWeekdays
import com.appblocker.ui.weekdayLabel
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Invariant 147 against a real phone: what its 24-hour switch says, and what its own language data makes of a
 * time. The pure half is in `PhoneClockTest`.
 */
@RunWith(AndroidJUnit4::class)
class PhoneClockDeviceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private val evening = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 23, 18, 5) }.timeInMillis

    /** The same text as Android's own clock, whichever way the switch stands. */
    @Test
    fun theAppWritesATimeAsThePhoneDoes() {
        assumeTrue("written for an English phone", AppLocale.phone(context).language == "en")
        for ((switch, expected) in listOf("24" to "18:05", "12" to "6:05 PM")) PhoneSettings.withHours(switch) {
            val clock = PhoneClock.of(context)
            assertEquals(switch == "24", clock.h24)
            assertEquals(expected, clock.ofMoment(evening))
            assertEquals(expected, clock.ofMinute(18 * 60 + 5))
            val phone = DateFormat.getTimeFormat(context).format(Date(evening)).replace('\u202F', ' ')
            assertEquals(phone, clock.ofMoment(evening))
        }
    }

    /**
     * The switch untouched, and a language that counts to 24 picked for the app alone. Android then answers
     * for the app, not for the phone, and the app has to ask on behalf of the phone.
     */
    @Test
    fun aLanguagePickedForTheAppDoesNotChangeTheClock() {
        assumeTrue("an app has had a language of its own since Android 13", Build.VERSION.SDK_INT >= 33)
        assumeTrue("written for a phone that counts to 12", AppLocale.phone(context) == Locale.US)
        val languages = context.getSystemService(LocaleManager::class.java)
        PhoneSettings.withHours(null) {
            assertFalse(PhoneClock.of(context).h24)
            try {
                languages.applicationLocales = LocaleList.forLanguageTags("de-DE")
                PhoneSettings.await("the app to be told it is German") { DateFormat.is24HourFormat(context) }
                assertEquals("the phone itself still speaks English", Locale.US, AppLocale.phone(context))
                assertFalse("the clock at the top of the screen still says PM", PhoneClock.of(context).h24)
            } finally {
                languages.applicationLocales = LocaleList.getEmptyLocaleList()
                PhoneSettings.await("the app to follow the phone again") { !DateFormat.is24HourFormat(context) }
            }
        }
    }

    /** Android has its own language data, and an Arabic phone's own digits are not the app's. */
    @Test
    fun arabicKeepsTheAppsDigits() {
        for (region in listOf("", "DE", "EG", "SA")) {
            val locale = PhoneClock.textLocale("ar", region)
            assertEquals(region, "10:05 م", PhoneClock(false, locale).ofMinute(22 * 60 + 5))
            assertEquals(region, "22:05", PhoneClock(true, locale).ofMinute(22 * 60 + 5))
            for (day in days) for (h24 in listOf(true, false)) {
                val text = PhoneClock(h24, locale).withDay(evening, day)
                assertTrue("$region: $text", (if (h24) "18:05" else "6:05 م") in text)
                assertTrue("$region: $text", "23" in text)
                assertFalse("$region: $text", text.any { it in '٠'..'٩' })
            }
        }
    }

    /** The same for a number inside a sentence, which Android writes in the sentence's own digits if it is let. */
    @Test
    fun aNumberInAnArabicSentenceKeepsThemToo() {
        for (tag in listOf("ar", "ar-EG")) {
            val arabic = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val res = context.createConfigurationContext(arabic).resources
            assertEquals(tag, "متبقٍ 5 ي", res.getString(R.string.locks_left_days, 5))
            assertEquals(tag, "12 تطبيقًا", res.getQuantityString(R.plurals.sched_apps_count, 12, 12))
        }
    }

    /** The dates that come without a time: the journal, the days under the chart, the days of a schedule. */
    @Test
    fun aDateAloneIsInThePagesLanguage() {
        for ((language, day, order) in listOf(
            Triple("en", "Thursday", listOf("10", "April", "2025")),
            Triple("ar", "الخميس", listOf("10", "2025")),
        )) for (region in listOf("US", "DE", "EG")) {
            val locale = PhoneClock.textLocale(language, region)
            val title = dayTitle(2025_100, locale)
            assertTrue(title, title.startsWith(day))
            assertEquals(title, order, order.filter { it in title })
            for (ago in 0..6) {
                assertEquals("one letter fits under a bar", 1, weekdayLabel(ago, short = false, locale).length)
                assertFalse(dateLabel(ago, locale), dateLabel(ago, locale).any { it in '٠'..'٩' })
            }
            assertEquals(7, localeNarrowWeekdays(locale).count { it.length == 1 })
        }
        assertTrue(Regex("[A-Z][a-z]{2} \\d+").matches(dateLabel(0, PhoneClock.textLocale("en", "US"))))
        assertTrue(Regex("\\d+ [A-Z][a-z]{2,3}").matches(dateLabel(0, PhoneClock.textLocale("en", "DE"))))
    }

    /** The day, and the time in the phone's form, for every region an English app can be read in. */
    @Test
    fun aMomentWithItsDay() {
        for (region in listOf("", "US", "GB", "DE", "IN")) for (day in days) for (h24 in listOf(true, false)) {
            val text = PhoneClock(h24, PhoneClock.textLocale("en", region)).withDay(evening, day)
            assertTrue("$region: $text", text.contains(if (h24) "18:05" else "6:05 PM", ignoreCase = true))
            assertTrue("$region: $text", "23" in text && "Dec" in text)
            assertEquals("$region: $text", day != PhoneClock.DATE, "Wed" in text)
            assertEquals("$region: $text", day == PhoneClock.FULL_DATE, "2026" in text)
            assertFalse("$region: a space not every font has", '\u202F' in text)
        }
    }

    private val days = listOf(PhoneClock.DATE, PhoneClock.WEEKDAY_AND_DATE, PhoneClock.FULL_DATE)
}
