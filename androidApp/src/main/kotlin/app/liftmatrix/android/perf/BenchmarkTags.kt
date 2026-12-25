package app.liftmatrix.android.perf

/**
 * Test tags the Macrobenchmarks find with UI Automator (T181). AppNavHost turns on `testTagsAsResourceId`, so each
 * tag is the view's resource name, the same in every language. benchmark/…/LiftMatrixApp.kt repeats these values:
 * change both together.
 */
object BenchmarkTags {
    const val PREVIOUS_DAY = "home_previous_day"
    const val NEXT_DAY = "home_next_day"
    const val EXERCISE_CARD = "home_exercise_card"
    const val TRACK_SAVE = "track_save"
}
