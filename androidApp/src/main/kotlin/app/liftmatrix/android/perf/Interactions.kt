package app.liftmatrix.android.perf

import android.os.Trace
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * What the Macrobenchmarks time (benchmark module, T181): each is an async trace section named [section], which
 * `TraceSectionMetric` reads from the trace. SC-003a's three start at the tap and end when their result is first
 * drawn; SC-003b's span the work from reading the file to the result.
 */
enum class Interaction(val section: String) {
    /** Previous or next day on Home, until the new day's content is drawn (SC-003a). */
    DAY_SWITCH("LiftMatrix.daySwitch"),

    /** A Home exercise card, until the training screen is drawn with its sets and filled fields (SC-003a). */
    EXERCISE_OPEN("LiftMatrix.exerciseOpen"),

    /** Save on the Track tab, until the list is drawn with the new set (SC-003a). */
    SET_SAVE("LiftMatrix.setSave"),

    /** A full backup: the file made and written (SC-003b). */
    BACKUP("LiftMatrix.backup"),

    /** *Replace all data* from a Lift Matrix or FitNotes backup, until the app restarts (SC-003b). */
    REPLACE_ALL_DATA("LiftMatrix.replaceAllData"),

    /** *Add workouts* from a backup, until its summary is ready (SC-003b). */
    ADD_WORKOUTS("LiftMatrix.addWorkouts"),
}

/**
 * Marks [Interaction]s in the system trace. Nothing is recorded unless the app is being traced, as during a
 * Macrobenchmark, so this costs one check per tap otherwise. An interaction begun again before it ends starts over:
 * the abandoned section never ends, and the benchmark's trace query leaves it out.
 */
object Interactions {
    private val cookies = AtomicInteger()
    private val open = ConcurrentHashMap<Interaction, Int>()

    fun begin(interaction: Interaction) {
        if (!Trace.isEnabled()) return
        val cookie = cookies.incrementAndGet()
        open[interaction] = cookie
        Trace.beginAsyncSection(interaction.section, cookie)
    }

    /** Ends [interaction] if it was begun; otherwise does nothing. */
    fun end(interaction: Interaction) {
        val cookie = open.remove(interaction) ?: return
        Trace.endAsyncSection(interaction.section, cookie)
    }
}

/** Ends [interaction] the first time this content is drawn while [ready]: the user can see the result. */
fun Modifier.endsInteractionWhenDrawn(interaction: Interaction, ready: Boolean): Modifier =
    if (ready) {
        drawWithContent {
            drawContent()
            Interactions.end(interaction)
        }
    } else {
        this
    }
