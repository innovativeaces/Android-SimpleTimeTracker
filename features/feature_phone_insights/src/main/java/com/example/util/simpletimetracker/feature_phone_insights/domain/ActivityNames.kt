package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Rules for an activity name the person typed in the "Type what you did" field. */
object ActivityNames {

    const val MAX_LENGTH = 40

    /** Trimmed, single-spaced, capped name, or null when nothing usable was typed (empty, or only symbols and emoji). */
    fun clean(input: String): String? {
        val collapsed = input.trim().replace(Regex("\\s+"), " ")
        if (collapsed.none { it.isLetterOrDigit() }) return null
        return collapsed.take(MAX_LENGTH).trim()
    }

    /** The existing name that equals [typed] ignoring case, so "bank visit" reuses "Bank Visit". */
    fun match(typed: String, existing: List<String>): String? =
        existing.firstOrNull { it.equals(typed, ignoreCase = true) }
}
