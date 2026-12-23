package com.appblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.appblocker.data.BlockerDatabase
import com.appblocker.data.DeviceBoot
import com.appblocker.data.SavedPlace
import com.appblocker.data.Schedule
import com.appblocker.data.StrictEdits
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ScheduleViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = BlockerDatabase.get(app).scheduleDao()
    private val placeDao = BlockerDatabase.get(app).savedPlaceDao()
    private val focusDao = BlockerDatabase.get(app).focusDao()

    val schedules: StateFlow<List<Schedule>> =
        dao.getAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Reusable named locations, shown in the Location editor. */
    val savedPlaces: StateFlow<List<SavedPlace>> =
        placeDao.getAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * **Strict Mode is enforced here, not by the buttons that call this** (invariants 16, 19). They only
     * know what the screen last drew: a delete question or an editor that is already open does not
     * close when a session starts. Asked of the database at the moment of the write.
     */
    private suspend fun mayWeaken(schedule: Schedule): Boolean {
        val left = StrictEdits.strictRemaining(focusDao.get().first(), DeviceBoot.count(getApplication()))
        return StrictEdits.mayWeaken(schedule.type, strict = left > 0L)
    }

    /** A new schedule always goes through; a change to an existing one only when Strict allows it. */
    fun save(schedule: Schedule) {
        viewModelScope.launch { if (schedule.id == 0L || mayWeaken(schedule)) dao.upsert(schedule) }
    }

    fun setEnabled(schedule: Schedule, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled || mayWeaken(schedule)) dao.upsert(schedule.copy(enabled = enabled))
        }
    }

    fun delete(schedule: Schedule) {
        viewModelScope.launch { if (mayWeaken(schedule)) dao.delete(schedule) }
    }

    /** Saves a named place; re-using an existing name updates it instead of duplicating. */
    fun savePlace(name: String, lat: Double, lng: Double) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val existing = placeDao.findByName(clean)
            placeDao.upsert(
                (existing ?: SavedPlace(name = clean, latitude = lat, longitude = lng))
                    .copy(name = clean, latitude = lat, longitude = lng)
            )
        }
    }

    fun deletePlace(place: SavedPlace) {
        viewModelScope.launch { placeDao.delete(place) }
    }
}
