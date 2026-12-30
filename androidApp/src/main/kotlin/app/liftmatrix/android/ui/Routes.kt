package app.liftmatrix.android.ui

import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.liftmatrix.android.ui.categories.CategoryListScreen
import app.liftmatrix.android.ui.exercises.CategoryFilter
import app.liftmatrix.android.ui.exercises.ExerciseEditScreen
import app.liftmatrix.android.ui.exercises.ExerciseListActions
import app.liftmatrix.android.ui.exercises.ExerciseListScreen
import app.liftmatrix.android.ui.exercises.ExerciseListViewModel
import app.liftmatrix.android.ui.exercises.PickerMode
import app.liftmatrix.android.ui.training.TrainingScreen
import app.liftmatrix.android.ui.training.TrainingTab
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Routes below the top-level destinations. */
internal object Routes {
    const val MODE = "mode"
    const val EXERCISE_ID = "exerciseId"
    const val TAB = "tab"
    const val ID = "id"
    const val CATEGORY = "category"
    const val NAME = "name"
    const val PICKER = "exercises?$MODE={$MODE}"
    const val TRAINING = "training/{$EXERCISE_ID}?$TAB={$TAB}"
    const val EXERCISE_EDIT = "exercise/edit?$ID={$ID}&$CATEGORY={$CATEGORY}&$NAME={$NAME}"
    const val CATEGORIES = "categories"
    const val HOME_SETTINGS = "settings/home"
    const val START = "start"
    const val CALCULATE_RECORDS = "settings/records?$START={$START}"
    const val DELETE_HISTORY = "settings/delete-history"
    const val ABOUT = "settings/about"

    /** No id: "not given" for the optional Long arguments. */
    const val NONE = -1L

    fun calculateRecords(startNow: Boolean) = "settings/records?$START=$startNow"

    fun picker(mode: PickerMode) = "exercises?$MODE=${mode.name}"

    fun training(exerciseId: Long, tab: TrainingTab = TrainingTab.TRACK) = "training/$exerciseId?$TAB=${tab.name}"

    fun exerciseEdit(id: Long? = null, categoryId: Long? = null, name: String? = null) =
        "exercise/edit?$ID=${id ?: NONE}&$CATEGORY=${categoryId ?: NONE}&$NAME=${Uri.encode(name.orEmpty())}"
}

internal const val REPLACE_FROM = "replaceFrom"
internal const val REPLACE_WITH = "replaceWith"

/** The exercise the picker hands back to a routine day (Add exercise, Detail §6). */
internal const val ROUTINE_EXERCISE = "routineExercise"

/** The categories screen's pick, handed back to the exercise list: a category id, or [Routes.NONE] for Favourites. */
private const val CHOOSE_FILTER = "chooseFilter"

/** The exercise list and picker, the training screen, add / edit exercise and categories (Detail §4, §5). */
internal fun NavGraphBuilder.exerciseDestinations(navController: NavHostController) {
    exerciseList(navController)
    training(navController)
    exerciseEdit(navController)
    categories(navController)
}

private fun NavGraphBuilder.exerciseList(navController: NavHostController) {
    composable(
        route = Routes.PICKER,
        arguments = listOf(navArgument(Routes.MODE) { defaultValue = PickerMode.ADD.name }),
    ) { entry ->
        val mode = PickerMode.valueOf(entry.arguments?.getString(Routes.MODE) ?: PickerMode.ADD.name)
        val viewModel = koinViewModel<ExerciseListViewModel>()
        val chosen by entry.savedStateHandle.getStateFlow<Long?>(CHOOSE_FILTER, null).collectAsStateWithLifecycle()
        LaunchedEffect(chosen) {
            chosen?.let { id ->
                viewModel.choose(if (id == Routes.NONE) CategoryFilter.Favourites else CategoryFilter.Category(id))
                entry.savedStateHandle[CHOOSE_FILTER] = null
            }
        }
        ExerciseListScreen(
            viewModel = viewModel,
            mode = mode,
            actions = ExerciseListActions(
                onBack = navController::popBackStack,
                onPick = { exerciseId -> navController.pick(mode, exerciseId) },
                onNewExercise = { category, name -> navController.navigate(Routes.exerciseEdit(null, category, name)) },
                onEdit = { navController.navigate(Routes.exerciseEdit(id = it)) },
                onHistory = { navController.navigate(Routes.training(it, TrainingTab.HISTORY)) },
                onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
            ),
        )
    }
}

private fun NavGraphBuilder.training(navController: NavHostController) {
    composable(
        route = Routes.TRAINING,
        arguments = listOf(
            navArgument(Routes.EXERCISE_ID) { type = NavType.LongType },
            navArgument(Routes.TAB) { defaultValue = TrainingTab.TRACK.name },
        ),
    ) { entry ->
        val exerciseId = entry.arguments?.getLong(Routes.EXERCISE_ID) ?: 0L
        val tab = TrainingTab.valueOf(entry.arguments?.getString(Routes.TAB) ?: TrainingTab.TRACK.name)
        TrainingScreen(
            viewModel = koinViewModel { parametersOf(exerciseId) },
            onBack = navController::popBackStack,
            onSwitchExercise = { id ->
                navController.navigate(Routes.training(id)) { popUpTo(Routes.TRAINING) { inclusive = true } }
            },
            onAddExercise = { navController.navigate(Routes.picker(PickerMode.ADD)) },
            onGoToDayView = { navController.popBackStack(TopLevelDestination.TODAY.route, inclusive = false) },
            initialTab = tab,
        )
    }
}

private fun NavGraphBuilder.exerciseEdit(navController: NavHostController) {
    composable(
        route = Routes.EXERCISE_EDIT,
        arguments = listOf(
            navArgument(Routes.ID) {
                type = NavType.LongType
                defaultValue = Routes.NONE
            },
            navArgument(Routes.CATEGORY) {
                type = NavType.LongType
                defaultValue = Routes.NONE
            },
            navArgument(Routes.NAME) { defaultValue = "" },
        ),
    ) { entry ->
        val args = entry.arguments
        val id = args?.getLong(Routes.ID)?.takeIf { it != Routes.NONE }
        val category = args?.getLong(Routes.CATEGORY)?.takeIf { it != Routes.NONE }
        val name = args?.getString(Routes.NAME)?.takeIf { it.isNotEmpty() }
        ExerciseEditScreen(
            viewModel = koinViewModel { parametersOf(id, category, name) },
            onDone = navController::popBackStack,
        )
    }
}

private fun NavGraphBuilder.categories(navController: NavHostController) {
    composable(Routes.CATEGORIES) {
        CategoryListScreen(
            viewModel = koinViewModel(),
            onBack = navController::popBackStack,
            onChoose = { filter ->
                val id = when (filter) {
                    is CategoryFilter.Category -> filter.id
                    else -> Routes.NONE
                }
                navController.previousBackStackEntry?.savedStateHandle?.set(CHOOSE_FILTER, id)
                navController.popBackStack()
            },
        )
    }
}

/** Adding opens the training screen (replacing one beneath, from the workout sheet); replacing hands the id back. */
private fun NavHostController.pick(mode: PickerMode, exerciseId: Long) {
    when (mode) {
        PickerMode.ADD -> {
            val fromTraining = previousBackStackEntry?.destination?.route == Routes.TRAINING
            navigate(Routes.training(exerciseId)) {
                popUpTo(if (fromTraining) Routes.TRAINING else Routes.PICKER) { inclusive = true }
            }
        }
        PickerMode.REPLACE -> {
            previousBackStackEntry?.savedStateHandle?.set(REPLACE_WITH, exerciseId)
            popBackStack()
        }
        PickerMode.ROUTINE -> {
            previousBackStackEntry?.savedStateHandle?.set(ROUTINE_EXERCISE, exerciseId)
            popBackStack()
        }
    }
}
