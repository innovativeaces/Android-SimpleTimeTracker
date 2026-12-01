package com.example.util.simpletimetracker.feature_phone_insights.domain

import kotlin.coroutines.cancellation.CancellationException

/**
 * Decides whether a feature may run and keeps a misbehaving one from taking the app down:
 * any exception inside [guard] is swallowed and counted, and after [MAX_FAILURES] in a row
 * the feature switches itself off. The rest of the app keeps working.
 */
class FeatureGate(private val store: FlagStore) {

    fun isEnabled(flag: FeatureFlag): Boolean {
        val own = store.read(flag).enabled ?: DEFAULT_ENABLED
        val parent = flag.dependsOn
        return own && (parent == null || isEnabled(parent))
    }

    fun enabledFlags(): Set<FeatureFlag> = FeatureFlag.values().filter(::isEnabled).toSet()

    fun setEnabled(flag: FeatureFlag, enabled: Boolean) {
        store.write(flag, FlagState(enabled = enabled))
    }

    fun wasAutoDisabled(flag: FeatureFlag): Boolean = store.read(flag).autoDisabled

    /** Returns true when this failure switched the feature off. */
    fun recordFailure(flag: FeatureFlag): Boolean {
        val state = store.read(flag)
        val failures = state.failures + 1
        val tripped = failures >= MAX_FAILURES
        store.write(
            flag,
            if (tripped) FlagState(enabled = false, failures = 0, autoDisabled = true) else state.copy(failures = failures),
        )
        return tripped
    }

    fun recordSuccess(flag: FeatureFlag) {
        val state = store.read(flag)
        if (state.failures > 0) store.write(flag, state.copy(failures = 0))
    }

    /** Runs [block] only if the feature is on. Returns null when off or when it failed. */
    fun <T> guardSync(flag: FeatureFlag, block: () -> T): T? {
        if (!isEnabled(flag)) return null
        return try {
            block().also { recordSuccess(flag) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordFailure(flag)
            null
        }
    }

    suspend fun <T> guard(flag: FeatureFlag, block: suspend () -> T): T? {
        if (!isEnabled(flag)) return null
        return try {
            block().also { recordSuccess(flag) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordFailure(flag)
            null
        }
    }

    companion object {
        const val MAX_FAILURES = 3

        /** A feature the user never chose is on; the auto-disable safety still switches it off after repeated failures. */
        const val DEFAULT_ENABLED = true
    }
}
