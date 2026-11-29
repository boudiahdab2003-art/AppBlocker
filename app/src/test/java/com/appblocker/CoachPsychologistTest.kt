package com.appblocker

import com.appblocker.data.AiCoach
import com.appblocker.data.ChatMode
import com.appblocker.data.ChatMsg
import com.appblocker.ui.plainNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 124 — "What to tell my psychologist" (29 Nov 2026).** His words: "Add an option to the ai
 * coach to tell me what should i say to my psychologist about this week".
 */
class CoachPsychologistTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .first { it.isFile }.readText()

    @Test
    fun `the note is his, honest, kind and built only from what the coach already sees`() {
        val p = AiCoach.PSYCHOLOGIST_MODE
        assertTrue("written in his voice", "FIRST PERSON" in p)
        assertTrue("nothing made up", "Never invent an event" in p)
        assertTrue("This week in short" in p && "What was hard" in p && "What I'd like to work on" in p)
        assertTrue("without shame" in p)
        // Seen on the emulator, 29 Nov: headings without a colon drew as plain lines.
        assertTrue("ENDING WITH A COLON" in p)
        assertTrue("the journal stays private", "The journal is private and you never see it" in p)
        assertTrue("no explicit content", "Never mention or hint at explicit content" in p)
        assertTrue("Write it in German" in p)
    }

    @Test
    fun `the mode is sent, and only an ordinary reply may change goals, profile or advice`() {
        val coach = src("data/AiCoach.kt")
        assertTrue("if (mode == ChatMode.PSYCHOLOGIST) {\n" in coach.replace("\r\n", "\n"))
        assertTrue("appendLine(PSYCHOLOGIST_MODE)" in coach)
        assertTrue("if (mode == ChatMode.NORMAL) {" in coach)
        assertFalse("if (mode != ChatMode.URGE) {" in coach)
        assertEquals(setOf("NORMAL", "URGE", "PSYCHOLOGIST"), ChatMode.entries.map { it.name }.toSet())
    }

    @Test
    fun `one tap asks, a retry asks the same way, and the note can leave the chat`() {
        val vm = src("ui/CoachChatViewModel.kt")
        assertTrue("send(words.get(R.string.coach_psych_message), ChatMode.PSYCHOLOGIST, kind = ChatMsg.KIND_PSYCH)" in vm)
        assertTrue("ChatMsg.KIND_PSYCH -> ChatMode.PSYCHOLOGIST" in vm)
        assertTrue("kind = if (mode == ChatMode.PSYCHOLOGIST) ChatMsg.KIND_PSYCH else null" in vm)
        val screen = src("ui/CoachChatScreen.kt")
        assertTrue("PsychButton(onTap = { vm.psychologistNote() })" in screen)
        assertTrue("msg.role == \"model\" && msg.kind == ChatMsg.KIND_PSYCH" in screen)
        assertEquals("psych", ChatMsg.KIND_PSYCH)
    }

    @Test
    fun `a shared note carries no markdown`() {
        assertEquals("This week I slept better.", plainNote("  This week I **slept better**.  "))
    }
}
