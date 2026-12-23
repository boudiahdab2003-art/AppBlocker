package com.appblocker

import com.appblocker.service.BugReportSender
import com.appblocker.ui.fmtCountdown
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **Strings the app reads back must not change with the phone's language.**
 *
 * Arabic shipped in v1.141 and the owner has never switched to it, so nothing in this app has ever
 * run under a locale whose digits are not `0123456789`. Two kinds of string care about that:
 *
 *  - **For a person to read** — a countdown, a number in a sentence. Localised digits were held to be
 *    right there, until a page was drawn in Arabic: ٥ stood beside 18:07, because every number that
 *    comes out of Kotlin's `toString()` is Western whatever the phone. So all of them are (invariant 147).
 *  - **For the app to read back** — a dedupe key, a stored hash, anything parsed with `toInt()`.
 *    A localised digit there is a bug that only appears in one language.
 *
 * The lesson is in this repo already, from the localisation release: *`%d` rendering ٠١٢٣*. It was
 * written as a fact about layout strings and never grepped for, and `"%d".format(...)` — Kotlin's
 * shorthand for `String.format` — takes the **default** locale every time.
 *
 * ⚠️ These tests set the JVM default locale. Each one restores it in [restore], because a leaked
 * default would quietly change the meaning of every other test in the suite.
 */
class LocaleSafetyTest {

    private val original: Locale = Locale.getDefault()

    /** An Arabic locale that really does render digits as ٠١٢٣ — plain `ar` does not, so a test
     *  written with it would pass against the bug and prove nothing. */
    private val arabicDigits: Locale = Locale.forLanguageTag("ar-EG-u-nu-arab")

    @After fun restore() = Locale.setDefault(original)

    /** The premise, proved rather than assumed: this locale formats `%d` in Arabic-Indic digits. */
    @Test
    fun `the test locale really does change what a number looks like`() {
        Locale.setDefault(arabicDigits)
        assertEquals(
            "if this reads 2026 the locale is not exercising anything and every other test here " +
                "is worthless",
            "٢٠٢٦",
            "%d".format(2026),
        )
    }

    /**
     * ⚠️ **The weekly report's key, which is parsed back with `toInt()`.** In Arabic-Indic digits
     * that parse throws, so the skipped-weeks count would silently read 0 while the dedupe key
     * changed shape underneath the queue.
     */
    @Test
    fun `the week label stays ascii in every language`() {
        // Both the explicitly-Arabic-numbered locale and plain `ar`, which is what the app's own
        // language setting produces. Asserting the ASCII result under each keeps this honest
        // whichever of them a future JDK or CLDR decides to render in Arabic-Indic digits — the
        // property under test is the formatter's locale, not the platform's default numbering.
        for (locale in listOf(arabicDigits, Locale.forLanguageTag("ar"), Locale.GERMANY)) {
            Locale.setDefault(locale)
            assertEquals(locale.toString(), "2026-W36", BugReportSender.weekLabel(2026, 36))
            assertEquals(locale.toString(), "2026-W05", BugReportSender.weekLabel(2026, 5))
        }
    }

    /** And it still round-trips through the parser the sender uses on it. */
    @Test
    fun `the week label parses back after being built in another language`() {
        Locale.setDefault(arabicDigits)
        val label = BugReportSender.weekLabel(2026, 36)
        val (year, week) = label.split("-W").let { it[0].toInt() to it[1].toInt() }
        assertEquals(2026, year)
        assertEquals(36, week)
    }

    /** On an Arabic phone the Strict countdown read "٦h ١d", the counter "٠٠" and a lock "متبقٍ ٥ ي". */
    @Test
    fun `a page has one kind of digits`() {
        Locale.setDefault(arabicDigits)
        assertEquals("1d 6h", fmtCountdown(30 * 3_600_000L))
        assertEquals("1:05:09", fmtCountdown(3_909_000L))
        assertEquals("04:12", fmtCountdown(252_000L, padMinutes = true))
        assertEquals("4:12", fmtCountdown(252_000L))
        for (table in listOf("values", "values-ar")) {
            val (texts, plurals) = EnglishStrings.read(EnglishStrings.resourceFile(table))
            val all = texts + plurals.flatMap { (k, forms) -> forms.map { "$k[${it.key}]" to it.value } }
            // %d is written in the digits of the sentence's language, %s as Kotlin writes it.
            val localised = Regex("""%(\d+\$)?[\d.,]*[df]""")
            assertEquals("$table: pass numbers as %s", emptyMap<String, String>(), all.filterValues { localised.containsMatchIn(it) })
        }
    }

    /** The call that caused all of these: without a language of its own, a format takes the phone's. */
    @Test
    fun `nothing is formatted in whatever language the phone is in`() {
        val shapes = Regex("""%[\d.,]*[df][^"\n]*"\s*\.format\((?!(java\.util\.)?Locale\.)|String\.format\((?!(java\.util\.)?Locale\.)|Locale\.getDefault\(\)""")
        val root = listOf(File("src/main/java/com/appblocker"), File("app/src/main/java/com/appblocker")).first { it.isDirectory }
        val offenders = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            f.readText().replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").lines()
                .filter { shapes.containsMatchIn(it) }.map { "${f.name}: ${it.trim()}" }
        }.toList()
        // The one place whose job is to know the phone's own language.
        val asked = "AppLocale.kt: return Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()"
        assertEquals("Locale.ROOT for a number, PhoneClock.textLocale for a date", listOf(asked), offenders)
    }

    /**
     * **The PIN hash, and the reason this test exists rather than a change to `PinStore`.**
     *
     * `PinStore.hash` builds a SHA-256 as hex with `"%02x".format(byte)`, which is the same
     * default-locale call as everything above. If `%x` localised its digits the way `%d` does, the
     * stored hash would depend on the phone's language: switch language and the owner is locked
     * out of his own PIN, and "fixing" it afterwards would lock him out again.
     *
     * ⚠️ It does not localise — `java.util.Formatter` applies localised digits to decimal
     * conversions only — and **that is worth a test rather than a memory of the JDK source**. This
     * pins the property `PinStore` depends on without touching `PinStore`, which is the safe way
     * round: a stored hash may not change format under anyone's feet.
     */
    @Test
    fun `hex formatting is not localised, which is what the pin hash rests on`() {
        Locale.setDefault(arabicDigits)
        val hex = byteArrayOf(0x0a, 0x2f, 0xff.toByte()).joinToString("") { "%02x".format(it) }
        assertEquals("0a2fff", hex)
        assertTrue(
            "a hash must be ascii hex whatever the phone's language, or a language change " +
                "locks the owner out of his own PIN",
            hex.all { it in '0'..'9' || it in 'a'..'f' },
        )
    }
}
