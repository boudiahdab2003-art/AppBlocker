package com.appblocker

import com.appblocker.service.LowBatteryLock
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Invariant 104 (8 Nov 2026): at 5 % or less, unplugged, only calls, messages, WhatsApp, Uber Eats
 * and Google Wallet open, so the phone is not used down to Xiaomi's 1 % hibernation, which force-stops AppBlocker.
 */
class LowBatteryLockTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("cannot find $path from ${File(".").absolutePath}")

    private fun r(p: Int, c: Boolean) = LowBatteryLock.Reading(p, c)

    @Test fun locksAtFiveAndBelowWhenUnplugged() {
        assertTrue(LowBatteryLock.isLocked(r(5, false)))
        assertTrue(LowBatteryLock.isLocked(r(1, false)))
        assertFalse(LowBatteryLock.isLocked(r(6, false)))
    }

    @Test fun theChargerAlwaysUnlocks() {
        assertFalse(LowBatteryLock.isLocked(r(1, true)))
        assertFalse(LowBatteryLock.isLocked(r(5, true)))
    }

    @Test fun anUnknownReadingNeverCoversThePhone() {
        assertFalse(LowBatteryLock.isLocked(null))
        assertFalse(LowBatteryLock.isLocked(r(-1, false)))
    }

    @Test fun callsAndMessagesStayOpen() {
        assertTrue(LowBatteryLock.allowed("com.google.android.dialer", essential = false, smsPkg = null))
        assertTrue(LowBatteryLock.allowed("com.android.incallui", essential = false, smsPkg = null))
        assertTrue(LowBatteryLock.allowed("com.google.android.apps.messaging", false, "com.google.android.apps.messaging"))
        assertTrue(LowBatteryLock.allowed("com.miui.home", essential = true, smsPkg = null))
        assertFalse(LowBatteryLock.allowed("com.google.android.youtube", false, "com.google.android.apps.messaging"))
        assertFalse(LowBatteryLock.allowed("com.android.chrome", false, null))
    }

    @Test fun whatsAppUberEatsAndWalletStayOpenAndNoOtherAppDoes() {
        // Play services because paying by tap is its screen, not Wallet's.
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b", "com.ubercab.eats",
            "com.google.android.apps.walletnfcrel", "com.google.android.gms")) {
            assertTrue(pkg, LowBatteryLock.allowed(pkg, essential = false, smsPkg = null))
        }
        // The rides app is not the food app, and a name that only starts the same is neither.
        for (pkg in listOf("com.ubercab", "com.ubercab.eats.fake", "com.whatsapp.fake", "org.telegram.messenger",
            "com.google.android.googlequicksearchbox", "com.android.vending")) {
            assertFalse(pkg, LowBatteryLock.allowed(pkg, essential = false, smsPkg = null))
        }
    }

    /** The battery lock lets them through; it does not free them. As an essential, a rule or a lock on
     *  WhatsApp would stop counting in Allowlist mode and the word check would leave it alone. */
    @Test fun beingKeptOpenIsNotBeingEssential() {
        val sets = src("service/PackageSets.kt")
        val body = sets.substringAfter("internal fun findEssentialPackages(").substringBefore("\n}")
        assertFalse("KEPT_OPEN" in body)
        for (pkg in LowBatteryLock.KEPT_OPEN) assertFalse(pkg, pkg in body || pkg in LowBatteryLock.CALL_SURFACES)
    }

    /** A blocked word in a contact's name or the call log locked the phone app for six hours, and on
     *  the brands whose calls have an app of their own, Allowlist mode covered an incoming one
     *  (invariant 141). */
    @Test fun nothingReadsOrCoversACall() {
        for (pkg in listOf("com.android.incallui", "com.samsung.android.incallui", "com.android.server.telecom",
            "com.android.emergency")) assertTrue(pkg, pkg in LowBatteryLock.CALL_SURFACES)
        assertTrue("the essentials include every call screen",
            "set += LowBatteryLock.CALL_SURFACES" in src("service/PackageSets.kt"))
        val s = src("service/BlockerAccessibilityService.kt")
        val scan = s.substringAfter("private fun shouldScanPkg(").substringBefore("\n    }")
        val spared = scan.indexOf("if (pkg in essentialPackages) return false")
        assertTrue("the word check must leave the phone app alone", spared > 0)
        assertTrue("and in the danger hour too, so after the browsers and before every yes",
            spared < scan.indexOf("return !isLauncherPkg(pkg)"))
        assertTrue("a failed lookup must not take the dialer out again",
            "essentialPackages = essentialPackages + findEssentialPackages(" in s)
    }

    @Test fun theLockIsAskedBeforeAnyRule() {
        val s = src("service/BlockerAccessibilityService.kt")
        val i = s.indexOf("private fun handleAppBlock(")
        val body = s.substring(i, s.indexOf("\n    private fun ", i + 10))
        assertTrue("handleAppBlock must ask the low-battery lock first",
            "val reason = lowBatteryReason(pkg) ?: blockReason(pkg)" in body)
    }

    @Test fun theServiceFollowsTheBattery() {
        val s = src("service/BlockerAccessibilityService.kt")
        assertTrue("registered when the watcher binds", "registerBatteryReceiver()" in s)
        assertTrue("follows ACTION_BATTERY_CHANGED", "IntentFilter(Intent.ACTION_BATTERY_CHANGED)" in s)
        assertTrue("let go on destroy", "batteryReceiver?.let { runCatching { unregisterReceiver(it) } }" in s)
        assertTrue("a locked phone keeps the re-check alive", "LowBatteryLock.isLocked(batteryReading) ||" in s)
    }
}
