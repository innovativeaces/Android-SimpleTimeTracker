package com.example.util.simpletimetracker.sutra

import com.example.util.simpletimetracker.domain.color.mapper.AppColorMapper
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.record.interactor.AddRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RemoveRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.feature_phone_insights.domain.ActivityNames
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor.GetParam
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Range
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.domain.record.repo.RecordRepo
import com.example.util.simpletimetracker.domain.record.repo.RunningRecordRepo
import com.example.util.simpletimetracker.domain.recordTag.interactor.RecordTagInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimerBlock
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitDataSource
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitSpan
import com.example.util.simpletimetracker.feature_phone_insights.habit.PickerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Feeds Sutra's streak, daily insight and day report from the time tracker's own records. */
class SutraHabitSource @Inject constructor(
    private val recordInteractor: RecordInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val recordTagInteractor: RecordTagInteractor,
    private val colorMapper: AppColorMapper,
    private val recordRepo: RecordRepo,
    private val runningRecordRepo: RunningRecordRepo,
    private val starter: SutraStarter,
    private val addRunningRecordMediator: AddRunningRecordMediator,
    private val removeRunningRecordMediator: RemoveRunningRecordMediator,
) : HabitDataSource {

    override suspend fun spans(fromMs: Long, toMs: Long): List<HabitSpan> = withContext(Dispatchers.IO) {
        val names = recordTypeInteractor.getAll().associate { it.id to it.name }
        val finished = recordInteractor.getWithParams(GetParam.FromRange(Range(fromMs, toMs)))
            .map { HabitSpan(it.timeStarted, it.timeEnded, names[it.typeId].orEmpty()) }
        val running = runningRecordInteractor.getAll()
            .map { HabitSpan(it.timeStarted, toMs, names[it.id].orEmpty()) }
        finished + running
    }

    override suspend fun blocks(fromMs: Long, toMs: Long): List<TimerBlock> = withContext(Dispatchers.IO) {
        val types = recordTypeInteractor.getAll().associateBy { it.id }
        val tagNames = recordTagInteractor.getAll().associate { it.id to it.name }

        fun block(recordId: Long, typeId: Long, tags: List<RecordBase.Tag>, comment: String, start: Long, end: Long, running: Boolean): TimerBlock {
            val type = types[typeId]
            return TimerBlock(
                name = type?.name.orEmpty().ifEmpty { "Activity" },
                colorArgb = type?.let { colorMapper.mapToColorInt(it.color) } ?: 0,
                tags = tags.mapNotNull { tagNames[it.tagId] },
                comment = comment,
                startMs = start,
                endMs = end,
                running = running,
                recordId = recordId,
                typeId = typeId,
            )
        }

        val finished = recordInteractor.getWithParams(GetParam.FromRange(Range(fromMs, toMs)))
            .map { block(it.id, it.typeId, it.tags, it.comment, it.timeStarted, it.timeEnded, running = false) }
        val running = runningRecordInteractor.getAll()
            .map { block(0L, it.id, it.tags, it.comment, it.timeStarted, toMs, running = true) }
        finished + running
    }

    override suspend fun deleteTimerRecords() = withContext(Dispatchers.IO) {
        recordRepo.clear()
        runningRecordRepo.clear()
    }

    override suspend fun deleteTimerRecordsBefore(beforeMs: Long) = withContext(Dispatchers.IO) {
        recordRepo.getFromRange(Range(0L, beforeMs))
            .filter { it.timeEnded < beforeMs }
            .forEach { recordRepo.remove(it.id) }
    }

    override suspend fun pickerActivities(): List<PickerActivity> = withContext(Dispatchers.IO) {
        // The ready-made set is added once on the very first run; make sure it is there before listing.
        starter.seedIfFirstRun()
        recordTypeInteractor.getAll().filterNot { it.hidden }
            .map { PickerActivity(it.id, it.name, colorMapper.mapToColorInt(it.color)) }
    }

    override suspend fun removeActivities(ids: List<Long>) = withContext(Dispatchers.IO) {
        ids.forEach { recordTypeInteractor.remove(it) }
    }

    override suspend fun switchTo(typeId: Long) = withContext(Dispatchers.IO) {
        val running = runningRecordInteractor.getAll()
        if (running.size == 1 && running.first().id == typeId) return@withContext
        running.forEach { removeRunningRecordMediator.removeWithRecordAdd(it) }
        addRunningRecordMediator.startTimer(typeId = typeId, tags = emptyList(), comment = "")
    }

    override suspend fun stopAll() = withContext(Dispatchers.IO) {
        runningRecordInteractor.getAll().forEach { removeRunningRecordMediator.removeWithRecordAdd(it) }
    }

    override suspend fun saveRecord(typeId: Long, startMs: Long, endMs: Long) = withContext(Dispatchers.IO) {
        if (endMs > startMs) {
            recordInteractor.add(Record(typeId = typeId, timeStarted = startMs, timeEnded = endMs, comment = "", tags = emptyList()))
        }
    }

    override suspend fun updateRecord(recordId: Long, typeId: Long, startMs: Long, endMs: Long) = withContext(Dispatchers.IO) {
        val old = recordInteractor.get(recordId) ?: return@withContext
        if (endMs <= startMs) return@withContext
        recordInteractor.remove(recordId)
        recordInteractor.add(old.copy(id = 0L, typeId = typeId, timeStarted = startMs, timeEnded = endMs))
    }

    override suspend fun findOrCreateActivity(name: String): Long = withContext(Dispatchers.IO) {
        val all = recordTypeInteractor.getAll()
        val match = ActivityNames.match(name, all.map { it.name })
        all.firstOrNull { it.name == match }?.let { return@withContext it.id }
        recordTypeInteractor.add(
            RecordType(name = name, icon = "ic_label_24px", color = AppColor(NEUTRAL_COLOR_ID, "", null), defaultDuration = 0L, note = ""),
        )
    }

    private companion object {
        const val NEUTRAL_COLOR_ID = 18
    }
}
