package com.appblocker.data

import android.content.Context

/**
 * **What the block screen looks like before anyone picks a look** (invariant 119).
 *
 * 29 Nov 2026, his words after picking Tide for himself: "can you make it the default for new
 * installs too", and, asked about the layout (Tide's breathing rings exist only in Focus), "Tide +
 * Focus". So a NEW install starts on Tide + Focus.
 *
 * An install that was only UPDATED and never opened the picker keeps the look it has always shown,
 * Midnight + Editorial: it never chose it, but it is what that person has been looking at, and a
 * block screen that changes on its own after an update reads as something broken. Decided once per
 * install, on the first read, and written down — after that the stored value is simply the choice.
 */
object BlockLookDefaults {

    data class Look(val theme: String, val layout: String)

    val NEW_INSTALL = Look(theme = "tide", layout = "focus")
    val UPDATED_INSTALL = Look(theme = "midnight", layout = "editorial")

    /** Pure: the look an install starts with. */
    fun forInstall(freshInstall: Boolean): Look = if (freshInstall) NEW_INSTALL else UPDATED_INSTALL

    /**
     * Pure: an install is new when it has never been updated. Android sets both times at install
     * and moves only the second on each update. Unknown (0) is treated as updated: when in doubt,
     * keep the look a person already had.
     */
    fun isFreshInstall(firstInstallTime: Long, lastUpdateTime: Long): Boolean =
        firstInstallTime > 0L && firstInstallTime == lastUpdateTime

    /**
     * Writes the starting look for whichever of theme and layout has never been stored, and
     * returns what is stored now. Called by [SettingsStore.blockTheme]/[SettingsStore.blockLayout]
     * when there is nothing to read, so it runs once per install.
     */
    @Synchronized
    fun settle(context: Context): Look {
        val fresh = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            isFreshInstall(info.firstInstallTime, info.lastUpdateTime)
        }.getOrDefault(false)
        val start = forInstall(fresh)
        if (!SettingsStore.hasBlockTheme(context)) SettingsStore.setBlockTheme(context, start.theme)
        if (!SettingsStore.hasBlockLayout(context)) SettingsStore.setBlockLayout(context, start.layout)
        return Look(
            theme = SettingsStore.blockThemeStored(context) ?: start.theme,
            layout = SettingsStore.blockLayoutStored(context) ?: start.layout,
        )
    }
}
