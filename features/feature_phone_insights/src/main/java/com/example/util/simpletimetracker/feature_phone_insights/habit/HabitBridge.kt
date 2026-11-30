package com.example.util.simpletimetracker.feature_phone_insights.habit

/** Gives Sutra read access to the time tracker's records without a code dependency on the tracker. */
interface HabitDataSource {
    /** Tracked blocks between the two times, including a timer that is still running. Called off the main thread. */
    suspend fun spans(fromMs: Long, toMs: Long): List<HabitSpan>
}

object HabitBridge {

    @Volatile
    private var provider: (() -> HabitDataSource)? = null

    fun install(provider: () -> HabitDataSource) {
        this.provider = provider
    }

    suspend fun summary(nowMs: Long, zone: java.time.ZoneId): HabitSummary? {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return null
        val from = nowMs - LOOKBACK_DAYS * DAY_MS
        val spans = try {
            source.spans(from, nowMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        return HabitMath.summarize(spans, nowMs, zone)
    }

    private const val LOOKBACK_DAYS = 60L
    private const val DAY_MS = 86_400_000L
}
