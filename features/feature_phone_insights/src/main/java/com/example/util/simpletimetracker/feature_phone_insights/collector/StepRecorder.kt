package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.StepDayEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.StepAccumulator
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSplit
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/** Turns the since-boot step counter into daily step totals. */
class StepRecorder(context: Context) {

    private val appContext = context.applicationContext
    private val dao = InsightsGraph.database(appContext).placesDao()

    suspend fun recordOnce(nowMs: Long = System.currentTimeMillis()) {
        if (!PermissionChecker(appContext).isGranted(PermissionItem.ACTIVITY_RECOGNITION)) return
        val raw = readCounter() ?: return
        record(raw, nowMs)
    }

    suspend fun record(raw: Long, nowMs: Long) = withContext(Dispatchers.IO) {
        val day = TimeSplit.startOfDay(nowMs, com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE)
        val today = dao.stepDay(day)?.let { StepAccumulator.State(it.steps, it.lastRaw) }
        val next = if (today != null) {
            StepAccumulator.apply(today, raw)
        } else {
            val yesterdayStart = TimeSplit.startOfDay(
                Instant.ofEpochMilli(day).atZone(com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE).toLocalDate().minusDays(1),
                com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE,
            )
            val yesterday = dao.stepDayAt(yesterdayStart)?.let { StepAccumulator.State(it.steps, it.lastRaw) }
            StepAccumulator.startOfDay(yesterday, raw)
        }
        dao.upsertStepDay(StepDayEntity(day, next.steps, next.lastRaw))
    }

    private suspend fun readCounter(): Long? {
        val manager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(SENSOR_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        manager.unregisterListener(this)
                        if (cont.isActive) cont.resumeWith(Result.success(event.values[0].toLong()))
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { manager.unregisterListener(listener) }
            }
        }
    }

    private companion object {
        const val SENSOR_TIMEOUT_MS = 3_000L
    }
}
