package com.appblocker

import com.appblocker.data.AppListSnapshot
import com.appblocker.data.AppListSnapshot.Entry
import com.appblocker.data.AppListSnapshot.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The saved copy of the app list (v1.205): opening AppBlocker shows his apps at once, and only the
 * apps that changed are asked of Android again. What can go wrong is quiet — a stale name, an app
 * that never shows up, or a hiccup that empties the picker — so each of those is pinned here.
 */
class AppListSnapshotTest {

    private val now = 1_790_000_000_000L
    private val day = 24 * 60 * 60_000L
    private val locale = "en-DE"

    private fun entry(pkg: String, updatedAt: Long = 100L) = Entry(pkg, pkg.substringAfterLast('.'), 0, updatedAt)

    private fun snapshot(vararg entries: Entry, fullAt: Long = now - day, locale: String = this.locale) =
        Snapshot(locale = locale, fullAt = fullAt, entries = entries.toList())

    private fun plan(
        cached: Snapshot?,
        current: Map<String, Long>,
        withIcon: Set<String> = cached?.entries?.map { it.pkg }?.toSet().orEmpty(),
        locale: String = this.locale,
    ) = AppListSnapshot.plan(cached, withIcon, current, locale, now)

    // ---- written and read back -------------------------------------------------------------------

    @Test
    fun `a copy reads back exactly as it was written`() {
        val original = snapshot(
            Entry("com.whatsapp", "WhatsApp", 4, 1_700_000_000_123L),
            Entry("org.weird", "Tab\there \"quoted\" \\ 🙂 Ärger", -1, 0L),
            Entry("com.arabic", "واتساب", 0, Long.MAX_VALUE),
        )
        assertEquals(original, AppListSnapshot.decode(AppListSnapshot.encode(original)))
    }

    @Test
    fun `anything that is not a whole current copy reads as no copy`() {
        val good = AppListSnapshot.encode(snapshot(entry("com.a")))
        assertNull(AppListSnapshot.decode(null))
        assertNull(AppListSnapshot.decode(""))
        assertNull(AppListSnapshot.decode("   "))
        assertNull("half-written file", AppListSnapshot.decode(good.take(good.length / 2)))
        assertNull("not JSON", AppListSnapshot.decode("hello"))
        assertNull(
            "an older format is built anew, not misread",
            AppListSnapshot.decode(good.replace("\"v\":${AppListSnapshot.VERSION}", "\"v\":0")),
        )
        assertNull(
            "an empty list is never shown as his apps",
            AppListSnapshot.decode(AppListSnapshot.encode(snapshot())),
        )
    }

    // ---- what is asked of Android again ----------------------------------------------------------

    @Test
    fun `nothing changed means nothing is read again`() {
        val p = plan(snapshot(entry("com.a"), entry("com.b")), mapOf("com.a" to 100L, "com.b" to 100L))
        assertFalse(p.changed)
        assertEquals(setOf("com.a", "com.b"), p.keep)
    }

    @Test
    fun `only a new or updated app is read again`() {
        val p = plan(
            snapshot(entry("com.a"), entry("com.b")),
            mapOf("com.a" to 100L, "com.b" to 200L, "com.new" to 5L),
        )
        assertTrue(p.changed)
        assertFalse(p.full)
        assertEquals(setOf("com.a"), p.keep)
        assertEquals(setOf("com.b", "com.new"), p.load)
        assertEquals(emptySet<String>(), p.drop)
    }

    @Test
    fun `an uninstalled app is dropped`() {
        val p = plan(snapshot(entry("com.a"), entry("com.gone")), mapOf("com.a" to 100L))
        assertEquals(setOf("com.gone"), p.drop)
        assertEquals(setOf("com.a"), p.keep)
        assertTrue(p.changed)
    }

    @Test
    fun `an app whose icon could not be read back is read again rather than shown blank for good`() {
        val p = plan(
            snapshot(entry("com.a"), entry("com.b")),
            mapOf("com.a" to 100L, "com.b" to 100L),
            withIcon = setOf("com.a"),
        )
        assertEquals(setOf("com.b"), p.load)
    }

    @Test
    fun `no copy yet means every app is read`() {
        val p = plan(null, mapOf("com.a" to 1L, "com.b" to 2L))
        assertTrue(p.full)
        assertEquals(setOf("com.a", "com.b"), p.load)
    }

    @Test
    fun `a new system language reads every name again`() {
        val p = plan(snapshot(entry("com.a")), mapOf("com.a" to 100L), locale = "ar-EG")
        assertTrue(p.full)
        assertEquals(setOf("com.a"), p.load)
        assertEquals(emptySet<String>(), p.keep)
    }

    @Test
    fun `after a week every app is read again, even if none was updated`() {
        val fresh = plan(snapshot(entry("com.a"), fullAt = now - 6 * day), mapOf("com.a" to 100L))
        assertFalse(fresh.changed)
        val old = plan(snapshot(entry("com.a"), fullAt = now - 7 * day), mapOf("com.a" to 100L))
        assertTrue(old.full)
        assertEquals(setOf("com.a"), old.load)
    }

    @Test
    fun `a clock set back reads everything once rather than trusting the copy`() {
        val p = plan(snapshot(entry("com.a"), fullAt = now + day), mapOf("com.a" to 100L))
        assertTrue(p.full)
    }

    /** Invariant 10: a PackageManager hiccup must never wipe the copy and empty his picker. */
    @Test
    fun `an empty read from Android changes nothing`() {
        val cached = snapshot(entry("com.a"), entry("com.b"))
        val p = plan(cached, emptyMap())
        assertFalse(p.changed)
        assertEquals(emptySet<String>(), p.drop)
        assertEquals(setOf("com.a", "com.b"), p.keep)
        // Even with a copy that is otherwise due for a full read.
        val stale = plan(snapshot(entry("com.a"), fullAt = now - 30 * day), emptyMap(), locale = "ar")
        assertFalse(stale.changed)
    }
}
