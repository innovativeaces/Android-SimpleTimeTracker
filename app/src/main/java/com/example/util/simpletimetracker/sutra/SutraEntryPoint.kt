package com.example.util.simpletimetracker.sutra

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets non-injected code (workers, Sutra screens) reach the tracker data without a direct dependency. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SutraEntryPoint {
    fun habitSource(): SutraHabitSource
}
