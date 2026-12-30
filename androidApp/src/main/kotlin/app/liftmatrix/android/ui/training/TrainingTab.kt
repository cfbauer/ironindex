package app.liftmatrix.android.ui.training

import androidx.annotation.StringRes
import app.liftmatrix.android.R

/** The training screen's tabs in release 1. Graph arrives with the Progress update (ReleaseFeatures.GRAPH_TAB). */
enum class TrainingTab(@param:StringRes val label: Int) {
    TRACK(R.string.training_tab_track),
    HISTORY(R.string.training_tab_history),
}
