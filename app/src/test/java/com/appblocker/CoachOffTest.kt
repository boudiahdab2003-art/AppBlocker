package com.appblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The coach's switch (invariant 148), as far as the source shows it: one gate that every request has to
 * pass, and no screen that offers a coach who is not there. What it does on a phone is `CoachSwitchTest`
 * (androidTest).
 */
class CoachOffTest {

    private fun src(path: String) = File("src/main/java/com/appblocker/$path").readText().replace("\r\n", "\n")

    private fun String.body(from: String, to: String): String {
        val at = indexOf(from)
        assertTrue("\"$from\" is gone; look at this test again", at >= 0)
        return substring(at, indexOf(to, at + from.length))
    }

    /** Asked before the connection is made, and again before an answer that took a minute is used. */
    @Test
    fun `nothing leaves for Google past the switch`() {
        val coach = src("data/AiCoach.kt")
        assertEquals("one way out", 1, Regex("openConnection\\(").findAll(coach).count())
        val post = coach.body("    private fun post(", "\n    }\n")
        val gate = "if (!allowed(ctx)) throw CoachOffException()"
        assertEquals(2, Regex(Regex.escape(gate)).findAll(post).count())
        assertTrue("before anything is sent", post.indexOf(gate) < post.indexOf("openConnection("))
        val again = post.lastIndexOf(gate)
        assertTrue("after the answer is in", again > post.indexOf("conn.inputStream"))
        assertTrue("before it is used", again < post.indexOf("extractText(response)"))
        assertTrue("fun allowed(ctx: Context): Boolean = SettingsStore.coachOn(ctx)" in coach)
        assertTrue("the callers ask too", "fun coachAvailable(ctx: Context) = allowed(ctx) && " in coach)
    }

    /** An existing install keeps its coach; a new one has none until its page in the set-up is answered. */
    @Test
    fun `without an answer it goes by the set-up`() {
        val store = src("data/SettingsStore.kt")
        assertTrue("prefs(context).getBoolean(KEY_COACH_ON, setupSeen(context))" in store)
        assertEquals("one place writes that flag, and it keeps the coach's answer", 1,
            Regex("putBoolean\\(\"setup_seen\"").findAll(store).count())
        assertTrue(".putBoolean(KEY_COACH_ON, coachOn(context))" in store.body("private fun markSetup(", ".apply()"))
        val setup = src("ui/OnboardingScreen.kt")
        assertTrue("SettingsStore.setCoachOn(context, on)" in setup.body("CoachStep(onAnswer = { on ->", "})"))
        val page = setup.body("private fun CoachStep(", "\n}\n")
        assertTrue("onAnswer(true)" in page && "onAnswer(false)" in page)
        assertTrue("what it is told stands on the page that asks", "R.string.disclosure_coach_body" in page)
    }

    /** Every place that shows it. The block screen's button is asked for on every cover, not with the look. */
    @Test
    fun `no screen offers a coach that is switched off`() {
        val insights = src("ui/InsightsScreen.kt")
        assertTrue("if (coachOn) {" in insights.body("// AI Coach: Gemini's daily read", "CoachCard("))
        assertTrue("onOpenCoach.takeIf { coachOn }" in insights)
        val suggestions = src("ui/SuggestionsCard.kt")
        assertTrue("if (coachOn && cached != null && fresh)" in suggestions)
        assertTrue("if (coachOn && !fresh" in suggestions)
        assertTrue("button = if (coachOn)" in suggestions)
        assertTrue("if (AiCoach.allowed(context)) Overlay.CoachChat(it)" in src("ui/AppRoot.kt"))
        for (file in listOf("ui/AccountScreen.kt", "ui/AccessibilityDisclosureScreen.kt", "ui/CleanCounterScreen.kt")) {
            assertTrue(file, "if (coachOn())" in src(file))
        }

        val cover = src("service/BlockOverlay.kt")
        val asks = "BlockScreenRenderer.showCoach(v, AiCoach.allowed(context))"
        assertTrue(asks in cover)
        assertTrue("not inside the part that is skipped when the look is unchanged",
            "\n        $asks\n" in cover && cover.indexOf(asks) > cover.indexOf("styledArrangement = arrangement"))
        assertTrue(asks in src("ui/BlockThemePickerScreen.kt"))
        val shown = Regex("R\\.id\\.overlay_coach").findAll(src("service/BlockScreenRenderer.kt")).count()
        assertEquals("its colours, and whether it shows", 2, shown)
    }

    /** The app signs its own lines while the coach is off. That finds them by the coach's exact name. */
    @Test
    fun `the coach's lines are found by its signature in both languages`() {
        val signed = listOf("values", "values-ar").map { dir ->
            val file = EnglishStrings.resourceFile(dir)
            val coach = EnglishStrings.read(file).first.getValue("quote_by_coach")
            EnglishStrings.readArrays(file).getValue("quote_authors").mapIndexedNotNull { i, a -> i.takeIf { a == coach } }
        }
        assertTrue("they are a good part of the list", signed[0].size > 20)
        assertEquals("the same lines in both languages", signed[0], signed[1])
        assertTrue("if (a == coach) signs else a" in src("data/Quotes.kt"))
    }
}
