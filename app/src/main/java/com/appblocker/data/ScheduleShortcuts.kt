package com.appblocker.data

/**
 * **What the one-tap shortcuts write into the schedules** (invariant 139): a template's Apply button,
 * and the daily limit behind a suggestion or one of the coach's buttons.
 *
 * Both looked a schedule up by its name and wrote their own over whatever they found. The editor knows
 * better: it opens a schedule, shows what is in it, and refuses to touch one during Strict. The
 * shortcuts asked nothing, so a schedule he had widened went back to the template's hours with one tap,
 * Strict or not, and a limit lost every app he had added to it.
 *
 * Pure, so both rules can be tested without a phone.
 */
internal object ScheduleShortcuts {

    /**
     * What applying a template should store, or null when there is nothing to change.
     *
     * Outside Strict it replaces the time schedule of that name: Apply means "the way the card says".
     * During Strict a schedule that is switched on is never rewritten, because its hours and its apps
     * are part of what Strict promised. The template goes in **beside** it instead, so tapping Apply
     * can still only add blocking. A schedule of another kind that happens to share the name is not the
     * template's and is left alone either way.
     */
    fun fromTemplate(wanted: Schedule, all: List<Schedule>, strictActive: Boolean): Schedule? {
        val named = all.filter { it.name == wanted.name && it.type == wanted.type }
        if (named.any { it.enabled && blocksTheSame(it, wanted) }) return null
        val replaces = if (strictActive) named.firstOrNull { !it.enabled } else named.firstOrNull()
        return wanted.copy(id = replaces?.id ?: 0L)
    }

    /**
     * What a daily limit of [minutes] on [pkg] should store. Its own schedule is switched back on, only
     * ever lowered, and keeps every app that was added to it since.
     */
    fun dailyLimit(name: String, pkg: String, minutes: Int, all: List<Schedule>): Schedule {
        val mine = all.firstOrNull { it.name == name && it.type == ScheduleType.USAGE_LIMIT }
            ?: return Schedule(
                name = name, type = ScheduleType.USAGE_LIMIT, limitMinutes = minutes, packages = listOf(pkg),
            )
        return mine.copy(
            enabled = true,
            limitMinutes = QuickActions.lowerLimit(mine.limitMinutes, minutes),
            packages = (mine.packages + pkg).distinct(),
        )
    }

    /** Whether [a] and [b] block the same apps at the same times, whatever order the apps are in. */
    private fun blocksTheSame(a: Schedule, b: Schedule): Boolean =
        a.packages.toSet() == b.packages.toSet() && a.copy(id = b.id, packages = b.packages) == b
}
