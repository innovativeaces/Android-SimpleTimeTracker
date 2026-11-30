package com.example.util.simpletimetracker.sutra

import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor.GetParam
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Range
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitDataSource
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Feeds Sutra's streak and daily insight from the time tracker's own records. */
class SutraHabitSource @Inject constructor(
    private val recordInteractor: RecordInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
) : HabitDataSource {

    override suspend fun spans(fromMs: Long, toMs: Long): List<HabitSpan> = withContext(Dispatchers.IO) {
        val names = recordTypeInteractor.getAll().associate { it.id to it.name }
        val finished = recordInteractor.getWithParams(GetParam.FromRange(Range(fromMs, toMs)))
            .map { HabitSpan(it.timeStarted, it.timeEnded, names[it.typeId].orEmpty()) }
        val running = runningRecordInteractor.getAll()
            .map { HabitSpan(it.timeStarted, toMs, names[it.id].orEmpty()) }
        finished + running
    }
}
