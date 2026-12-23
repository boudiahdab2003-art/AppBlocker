package com.appblocker

import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleShortcuts
import com.appblocker.data.ScheduleType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one-tap shortcuts write into the same schedules he edits by hand (invariant 139). These pin that
 * neither can take away what he put there: a template tapped during Strict, and a daily limit that
 * already holds more than the app it was made for.
 */
class ScheduleShortcutsTest {

    private val social = "com.example.social"
    private val video = "com.example.video"
    private val game = "com.example.game"

    private val template = Schedule(
        name = "Focus", type = ScheduleType.TIME, startMinutes = 9 * 60, endMinutes = 17 * 60,
        daysMask = 0b0111110, packages = listOf(social, video),
    )

    /** What he made of it: longer days, every day, one more app. */
    private val widened = template.copy(
        id = 7L, startMinutes = 7 * 60, endMinutes = 22 * 60, daysMask = 0b1111111,
        packages = listOf(social, video, game),
    )

    private fun apply(all: List<Schedule>, strict: Boolean) =
        ScheduleShortcuts.fromTemplate(template, all, strictActive = strict)

    @Test
    fun `a template applied for the first time is added`() {
        assertEquals(template.copy(id = 0L), apply(emptyList(), strict = false))
        assertEquals(template.copy(id = 0L), apply(emptyList(), strict = true))
    }

    /** The bug: Apply is not locked during Strict, and it wrote the template's hours over his. */
    @Test
    fun `during Strict a running schedule is never rewritten, the template goes in beside it`() {
        assertEquals(template.copy(id = 0L), apply(listOf(widened), strict = true))
    }

    /** ...and a second tap does not add a second copy of it. */
    @Test
    fun `applying a template that is already there writes nothing`() {
        val beside = template.copy(id = 9L, packages = template.packages.reversed())
        assertNull(apply(listOf(widened, beside), strict = true))
        assertNull(apply(listOf(beside), strict = false))
    }

    @Test
    fun `a schedule that is switched off blocks nothing, so it may be replaced`() {
        val off = widened.copy(enabled = false)
        assertEquals(template.copy(id = 7L), apply(listOf(off), strict = true))
        assertEquals(template.copy(id = 7L), apply(listOf(template.copy(id = 7L, enabled = false)), strict = false))
    }

    @Test
    fun `outside Strict applying puts the template's own hours back`() {
        assertEquals(template.copy(id = 7L), apply(listOf(widened), strict = false))
    }

    /** Converting it would have switched off a block he made, and Strict locks this one as well. */
    @Test
    fun `a schedule of another kind with the same name is left alone`() {
        val wifi = Schedule(id = 3L, name = "Focus", type = ScheduleType.WIFI, wifiSsid = "Uni", packages = listOf(social))
        assertEquals(template.copy(id = 0L), apply(listOf(wifi), strict = false))
        assertEquals(template.copy(id = 0L), apply(listOf(wifi), strict = true))
    }

    // ---- the daily limit ------------------------------------------------------------------------

    private val limitName = "Daily limit · Social"

    private fun limit(all: List<Schedule>, minutes: Int) =
        ScheduleShortcuts.dailyLimit(limitName, social, minutes, all)

    @Test
    fun `a first daily limit holds the one app`() {
        val made = limit(emptyList(), 45)
        assertEquals(ScheduleType.USAGE_LIMIT, made.type)
        assertEquals(45, made.limitMinutes)
        assertEquals(listOf(social), made.packages)
        assertTrue(made.enabled)
        assertEquals(0L, made.id)
    }

    /** The bug: he had put a second app into this limit, and the next suggestion took it out again. */
    @Test
    fun `lowering a limit keeps the apps that were added to it`() {
        val his = Schedule(
            id = 4L, name = limitName, type = ScheduleType.USAGE_LIMIT, limitMinutes = 60,
            packages = listOf(social, video),
        )
        assertEquals(his.copy(limitMinutes = 30), limit(listOf(his), 30))
        // Taken out by hand since, the app it is about goes back in.
        assertEquals(listOf(video, social), limit(listOf(his.copy(packages = listOf(video))), 30).packages)
    }

    @Test
    fun `a limit is never raised, and one that was switched off comes back on`() {
        val his = Schedule(
            id = 4L, name = limitName, type = ScheduleType.USAGE_LIMIT, limitMinutes = 20,
            enabled = false, packages = listOf(social),
        )
        assertEquals(his.copy(enabled = true), limit(listOf(his), 45))
    }

    @Test
    fun `a time schedule with the limit's name is not turned into a limit`() {
        val time = template.copy(id = 5L, name = limitName)
        val made = limit(listOf(time), 45)
        assertEquals(0L, made.id)
        assertEquals(ScheduleType.USAGE_LIMIT, made.type)
    }

    /** Both writers go through the rule, and the template one asks whether Strict is on. */
    @Test
    fun `the shortcuts write what the rule says`() {
        fun source(path: String) = listOf(
            File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"),
        ).first { it.isFile }.readText()
        val apply = source("ui/HomeViewModel.kt").substringAfter("fun applyTemplate(")
        assertTrue("ScheduleShortcuts.fromTemplate(" in apply)
        assertTrue("strictActive = StrictSessions.remainingMs(" in apply)
        assertTrue("dao.upsert(it)" in apply && "upsert(\n" !in apply.replace("\r\n", "\n"))
        assertTrue("dao.upsert(ScheduleShortcuts.dailyLimit(" in source("data/QuickActions.kt"))
    }
}
