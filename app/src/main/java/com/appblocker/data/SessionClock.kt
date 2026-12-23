package com.appblocker.data

import android.os.SystemClock

/**
 * Computes the time remaining in a duration-anchored session (Strict Focus, Quick Timer,
 * Pomodoro) in a way that can't be shortened by changing the device clock.
 *
 * Within a single boot, [SystemClock.elapsedRealtime] is monotonic and immune to wall-clock
 * changes, so moving the system clock forward cannot end a session early. A reboot resets the
 * monotonic clock, so it is used only when the saved and current Android boot counts match.
 * After a reboot, and for legacy records without a boot count, the guarded wall-clock deadline
 * is the best information available.
 */
object SessionClock {

    /**
     * Remaining millis for a session; 0 means expired/inactive.
     *
     * On the wall-clock (post-reboot) path, [wallStart] guards against a wrong device clock
     * resurrecting an old session: a clock reading *before* the session even started is
     * impossible, so the session is treated as inactive, and remaining can never exceed the
     * session's original duration. wallStart == 0 means a legacy record with no start anchor.
     */
    fun remaining(
        realtimeStart: Long,
        realtimeEnd: Long,
        wallStart: Long,
        wallEnd: Long,
        savedBootCount: Int,
        currentBootCount: Int,
    ): Long {
        return remainingAt(
            realtimeStart, realtimeEnd, wallStart, wallEnd,
            savedBootCount, currentBootCount,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(),
        )
    }

    internal fun remainingAt(
        realtimeStart: Long,
        realtimeEnd: Long,
        wallStart: Long,
        wallEnd: Long,
        savedBootCount: Int,
        currentBootCount: Int,
        nowRt: Long,
        nowWall: Long,
    ): Long {
        if (monotonic(realtimeStart, realtimeEnd, savedBootCount, currentBootCount, nowRt)) {
            return (realtimeEnd - nowRt).coerceAtLeast(0L)
        }
        val raw = (wallEnd - nowWall).coerceAtLeast(0L)
        if (wallStart <= 0L) return raw
        if (nowWall < wallStart) return 0L
        return raw.coerceAtMost(wallEnd - wallStart)
    }

    private fun monotonic(rtStart: Long, rtEnd: Long, savedBoot: Int, boot: Int, nowRt: Long): Boolean =
        savedBoot >= 0 && savedBoot == boot && rtEnd > 0L && nowRt >= rtStart

    /**
     * Whether a session is over **for good**, so that its record may be thrown away.
     *
     * Not the same question as "is anything left". [remainingAt] also answers 0 to a clock standing
     * before the session began, on purpose, so that a wrong clock cannot bring an old session back.
     * A phone that starts without the time reads exactly that (an empty battery, a date set by
     * hand), and the record used to be deleted on it: a Strict week or a 30-day lock was gone for
     * good, although the clock is right again as soon as there is a network. Not being able to tell
     * is not an ending (invariant 4).
     */
    internal fun isOverAt(
        realtimeStart: Long,
        realtimeEnd: Long,
        wallStart: Long,
        wallEnd: Long,
        savedBootCount: Int,
        currentBootCount: Int,
        nowRt: Long,
        nowWall: Long,
    ): Boolean {
        val left = remainingAt(
            realtimeStart, realtimeEnd, wallStart, wallEnd, savedBootCount, currentBootCount, nowRt, nowWall,
        )
        if (left > 0L) return false
        return monotonic(realtimeStart, realtimeEnd, savedBootCount, currentBootCount, nowRt) || nowWall >= wallStart
    }

    /** [isOverAt], now. */
    fun isOver(
        realtimeStart: Long,
        realtimeEnd: Long,
        wallStart: Long,
        wallEnd: Long,
        savedBootCount: Int,
        currentBootCount: Int,
    ): Boolean = isOverAt(
        realtimeStart, realtimeEnd, wallStart, wallEnd, savedBootCount, currentBootCount,
        SystemClock.elapsedRealtime(), System.currentTimeMillis(),
    )

    /**
     * Elapsed millis since a session that started at [realtimeStart] / [wallStart].
     * Mirrors [remaining]: monotonic within a boot, wall-clock after a reboot. Never negative.
     */
    fun elapsed(
        realtimeStart: Long,
        wallStart: Long,
        savedBootCount: Int,
        currentBootCount: Int,
    ): Long {
        return elapsedAt(
            realtimeStart, wallStart,
            savedBootCount, currentBootCount,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(),
        )
    }

    internal fun elapsedAt(
        realtimeStart: Long,
        wallStart: Long,
        savedBootCount: Int,
        currentBootCount: Int,
        nowRt: Long,
        nowWall: Long,
    ): Long {
        val sameKnownBoot = savedBootCount >= 0 && savedBootCount == currentBootCount
        return if (sameKnownBoot && realtimeStart > 0L && nowRt >= realtimeStart) {
            nowRt - realtimeStart
        } else {
            (nowWall - wallStart).coerceAtLeast(0L)
        }
    }
}
