package app.liftmatrix.core.di

import org.koin.core.qualifier.named

/** Qualifiers for the two DataStore files the platform module provides. */
object DataStores {
    /** Settings: backed up (backup file `settings` row and Android backup). */
    val SETTINGS = named("settingsDataStore")

    /** Workout timer running state: outside every backup. */
    val WORKOUT_TIMER = named("workoutTimerDataStore")
}
