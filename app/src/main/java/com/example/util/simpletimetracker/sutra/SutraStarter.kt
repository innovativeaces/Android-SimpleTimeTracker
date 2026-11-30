package com.example.util.simpletimetracker.sutra

import android.content.Context
import com.example.util.simpletimetracker.domain.category.interactor.CategoryInteractor
import com.example.util.simpletimetracker.domain.category.interactor.RecordTypeCategoryInteractor
import com.example.util.simpletimetracker.domain.category.model.Category
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.notifications.interactor.UpdateExternalViewsInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.UpdateRunningRecordsInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.CardOrder
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** On the very first run only, fills an empty tracker with ready-made activities. Never touches existing setups. */
class SutraStarter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val recordInteractor: RecordInteractor,
    private val categoryInteractor: CategoryInteractor,
    private val recordTypeCategoryInteractor: RecordTypeCategoryInteractor,
    private val prefsInteractor: PrefsInteractor,
    private val externalViewsInteractor: UpdateExternalViewsInteractor,
    private val updateRunningRecordsInteractor: UpdateRunningRecordsInteractor,
) {

    /** Returns true when presets were added. Runs off the main thread. */
    suspend fun seedIfFirstRun(): Boolean = withContext(Dispatchers.IO) { lock.withLock { seedLocked() } }

    private suspend fun seedLocked(): Boolean {
        val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SEEDED, false)) return false
        val hasData = recordTypeInteractor.getAll().isNotEmpty() || !recordInteractor.isEmpty()
        if (hasData) {
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
            return false
        }
        addAll()
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        return true
    }

    private suspend fun addAll() {
        SutraPresets.groups.forEach { group ->
            val categoryId = categoryInteractor.add(
                Category(name = group.name, color = AppColor(group.colorId, "", null), note = ""),
            )
            val typeIds = group.activities.map { activity ->
                recordTypeInteractor.add(
                    RecordType(
                        name = activity.name,
                        icon = activity.icon,
                        color = AppColor(activity.colorId, "", null),
                        defaultDuration = 0L,
                        note = "",
                    ),
                )
            }
            recordTypeCategoryInteractor.addTypes(categoryId, typeIds)
        }
        // Same colour family sits together, which keeps each group side by side on the grid.
        if (!prefsInteractor.hasCardOrder()) prefsInteractor.setCardOrder(CardOrder.COLOR)
        // The old "add default activities" button would only offer duplicates.
        prefsInteractor.setDefaultTypesHidden(true)
        externalViewsInteractor.onDefaultTypesAdd()
        updateRunningRecordsInteractor.sendFullUpdate()
    }

    private companion object {
        val lock = Mutex()
        const val FILE_NAME = "sutra_starter"
        const val KEY_SEEDED = "presets_seeded"
    }
}
