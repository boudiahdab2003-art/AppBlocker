package com.appblocker

import com.appblocker.data.AppRule
import com.appblocker.data.BlockMode
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleType
import com.appblocker.service.BlockInputs
import com.appblocker.service.BlockWhy
import com.appblocker.service.decideBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The block/allow decision — what the whole app exists to do, and until now the only core piece
 * with no tests (the timers, time windows and word matcher all have them). These state the rules
 * each layer promises, so a future change to one layer can't quietly move another.
 */
class BlockDecisionTest {

    private val app = "com.example.social"

    private fun inputs(
        pkg: String = app,
        updatePaused: Boolean = false,
        lockoutRemainingMs: Long = 0L,
        lockoutWord: String? = null,
        strict: Boolean = false,
        quickEnforcing: Boolean = true,
        rule: AppRule? = null,
        allowlistMode: Boolean = false,
        isEssential: Boolean = false,
        schedules: List<Schedule> = emptyList(),
        isUnsupportedBrowser: Boolean = false,
        usedMinutes: Int = 0,
        opens: Int = 0,
        conditionMet: Boolean = false,
        dangerZoneRemainingMs: Long = 0L,
        isRealBrowser: Boolean = false,
    ) = BlockInputs(
        pkg = pkg,
        updatePaused = updatePaused,
        lockoutRemainingMs = lockoutRemainingMs,
        lockoutWord = lockoutWord,
        strict = strict,
        dangerZoneRemainingMs = dangerZoneRemainingMs,
        isRealBrowser = isRealBrowser,
        quickEnforcing = quickEnforcing,
        rule = rule,
        allowlistMode = allowlistMode,
        isEssential = { isEssential },
        schedules = schedules,
        isUnsupportedBrowser = isUnsupportedBrowser,
        usedMinutesToday = { usedMinutes },
        opensToday = { opens },
        scheduleConditionMet = { conditionMet },
        scheduleLabel = { "your “Focus” schedule" },
        hourMinuteLabel = { "17:00" },
        // The shipped English resources, not a copy of them — see EnglishStrings.
        words = EnglishStrings,
    )

    private fun rule(
        blocked: Boolean = true,
        mode: BlockMode = BlockMode.HARD,
        limit: Int = -1,
        allowed: Boolean = false,
    ) = AppRule(
        packageName = app, appLabel = "Social", isBlocked = blocked, isAllowed = allowed,
        mode = mode, dailyLimitMinutes = limit,
    )

    private fun schedule(
        type: ScheduleType,
        enabled: Boolean = true,
        packages: List<String> = listOf(app),
        limitMinutes: Int = 0,
        limitCount: Int = 0,
        endMinutes: Int = 1020,
        ssid: String = "",
    ) = Schedule(
        name = "Focus", type = type, enabled = enabled, startMinutes = 540, endMinutes = endMinutes,
        daysMask = 0b1111111, limitMinutes = limitMinutes, limitCount = limitCount,
        wifiSsid = ssid, packages = packages,
    )

    // ---- the after-update pause outranks everything ------------------------------------

    @Test fun updatePauseBlocksNothing() {
        assertNull(decideBlock(inputs(updatePaused = true, strict = true, rule = rule())))
    }

    // ---- danger zone --------------------------------------------------------------------

    @Test fun dangerZoneClosesBrowsers() {
        val hit = decideBlock(inputs(dangerZoneRemainingMs = 47 * 60_000L, isRealBrowser = true, rule = null))
        assertEquals("Danger zone", hit?.title)
        assertEquals(BlockWhy.DANGER, hit?.why)
        // Named honestly, with the countdown - his choice out of three.
        assertTrue(hit!!.message.contains("three"))
        assertTrue(hit.message.contains("47"))
    }

    /**
     * His exact words when asked whether the hour should have an escape hatch: *"just the browsers
     * not the apps not the maps not the bank app"*. That answer is only safe if this holds - it is
     * what makes having NO way out survivable.
     */
    @Test fun dangerZoneTouchesNothingButBrowsers() {
        assertNull(decideBlock(inputs(dangerZoneRemainingMs = 47 * 60_000L, isRealBrowser = false, rule = null)))
        // Including in Allowlist mode, where the essentials rule already protects the phone.
        assertNull(
            decideBlock(
                inputs(
                    dangerZoneRemainingMs = 47 * 60_000L, isRealBrowser = false,
                    allowlistMode = true, isEssential = true, rule = null,
                ),
            ),
        )
    }

    /** Not armed is not blocked - a browser is an ordinary app the rest of the time. */
    @Test fun anUnarmedZoneBlocksNothing() {
        assertNull(decideBlock(inputs(dangerZoneRemainingMs = 0L, isRealBrowser = true, rule = null)))
    }

    /**
     * Ahead of the update pause on purpose. The adult layer deliberately keeps scanning through
     * an update ("an update must not become the easy one"), and this is armed only by that layer -
     * so pausing here would make installing an update the cheapest way out of the hour.
     */
    @Test fun anUpdateIsNotAWayOutOfTheHour() {
        val hit = decideBlock(
            inputs(updatePaused = true, dangerZoneRemainingMs = 47 * 60_000L, isRealBrowser = true),
        )
        assertEquals("Danger zone", hit?.title)
    }

    /** Never "0 minutes" while it is still running. */
    @Test fun dangerZoneMinutesRoundUp() {
        val hit = decideBlock(inputs(dangerZoneRemainingMs = 1_000L, isRealBrowser = true, rule = null))
        assertTrue(hit!!.message.contains("1 minute."))
    }

    // ---- keyword lockout ----------------------------------------------------------------

    @Test fun lockoutWinsOverEveryOtherLayer() {
        val hit = decideBlock(inputs(lockoutRemainingMs = 5 * 60_000L, lockoutWord = "casino", rule = null))
        assertEquals("Locked", hit?.title)
        assertEquals("“casino” was found here. Locked for 5 more min.", hit?.message)
    }

    /** Remaining minutes round UP, so a lockout never reads "0 more min" while it's still on. */
    @Test fun lockoutMinutesRoundUp() {
        val hit = decideBlock(inputs(lockoutRemainingMs = 1_000L, lockoutWord = null))
        assertEquals("A blocked word was found here. Locked for 1 more min.", hit?.message)
    }

    // ---- Strict / Quick Block ------------------------------------------------------------

    @Test fun strictBlocksAChosenApp() {
        val hit = decideBlock(inputs(strict = true, rule = rule(mode = BlockMode.LIMIT, limit = 999)))
        assertEquals("Strict Mode", hit?.title)
    }

    @Test fun hardRuleBlocksWhileQuickBlockIsEnforcing() {
        assertEquals("Blocked", decideBlock(inputs(rule = rule()))?.title)
    }

    @Test fun hardRuleDoesNotBlockWhilePaused() {
        assertNull(decideBlock(inputs(rule = rule(), quickEnforcing = false)))
    }

    @Test fun anUnblockedAppIsNeverBlocked() {
        assertNull(decideBlock(inputs(rule = rule(blocked = false))))
    }

    @Test fun dailyLimitFiresAtTheLimitAndNotBefore() {
        assertNull(decideBlock(inputs(rule = rule(mode = BlockMode.LIMIT, limit = 30), usedMinutes = 29)))
        val hit = decideBlock(inputs(rule = rule(mode = BlockMode.LIMIT, limit = 30), usedMinutes = 30))
        assertEquals("Daily limit reached", hit?.title)
        assertEquals("You've used your 30 min for today.", hit?.message)
    }

    /** A zero-minute limit means "not today at all", and says so rather than "you've used 0 min". */
    @Test fun zeroMinuteLimitReadsAsBlockedForToday() {
        val hit = decideBlock(inputs(rule = rule(mode = BlockMode.LIMIT, limit = 0)))
        assertEquals("This app is blocked for today.", hit?.message)
    }

    // ---- Allowlist mode -------------------------------------------------------------------

    @Test fun allowlistBlocksAnythingNotAllowed() {
        val hit = decideBlock(inputs(allowlistMode = true, rule = null))
        assertEquals("Blocked", hit?.title)
        assertEquals("Only your allowed apps work right now.", hit?.message)
    }

    @Test fun allowlistLetsAnAllowedAppThrough() {
        assertNull(decideBlock(inputs(allowlistMode = true, rule = rule(blocked = false, allowed = true))))
    }

    /** The launcher, dialer and keyboard must survive Allowlist mode or the phone is bricked. */
    @Test fun allowlistNeverBlocksEssentials() {
        assertNull(decideBlock(inputs(allowlistMode = true, isEssential = true)))
    }

    /**
     * "Never" has to mean never — including layers checked before the allowlist branch. A
     * keyword lockout used to win, and lockouts are keyed by the last foreground package, which
     * can be stale; one landing on the launcher covered the home screen.
     */
    @Test fun allowlistEssentialsSurviveAKeywordLockout() {
        assertNull(
            decideBlock(
                inputs(
                    allowlistMode = true, isEssential = true,
                    lockoutRemainingMs = 10 * 60_000L, lockoutWord = "porn",
                )
            )
        )
        // Still locked when it isn't an essential — the guarantee is scoped, not a hole.
        assertEquals(
            "Locked",
            decideBlock(
                inputs(allowlistMode = true, lockoutRemainingMs = 10 * 60_000L)
            )?.title,
        )
    }

    /** Same for schedules, which are checked after the allowlist branch. */
    @Test fun allowlistEssentialsSurviveASchedule() {
        assertNull(
            decideBlock(
                inputs(
                    allowlistMode = true, isEssential = true,
                    schedules = listOf(schedule(ScheduleType.TIME)), conditionMet = true,
                )
            )
        )
    }

    @Test fun allowlistSaysStrictWhenStrictIsRunning() {
        assertEquals("Strict Mode", decideBlock(inputs(allowlistMode = true, strict = true))?.title)
    }

    @Test fun allowlistIsInertWhileNotEnforcing() {
        assertNull(decideBlock(inputs(allowlistMode = true, quickEnforcing = false)))
    }

    /** In Allowlist mode the per-app modes are deliberately ignored. */
    @Test fun allowlistIgnoresPerAppLimits() {
        assertNull(
            decideBlock(
                inputs(
                    allowlistMode = true, isEssential = true,
                    rule = rule(mode = BlockMode.LIMIT, limit = 0),
                )
            )
        )
    }

    // ---- schedules -------------------------------------------------------------------------

    @Test fun timeScheduleBlocksInsideItsWindow() {
        val hit = decideBlock(inputs(schedules = listOf(schedule(ScheduleType.TIME)), conditionMet = true))
        assertEquals("Blocked by schedule", hit?.title)
        assertEquals("your “Focus” schedule is on until 17:00.", hit?.message)
    }

    @Test fun timeScheduleIsQuietOutsideItsWindow() {
        assertNull(decideBlock(inputs(schedules = listOf(schedule(ScheduleType.TIME)), conditionMet = false)))
    }

    @Test fun disabledSchedulesAreIgnored() {
        assertNull(
            decideBlock(
                inputs(schedules = listOf(schedule(ScheduleType.TIME, enabled = false)), conditionMet = true)
            )
        )
    }

    @Test fun schedulesOnlyApplyToTheirOwnApps() {
        assertNull(
            decideBlock(
                inputs(
                    schedules = listOf(schedule(ScheduleType.TIME, packages = listOf("com.other"))),
                    conditionMet = true,
                )
            )
        )
    }

    @Test fun usageLimitScheduleFiresAtItsLimit() {
        val s = listOf(schedule(ScheduleType.USAGE_LIMIT, limitMinutes = 45))
        assertNull(decideBlock(inputs(schedules = s, usedMinutes = 44)))
        assertEquals("Daily limit reached", decideBlock(inputs(schedules = s, usedMinutes = 45))?.title)
    }

    @Test fun launchCountScheduleFiresAtItsLimit() {
        val s = listOf(schedule(ScheduleType.LAUNCH_COUNT, limitCount = 5))
        assertNull(decideBlock(inputs(schedules = s, opens = 4)))
        val hit = decideBlock(inputs(schedules = s, opens = 5))
        assertEquals("Open limit reached", hit?.title)
        assertEquals("Opened 5 times today — the limit set by your “Focus” schedule.", hit?.message)
    }

    @Test fun wifiScheduleNamesTheNetworkWhenItHasOne() {
        val hit = decideBlock(
            inputs(schedules = listOf(schedule(ScheduleType.WIFI, ssid = "Home")), conditionMet = true)
        )
        assertEquals("Blocked on this Wi-Fi", hit?.title)
        assertEquals("This app is blocked on “Home”.", hit?.message)
    }

    @Test fun locationScheduleBlocksAtThePlace() {
        val hit = decideBlock(
            inputs(schedules = listOf(schedule(ScheduleType.LOCATION)), conditionMet = true)
        )
        assertEquals("Blocked at this location", hit?.title)
    }

    /** First match wins, in list order. */
    @Test fun theFirstMatchingScheduleIsTheOneReported() {
        val hit = decideBlock(
            inputs(
                schedules = listOf(
                    schedule(ScheduleType.LAUNCH_COUNT, limitCount = 1),
                    schedule(ScheduleType.TIME),
                ),
                opens = 5, conditionMet = true,
            )
        )
        assertEquals("Open limit reached", hit?.title)
    }

    // ---- unsupported browsers ---------------------------------------------------------------

    /** Invariant 130: no switch, and no "only while something is being filtered" either. A browser
     *  the app cannot read is blocked with every other input at its most permissive. */
    @Test fun anUnfilterableBrowserIsAlwaysBlocked() {
        assertEquals(BlockWhy.BROWSER, decideBlock(inputs(isUnsupportedBrowser = true))?.why)
    }

    /** Nothing in a mode lifts it: not a paused Quick Block, not Allowlist mode with it allowed. */
    @Test fun noModeLiftsTheUnsupportedBrowserBlock() {
        assertEquals(
            BlockWhy.BROWSER,
            decideBlock(inputs(isUnsupportedBrowser = true, quickEnforcing = false))?.why,
        )
        assertEquals(
            BlockWhy.BROWSER,
            decideBlock(
                inputs(
                    isUnsupportedBrowser = true, allowlistMode = true,
                    rule = rule(blocked = false, allowed = true),
                ),
            )?.why,
        )
    }

    @Test fun aFilterableBrowserIsLeftAlone() {
        assertNull(decideBlock(inputs(isUnsupportedBrowser = false)))
    }

    // ---- the ordinary case ------------------------------------------------------------------

    @Test fun anAppWithNoRulesIsNotBlocked() {
        assertNull(decideBlock(inputs()))
    }

    // ---- the reason code that reaches the bug report -----------------------------------------

    /**
     * **Report #5 is why these exist.** "the app blocked claude idk why" arrived with a log saying
     * only that an app rule had fired — so which layer did it, the block list or the
     * unsupported-browser switch, could not be answered, and answering it wrong means fixing the
     * wrong thing. Every decision now carries a stable code into `BlockLog`.
     *
     * Asserted per layer rather than in a loop: the value of a code is that it identifies **which**
     * one, and a loop over "is it non-blank" would pass with every layer reporting the same word.
     */
    @Test fun everyBlockedLayerSaysWhichOneItWas() {
        assertEquals(
            BlockWhy.LOCKOUT,
            decideBlock(inputs(lockoutRemainingMs = 60_000L, lockoutWord = "casino"))?.why,
        )
        assertEquals(BlockWhy.QUICK, decideBlock(inputs(rule = rule()))?.why)
        assertEquals(BlockWhy.STRICT, decideBlock(inputs(strict = true, rule = rule()))?.why)
        assertEquals(
            BlockWhy.LIMIT,
            decideBlock(inputs(rule = rule(mode = BlockMode.LIMIT, limit = 5), usedMinutes = 9))?.why,
        )
        assertEquals(BlockWhy.ALLOWLIST, decideBlock(inputs(allowlistMode = true))?.why)
        assertEquals(
            BlockWhy.SCHED_TIME,
            decideBlock(
                inputs(schedules = listOf(schedule(ScheduleType.TIME)), conditionMet = true),
            )?.why,
        )
        assertEquals(
            BlockWhy.SCHED_USAGE,
            decideBlock(
                inputs(
                    schedules = listOf(schedule(ScheduleType.USAGE_LIMIT, limitMinutes = 30)),
                    usedMinutes = 45,
                ),
            )?.why,
        )
    }

    /**
     * The one that matters most for report #5. If a cover over an ordinary app ever reports
     * `why=browser`, the app decided that app was an unfilterable *browser* — which would point
     * straight at the browser sets rather than at the block list, and is otherwise indisputable
     * only by guessing.
     */
    @Test fun theUnsupportedBrowserBlockIsIdentifiableInAReport() {
        assertEquals(
            BlockWhy.BROWSER,
            decideBlock(
                inputs(isUnsupportedBrowser = true),
            )?.why,
        )
    }

    /** A code that isn't in the vocabulary would reach a report as a word nobody can look up. */
    @Test fun everyCodeIsInTheVocabulary() {
        val reasons = listOfNotNull(
            decideBlock(inputs(lockoutRemainingMs = 1L)),
            decideBlock(inputs(rule = rule())),
            decideBlock(inputs(strict = true, rule = rule())),
            decideBlock(inputs(allowlistMode = true)),
            decideBlock(inputs(isUnsupportedBrowser = true)),
            decideBlock(inputs(schedules = listOf(schedule(ScheduleType.WIFI)), conditionMet = true)),
            decideBlock(
                inputs(schedules = listOf(schedule(ScheduleType.LOCATION)), conditionMet = true),
            ),
            decideBlock(
                inputs(schedules = listOf(schedule(ScheduleType.LAUNCH_COUNT, limitCount = 3)), opens = 5),
            ),
        )
        for (r in reasons) {
            assertTrue("${r.why} is not in BlockWhy.ALL", r.why in BlockWhy.ALL)
        }
    }

    /**
     * **`BlockLog.record` truncates `why` to 16 characters**, so a longer code reaches a report cut
     * in half — and two codes sharing a 16-character prefix arrive as one. That is precisely the
     * ambiguity the guard split exists to remove, so it would be a quiet way to rebuild it: the
     * next `guard-` screen someone adds is exactly the name most likely to run long.
     */
    @Test fun everyCodeSurvivesTheLogsTruncation() {
        val codes = listOf(
            BlockWhy.LOCKOUT, BlockWhy.ALLOWLIST, BlockWhy.STRICT, BlockWhy.QUICK, BlockWhy.LIMIT,
            BlockWhy.SCHED_TIME, BlockWhy.SCHED_USAGE, BlockWhy.SCHED_LAUNCH, BlockWhy.SCHED_WIFI,
            BlockWhy.SCHED_LOCATION, BlockWhy.BROWSER, BlockWhy.UNKNOWN,
            BlockWhy.WORD, BlockWhy.SITE, BlockWhy.ADULT, BlockWhy.SHORTS, BlockWhy.PURCHASE,
            BlockWhy.GEMINI_TEMP, BlockWhy.GEMINI_INSTRUCTIONS, BlockWhy.DISCOVER, BlockWhy.ULTRA_SAVER, BlockWhy.GUARD, BlockWhy.GUARD_SERVICE, BlockWhy.GUARD_UNINSTALL,
            BlockWhy.GUARD_ADMIN, BlockWhy.GUARD_APPINFO, BlockWhy.GUARD_LAUNCHER, BlockWhy.INSTAGRAM, BlockWhy.GROK,
            BlockWhy.CLAUDE,
            BlockWhy.MI_BROWSER,
        )
        for (c in codes) {
            assertTrue("'$c' is ${c.length} chars — BlockLog truncates why to 16", c.length <= 16)
            // The delimiters BlockLog strips would also silently reshape a code.
            assertTrue("'$c' contains a log delimiter", !c.contains('|') && !c.contains(';'))
        }
        assertEquals("two BlockWhy codes are the same string", codes.size, codes.toSet().size)
    }

    /** The four guard screens must stay four. They fail differently and get fixed differently —
     *  one code for all of them is what left report #7 unanswerable. */
    @Test fun theFourGuardScreensAreDistinguishable() {
        val guards = setOf(
            BlockWhy.GUARD_SERVICE, BlockWhy.GUARD_UNINSTALL,
            BlockWhy.GUARD_ADMIN, BlockWhy.GUARD_APPINFO, BlockWhy.GUARD_LAUNCHER,
        )
        assertEquals(5, guards.size)
        assertTrue("the pre-split code must stay readable", BlockWhy.GUARD !in guards)
    }


    // ---- invariant 95: an app locked on its own ------------------------------------------------

    @Test
    fun `a locked app is blocked while Quick Block is paused`() {
        val hit = decideBlock(inputs(quickEnforcing = false, rule = rule()).copy(itemLocked = true))
        assertEquals(BlockWhy.STRICT, hit?.why)
        assertEquals("Locked", hit?.title)
    }

    @Test
    fun `a locked app is blocked in Allowlist mode even when it is allowed`() {
        val hit = decideBlock(
            inputs(allowlistMode = true, rule = rule(blocked = false, allowed = true)).copy(itemLocked = true),
        )
        assertEquals(BlockWhy.STRICT, hit?.why)
    }

    @Test
    fun `the essentials still win over a lock in Allowlist mode`() {
        assertNull(decideBlock(inputs(allowlistMode = true, isEssential = true).copy(itemLocked = true)))
    }

    @Test
    fun `without a lock a paused Quick Block still lets the app through`() {
        assertNull(decideBlock(inputs(quickEnforcing = false, rule = rule())))
    }

    // ---- invariant 97: the Allowlist is outside Strict ----------------------------------------

    @Test
    fun `during Strict a blocked app stays blocked in allowlist mode even when allowed`() {
        val hit = decideBlock(
            inputs(strict = true, allowlistMode = true, rule = rule(blocked = true, allowed = true)),
        )
        assertEquals(BlockWhy.STRICT, hit?.why)
    }

    @Test
    fun `a stopped allowlist blocks nothing extra during Strict`() {
        // Not on the blocklist, not allowed: only the allowlist would have blocked it.
        assertNull(
            decideBlock(
                inputs(strict = true, allowlistMode = true, rule = null).copy(allowlistEnforcing = false),
            ),
        )
    }

    @Test
    fun `a running allowlist blocks the apps not on it during Strict`() {
        assertEquals(
            BlockWhy.ALLOWLIST,
            decideBlock(inputs(strict = true, allowlistMode = true, rule = null))?.why,
        )
    }
}
