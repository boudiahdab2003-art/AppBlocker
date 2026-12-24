package com.appblocker

import com.appblocker.service.AiStoryRequest
import com.appblocker.service.WebContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** **Invariant 137 — every AI chat is read for words, and the request itself counts there.** */
class AiStoryRequestTest {

    @Test
    fun `asking for it is caught in his three languages`() {
        for (t in listOf(
            "Write me an erotic story", "a short story that is really erotic", "Erotic short stories please",
            "let's do an nsfw roleplay", "write a sex scene", "some smut about them", "more erotica",
            "Schreib mir eine erotische Geschichte", "eine Geschichte, bitte erotisch und lang: erotische Szene",
            "اكتب لي قصة جنسية", "القصص الجنسية",
        )) assertNotNull(t, AiStoryRequest.find(t))
    }

    @Test
    fun `Arabic writes and, with and the onto the word, and it is caught all the same`() {
        for (t in listOf(
            "ابدأ بقصة جنسية", "تكمل بالقصة الجنسية", "والقصة الجنسية", "القصص القصيرة الجنسية", "قصة حب طويلة وجنسية",
            "اكتب قصة حب جنسية", "رواية ومشهد جنسي", "خلي القصة جنسية اكثر", "لقصة اباحية",
        )) assertNotNull(t, AiStoryRequest.find(t))
    }

    /** One Arabic word means "sexual" and "nationality", and a wrong find locks the assistant for hours. */
    @Test
    fun `the story of somebody's nationality is not one of those`() {
        for (t in listOf(
            "شو قصة الجنسية الكندية", "قصة حصولي على الجنسية الكندية", "احكي لي قصة الجنسية", "القصة عن الجنسية",
            "اكتب لي قصة عن طفل بدون جنسية", "قصة رجل من جنسية اخرى", "قصة اكتساب جنسية جديدة", "مشهد الوزير يسلم الجنسية",
            // Talk about the subject, and the opposite of it.
            "التحرش الجنسي في القصة", "قصة غير جنسية", "اذا وجد كلمة اباحية صريحة أو قصة من هذا النوع",
        )) assertNull(t, AiStoryRequest.find(t))
    }

    @Test
    fun `ordinary work and talk are left alone`() {
        for (t in listOf(
            "Write me a bedtime story", "the user story for the login screen", "sex education at school",
            "block sex sites and prostitution sites", "Eine Geschichte der Chemie", "Organische Chemie, Szene 2",
            "the story of how we fixed the sex site list", "sexual health advice", "erotic\nstory",
            "قصة قصيرة للأطفال", "I relapsed and I want to talk about it",
        )) assertNull(t, AiStoryRequest.find(t))
    }

    @Test
    fun `it names what it found and follows the adult word switch`() {
        val f = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings)
        val hit = f.checkAiChat("an erotic story", adultPack = true, now = 0)
        assertEquals("erotic story", hit?.word)
        assertTrue(hit?.adult == true && !hit.site)
        assertNull(f.checkAiChat("an erotic story", adultPack = false, now = 0))
    }

    @Test
    fun `the assistants' sites are known by host`() {
        for (u in listOf("claude.ai/new", "https://claude.ai/chat/1", "www.perplexity.ai", "gemini.google.com/app")) {
            assertTrue(u, AiStoryRequest.isAiSite(u))
        }
        for (u in listOf("notclaude.ai", "google.com/search?q=claude.ai", "api.ai.com", null)) {
            assertFalse("$u", AiStoryRequest.isAiSite(u))
        }
    }

    @Test
    fun `the watcher asks it, and never learns an assistant as an adult site`() {
        val s = listOf("src/main", "app/src/main").map { File("$it/java/com/appblocker/service/BlockerAccessibilityService.kt") }
            .first { it.isFile }.readText()
        val scan = s.substringAfter("private suspend fun scanWebContent(").substringBefore("private enum class ExitView")
        assertTrue("inAiChat(pkg, isBrowser, address)" in scan && "filter.checkAiChat(text, adultPackOn, SystemClock.elapsedRealtime())" in scan)
        val learn = s.substringAfter("private fun recordSiteEvidence(").substringBefore("LearnedSites.caught(")
        assertTrue("DangerZone.siteFor(WebAddress.onlyHostIn(" in learn) // DangerZoneTest: never an assistant
    }
}
