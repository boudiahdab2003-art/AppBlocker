package com.appblocker.data

/**
 * **Time won back by a block.** Every open the blocker stops counts as about [MINUTES_PER_DODGE]
 * minutes of scrolling that did not happen. One number, used by the block screen's "minutes
 * reclaimed" masthead and the Insights tab's "won back" (invariant 121), so the two always agree.
 */
object Reclaimed {
    const val MINUTES_PER_DODGE = 3

    fun minutes(blockedOpens: Int): Int = blockedOpens.coerceAtLeast(0) * MINUTES_PER_DODGE
}
