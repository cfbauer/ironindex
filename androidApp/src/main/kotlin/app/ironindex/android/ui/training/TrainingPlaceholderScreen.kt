package app.ironindex.android.ui.training

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.format.longDate
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.platform.NameResolver
import org.koin.compose.koinInject

/**
 * Stand-in for the training screen so Home and the picker can be used end to end. T062 replaces it with the real
 * screen (Track and History tabs).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingPlaceholderScreen(exerciseId: Long, onBack: () -> Unit) {
    val exercises = koinInject<ExerciseRepository>()
    val names = koinInject<NameResolver>()
    val currentDay = koinInject<CurrentDay>()
    val date by currentDay.date.collectAsStateWithLifecycle()
    val exercise = exercises.byId(exerciseId)
    val name = exercise?.let { names.exerciseName(it.name, it.builtinKey) }.orEmpty()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Text(
            text = stringResource(R.string.training_placeholder, name, longDate(date, includeYear = true)),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(padding).padding(24.dp).fillMaxSize(),
        )
    }
}
