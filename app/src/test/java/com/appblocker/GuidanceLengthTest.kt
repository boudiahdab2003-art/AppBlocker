package com.appblocker

import com.appblocker.data.DeviceVendor
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **A ceiling on the words the app shows.** First only for someone whose blocking has stopped, since
 * 24 Dec 2026 for every page: `noTextOutgrowsAFewSentences` and `the guides stay short`.
 *
 * 30 Aug 2026: the way to the accessibility switch had too much text on it. The owner said so, and
 * it had happened one honest paragraph at a time — each explanation was added for a real reason,
 * and nobody ever added up the total. The repair screen reached ~460 words with roughly 200 of them
 * **above** the button that fixes the problem, and three blocks were being shown twice across
 * two screens.
 *
 * Layout is what fixed it: the steps and the button now come first, and the explanations sit behind
 * [com.appblocker.ui.ExpandableNote] headings. But layout is not what *keeps* it fixed — the next
 * paragraph will look just as justified as the last thirty did. So this is the mechanical half:
 * a budget, per string, that fails the build rather than a note asking people to be brief.
 *
 * ⚠️ **When this fails, shortening the text is the fix.** Raising a ceiling is the same mistake as
 * widening a `CodeShapeTest` check — see its class KDoc. If a longer explanation is genuinely
 * needed, it belongs in an expandable body with a short heading, which is what the whole pass was
 * about; the ceiling is on what someone must *read past*, not on what the app is allowed to know.
 */
class GuidanceLengthTest {

    private fun words(s: String) = s.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    /**
     * The prose someone meets on the way to the accessibility switch.
     *
     * Ceilings are set just above what each string says today, so the check is a ratchet: it
     * accepts the current wording and refuses growth. The numbers are not sacred, the direction is.
     */
    private val ceilings = mapOf(
        // The repair screen, in the order he meets it. The steps and the button are exempt by
        // construction — they are the short ones, and they are what he came for.
        "repair_what_body_1" to 28,
        "repair_what_body_2" to 22,
        "repair_why_body" to 24,
        "repair_held_body" to 25,
        "repair_floating_body" to 27,
        "repair_record_first" to 12,
        // Setup, where the pictures are the instruction and the words are the caption. The tighter
        // ceiling here is deliberate: SetupStepVisibilityTest requires the first screenshot to be
        // fully visible without scrolling, so every word above it costs the thing that works.
        "onboarding_leaves_app" to 24,
        "restricted_body" to 28,
        "restricted_android15" to 20,
        // Permissions, all now behind headings but still read on the way past.
        "permissions_alert_body" to 18,
        "permissions_clone_note" to 18,
    )

    @Test
    fun `no guidance paragraph outgrows its budget`() {
        val over = ceilings.mapNotNull { (key, max) ->
            val text = EnglishStrings.stringKeys.takeIf { key in it }
                ?.let { EnglishStrings.read(EnglishStrings.resourceFile("values")).first[key] }
                ?: error("R.string.$key is in the budget but not in values/strings.xml")
            val n = words(text)
            if (n > max) "$key: $n words (max $max)" else null
        }
        assertTrue(
            "Guidance text has grown past its budget:\n  ${over.joinToString("\n  ")}\n" +
                "Shorten it, or move it into an ExpandableNote body behind a short heading. " +
                "Do not raise the ceiling — see this class's KDoc.",
            over.isEmpty(),
        )
    }

    /**
     * **Every other text, in one rule.** A page is read while doing something else: what a setting does, how long
     * a wait is, what gets locked. Why it is so, and what it used to be, belongs in the invariants. The texts that
     * may be longer say what is read, stored or sent before somebody agrees to it, spell out a wait, or are the
     * calm card for an urge. They stay complete; they do not get longer either.
     */
    @Test
    fun noTextOutgrowsAFewSentences() {
        val mayBeLonger = mapOf(
            "accessibility_description" to 61,
            "profile_report_privacy" to 58,
            "report_consent_body" to 54,
            "disclosure_coach_body" to 46,
            "disclosure_noaccount_body" to 39,
            "account_no_account_body" to 32,
            "gate_uninstall_detail" to 29,
            "coach_urge_card" to 42,
        )
        val (strings, plurals) = EnglishStrings.read(EnglishStrings.resourceFile("values"))
        val texts = strings.toList() + plurals.flatMap { (key, forms) -> forms.values.map { key to it } }
        assertTrue("read almost nothing, so the check is empty", texts.size > 800)
        val over = texts.mapNotNull { (key, text) ->
            val n = words(text.replace("\\n", " "))
            val max = mayBeLonger[key] ?: 28
            if (n > max) "$key: $n words (max $max)" else null
        }
        assertTrue("Too much text on a page. Shorten it:\n  ${over.joinToString("\n  ")}", over.isEmpty())
    }

    /** The guides are English and typed into their screens, so they are counted there: comments left out. */
    @Test
    fun `the guides stay short`() {
        val ui = listOf("src/main/java/com/appblocker/ui", "app/src/main/java/com/appblocker/ui")
            .map(::File).first { it.isDirectory }
        val literal = Regex(""""((?:[^"\\]|\\.)*)"""")
        for ((name, max) in mapOf(
            "InstructionsScreen.kt" to 1_250,
            "Scenarios.kt" to 1_100,
            "DiagnosticsScreen.kt" to 1_450,
        )) {
            val code = File(ui, name).readText()
                .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
                .lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
            val n = literal.findAll(code).sumOf { words(it.groupValues[1]) }
            assertTrue("$name: counted only $n words, so the check is empty", n > 500)
            assertTrue("$name has $n words (max $max). Shorten it, do not raise the number.", n <= max)
        }
    }

    /**
     * The brand advice is hardcoded Kotlin rather than a resource, so it escapes the check above —
     * and it is the text most likely to grow, because every phone quirk anyone discovers wants to
     * be written down somewhere and this is the somewhere.
     *
     * It is also the text with the strongest reason to be short: he has **already** set Auto-start,
     * Battery ▸ No restrictions and the Recents lock on both his devices. Walking him through them
     * again is the clearest possible sign that a screen is not reading his situation.
     */
    @Test
    fun `the brand advice stays short`() {
        for (advice in DeviceVendor.allAdvice()) {
            assertTrue(
                "${advice.brand} extraTips is ${words(advice.extraTips)} words (max 32).",
                words(advice.extraTips) <= 32,
            )
            assertTrue(
                "${advice.brand} keepAliveDesc is ${words(advice.keepAliveDesc)} words (max 32).",
                words(advice.keepAliveDesc) <= 32,
            )
            advice.spacesWarning?.let {
                assertTrue(
                    "${advice.brand} spacesWarning is ${words(it)} words (max 36).",
                    words(it) <= 36,
                )
            }
        }
    }
}
