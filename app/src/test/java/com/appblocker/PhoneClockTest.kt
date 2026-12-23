package com.appblocker

import com.appblocker.data.AiCoach
import com.appblocker.data.PhoneClock
import com.appblocker.ui.hourSpan
import com.appblocker.ui.morning
import java.io.File
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **Invariant 147: a time of day is written the way the phone writes it, in one place.** What the phone's
 * switch says is asked on a real one, in `PhoneClockDeviceTest`.
 */
class PhoneClockTest {

    private val zone = TimeZone.getDefault()
    private val language = Locale.getDefault()

    @After fun restore() {
        TimeZone.setDefault(zone)
        Locale.setDefault(language)
    }

    private val us = PhoneClock.textLocale("en", "US")
    private val full = PhoneClock(h24 = true, locale = us)
    private val half = PhoneClock(h24 = false, locale = us)

    @Test
    fun `the same minute, both ways`() {
        for ((minute, on24, on12) in listOf(
            Triple(0, "00:00", "12:00 AM"),
            Triple(5, "00:05", "12:05 AM"),
            Triple(9 * 60, "09:00", "9:00 AM"),
            Triple(12 * 60, "12:00", "12:00 PM"),
            Triple(18 * 60 + 30, "18:30", "6:30 PM"),
            Triple(24 * 60 - 1, "23:59", "11:59 PM"),
            // The end of the day used to come out as 12:00 PM, which is noon.
            Triple(24 * 60, "00:00", "12:00 AM"),
        )) {
            assertEquals(on24, full.ofMinute(minute))
            assertEquals(on12, half.ofMinute(minute))
        }
    }

    @Test
    fun `windows, hours and the axis under the chart`() {
        assertEquals("22:00 – 07:00", full.window(22 * 60, 7 * 60))
        assertEquals("10:00 PM – 7:00 AM", half.window(22 * 60, 7 * 60))
        assertEquals("19:00 – 20:00", hourSpan(full, 19))
        assertEquals("11 PM – 12 AM", hourSpan(half, 23))
        assertEquals(listOf("00", "06", "12", "18", "23"), listOf(0, 6, 12, 18, 23).map(full::onAxis))
        assertEquals(listOf("12a", "6a", "12p", "6p", "11p"), listOf(0, 6, 12, 18, 23).map(half::onAxis))
        assertEquals("06:00", full.morning())
        assertEquals("6:00 AM", half.morning())
    }

    /** A schedule's minutes are not a moment: they read the same in Berlin, Tokyo and on the night in March. */
    @Test
    fun `where the phone is does not move a schedule`() {
        for (id in listOf("Europe/Berlin", "Asia/Tokyo", "America/Los_Angeles")) {
            TimeZone.setDefault(TimeZone.getTimeZone(id))
            assertEquals(id, "02:30", full.ofMinute(150))
            assertEquals(id, "2:30 AM", half.ofMinute(150))
        }
    }

    @Test
    fun `a moment is written in the phone's own time zone`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        val at = 1_798_040_700_000L // 23 Dec 2026, 15:45 UTC
        assertEquals("16:45", full.ofMoment(at))
        assertEquals("4:45 PM", half.ofMoment(at))
    }

    /** Digits stay 1, 2, 3, as in all of the app's Arabic, and AM/PM are its own letters. */
    @Test
    fun `in Arabic`() {
        for (region in listOf("", "DE", "EG", "SA", "AE")) {
            // A phone whose own digits are the Arabic ones must not bring them in either.
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            val ar = PhoneClock.textLocale("ar", region)
            assertEquals("ar", ar.language)
            assertEquals("22:05", PhoneClock(true, ar).ofMinute(22 * 60 + 5))
            assertEquals("10:05 م", PhoneClock(false, ar).ofMinute(22 * 60 + 5))
            assertEquals("7:00 ص", PhoneClock(false, ar).ofMinute(7 * 60))
            assertEquals("6م", PhoneClock(false, ar).onAxis(18))
        }
    }

    @Test
    fun `the language is the texts', the region the phone's`() {
        assertEquals("en", PhoneClock.textLocale("en", "DE").language)
        assertEquals("DE", PhoneClock.textLocale("en", "DE").country)
        assertEquals("", PhoneClock.textLocale("en", "").country)
        // Whatever a phone calls its region, a time still has to come out.
        assertEquals("18:00", PhoneClock(true, PhoneClock.textLocale("en", "nowhere at all")).ofMinute(18 * 60))
        val en = EnglishStrings.read(EnglishStrings.resourceFile("values")).first
        val ar = EnglishStrings.read(EnglishStrings.resourceFile("values-ar")).first
        assertEquals("en" to "ar", en["text_language"] to ar["text_language"])
    }

    @Test
    fun `the coach is told which one this phone uses`() {
        assertTrue("24-hour" in AiCoach.clockRule(true) && "12-hour" !in AiCoach.clockRule(true))
        assertTrue("12-hour" in AiCoach.clockRule(false) && "24-hour" !in AiCoach.clockRule(false))
        for ((file, times) in listOf("data/AiCoach.kt" to 2, "data/AiSuggestions.kt" to 1)) {
            val text = source(file).readText()
            assertEquals(file, times, Regex("""appendLine\((AiCoach\.)?clockRule\(""").findAll(text).count())
            assertEquals(file, times, "PhoneClock.of(ctx).h24".toRegex(RegexOption.LITERAL).findAll(text).count())
        }
    }

    // ---- nobody else writes one ------------------------------------------------------------------

    /**
     * Three screens asked the phone and seven did not, each by a line that looked right where it stood.
     * What is allowed here is read by a machine or by me, never by the person holding the phone.
     */
    @Test
    fun `no other file writes a time of day`() {
        val machine = mapOf(
            "AiCoach.kt" to "the data the coach is given",
            "AiSuggestions.kt" to "the same, for the suggestions",
            "BugReportSender.kt" to "reports",
            "StoppageHistory.kt" to "the stoppage list inside reports",
            "TimeFormat.kt" to "countdowns, which are lengths and not times",
        )
        val shapes = Regex(
            """[hHkK]{1,2}:mm|%0?\d?d:(%0\d?d|00)|\bFORMAT_SHOW_TIME\b|\bis24HourFormat\b|\bgetTimeFormat\b|\bDateUtils\.format|"[^"]*\b(AM|PM)"""",
        )
        val offenders = tree().filter { it.name != "PhoneClock.kt" && it.name !in machine && it.name != "Changelog.kt" }
            .flatMap { f -> code(f).lines().filter { shapes.containsMatchIn(it) }.map { "${f.name}: ${it.trim()}" } }
        assertEquals("use PhoneClock", emptyList<String>(), offenders)
        // The list above may not outlive its reasons.
        for (name in machine.keys) assertTrue(name, tree().any { it.name == name && shapes.containsMatchIn(code(it)) })
    }

    @Test
    fun `every time picker is the phone's kind`() {
        // From the call to the statement after it, whatever the arguments call in between.
        val pickers = tree().flatMap { f -> Regex("""= rememberTimePickerState\([^{]*\{""").findAll(code(f)).map { it.value } }
        assertEquals(2, pickers.size)
        for (p in pickers) assertTrue(p, Regex("""\.h24,?\s*\)""").containsMatchIn(p))
    }

    /** "Until 6:00" and "00:00 to 23:59" were typed into the sentences themselves. */
    @Test
    fun `no sentence carries a time of its own`() {
        val typed = Regex("""(?<![\d.])[0-9٠-٩]{1,2}:[0-9٠-٩]{2}""")
        for (table in listOf("values", "values-ar")) {
            val (texts, plurals) = EnglishStrings.read(EnglishStrings.resourceFile(table))
            val all = texts + plurals.flatMap { (k, forms) -> forms.map { "$k[${it.key}]" to it.value } }
            assertEquals(table, emptyMap<String, String>(), all.filterValues { typed.containsMatchIn(it) })
            for ((name, slots) in listOf("panic_body" to 1, "sched_same_time" to 2, "wheel_ends" to 1)) {
                for (n in 1..slots) assertTrue("$table/$name", "%$n\$s" in texts.getValue(name))
            }
        }
    }

    // Without comments, which may well show an example.
    private fun code(f: File): String = f.readText().replace("\r\n", "\n")
        .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        .lines().joinToString("\n") { it.replace(Regex("""(^|\s)//.*$"""), "") }

    private fun root(): File =
        listOf(File("src/main/java/com/appblocker"), File("app/src/main/java/com/appblocker")).first { it.isDirectory }

    private fun tree(): List<File> = root().walkTopDown().filter { it.extension == "kt" }.toList()
    private fun source(path: String): File = File(root(), path)
}
