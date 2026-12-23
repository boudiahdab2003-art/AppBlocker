package com.appblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.appblocker.data.BlockerDatabase
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleShortcuts
import com.appblocker.data.ScheduleType
import com.appblocker.data.StrictSessions
import com.appblocker.data.TemplateStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val db = BlockerDatabase.get(app)

    val appsBlocked: StateFlow<Int> =
        db.appRuleDao().getAll()
            .map { list -> list.count { it.isBlocked } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Apps on the Allowlist (used only when Quick Block is in Allowlist mode). */
    val appsAllowed: StateFlow<Int> =
        db.appRuleDao().getAll()
            .map { list -> list.count { it.isAllowed } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val keywordCount: StateFlow<Int> =
        db.blockedKeywordDao().getAll()
            .map { it.size }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Apply a one-tap preset: create a Time schedule for its apps (so they block within the
     * template's window) and set the adult filter if asked. Templates deliberately do NOT
     * touch the blocked-words list — app-name words injected there caused innocent mentions
     * (e.g. "twitter" in an article) to trip blocks everywhere.
     *
     * Which schedule it may write over is [ScheduleShortcuts.fromTemplate]'s to say, not this
     * function's: during Strict, none that is switched on.
     */
    fun applyTemplate(t: Template) {
        viewModelScope.launch {
            // Use the user's chosen apps for this template if they've customised it.
            val packages = TemplateStore.packagesFor(getApplication(), t.id) ?: t.packages.map { it.first }
            if (packages.isNotEmpty()) {
                val dao = db.scheduleDao()
                ScheduleShortcuts.fromTemplate(
                    wanted = Schedule(
                        name = t.title,
                        type = ScheduleType.TIME,
                        enabled = true,
                        startMinutes = t.startMinutes,
                        endMinutes = t.endMinutes,
                        daysMask = t.daysMask,
                        packages = packages,
                    ),
                    all = dao.getAll().first(),
                    strictActive = StrictSessions.remainingMs(getApplication()) > 0L,
                )?.let { dao.upsert(it) }
            }
            // Switch on the template's Quick Block extra options (additive — never turns any off).
            t.effectiveOptions(getApplication()).forEach { it.turnOn(getApplication()) }
        }
    }
}
