package com.appblocker.data

import com.appblocker.R
import com.appblocker.service.CoverGate
import com.appblocker.service.DiscoverFeed
import com.appblocker.service.GeminiTempChat
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.UltraSaver

/**
 * What a block is counted under when it is not an app: every made-up key the watcher gives
 * [AttemptCounter], with the name Insights shows and the one the coach is told.
 *
 * One list, because there were two and each lacked some: a key that was in neither was looked up as
 * an app, and Insights showed "ultra-saver" or "strict_guard" as if one were installed.
 * `BlockedThingTest` reads the keys off the watcher itself, so a new one cannot be forgotten here.
 */
enum class BlockedThing(val key: String, val nameRes: Int, val english: String) {
    WEB(CoverGate.WEB_KEY, R.string.insights_thing_web, "websites"),
    SHORTS(CoverGate.SHORTS_KEY, R.string.insights_thing_shorts, "YouTube Shorts"),
    GEMINI_TEMP(GeminiTempChat.KEY, R.string.insights_gemini_temp, "Gemini temporary chat"),
    DISCOVER(DiscoverFeed.KEY, R.string.insights_thing_discover, "Google news feed"),
    ULTRA_SAVER(UltraSaver.KEY, R.string.insights_thing_ultra_saver, "Ultra battery saver"),
    LOW_BATTERY(LowBatteryLock.KEY, R.string.insights_thing_low_battery, "apps while the battery was low"),
    SETTINGS("strict_guard", R.string.insights_thing_settings, "protected settings pages"),
    PURCHASE("purchase", R.string.insights_thing_purchase, "in-app purchases"),
    ;

    companion object {
        /** Null for a package name, which has a label of its own. */
        fun of(key: String): BlockedThing? = entries.firstOrNull { it.key == key }
    }
}
