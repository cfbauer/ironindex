package app.liftmatrix.core.data

import app.liftmatrix.core.domain.routines.RoutineFixture
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.BENCH
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.DEADLIFT
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.LAST_WEEK
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.PLANK
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.SQUAT
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Edit mode works on a copy of the routine and saves it on Done in one transaction (Detail §6, design "Routines —
 * states"): [RoutineRepository.draft] and [RoutineRepository.save], plus the list's summaries.
 */
class RoutineDraftTest {
    private val f = RoutineFixture()
    private val repo = f.routines

    private fun saved(draft: RoutineDraft): Long = assertIs<NameSaveResult.Saved>(repo.save(draft)).id

    @Test
    fun aNewRoutineIsSavedWithItsDaysExercisesAndSetsInOrder() {
        val id = saved(
            RoutineDraft(
                name = " Upper Lower ",
                notes = " Twice a week ",
                days = listOf(
                    DayDraft(
                        name = " Upper ",
                        exercises = listOf(
                            EntryDraft(
                                exerciseId = BENCH,
                                populateSetsType = PopulateSetsType.PREDEFINED_SETS,
                                sets = listOf(RoutineSetDraft(values = SetValues(100.0, 5))),
                            ),
                            EntryDraft(exerciseId = PLANK),
                        ),
                    ),
                    DayDraft(name = "Lower", exercises = listOf(EntryDraft(exerciseId = SQUAT))),
                ),
            ),
        )

        assertEquals(RoutineInfo(id, "Upper Lower", "Twice a week"), repo.byId(id))
        val days = repo.days(id)
        assertEquals(listOf("Upper" to 1, "Lower" to 2), days.map { it.name to it.sortOrder }, "new days get MAX + 1")
        assertEquals(listOf(BENCH to 1, PLANK to 2), days[0].exercises.map { it.exerciseId to it.sortOrder })
        assertEquals(listOf(SetValues(100.0, 5)), days[0].exercises[0].sets.map { it.values })
        assertEquals(PopulateSetsType.NONE, days[0].exercises[1].populateSetsType)
    }

    @Test
    fun aDraftReadsBackAsItWasSaved() {
        val routine = f.routine("PPL", notes = "Notes")
        val day = f.day(routine, "Push")
        f.predefined(f.entry(day, BENCH), SetValues(100.0, 5))
        f.copyPrevious(f.entry(day, SQUAT))

        val draft = repo.draft(routine)!!

        assertEquals("PPL", draft.name)
        assertEquals("Notes", draft.notes)
        assertEquals(listOf(BENCH, SQUAT), draft.days.single().exercises.map { it.exerciseId })
        assertEquals(
            listOf(PopulateSetsType.PREDEFINED_SETS, PopulateSetsType.COPY_PREVIOUS_WORKOUT),
            draft.days.single().exercises.map { it.populateSetsType },
        )
        val before = f.harness.snapshot()
        assertEquals(NameSaveResult.Saved(routine), repo.save(draft))
        assertEquals(before, f.harness.snapshot(), "saving an unchanged draft changes nothing")
    }

    @Test
    fun aDuplicateNameIsRejectedAndNothingIsSaved() {
        f.routine("Taken")
        val routine = f.routine("Mine")
        val draft = repo.draft(routine)!!
        val before = f.harness.snapshot()

        val result = repo.save(draft.copy(name = "Taken", days = listOf(DayDraft(name = "Day 1"))))

        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), result)
        assertEquals(before, f.harness.snapshot())
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), repo.save(RoutineDraft(name = " ")))
    }

    @Test
    fun removedDaysAndExercisesAreDeletedAndTheirLogsUntied() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val bench = f.entry(a, BENCH)
        val (set) = f.predefined(bench, SetValues(100.0, 5))
        val logged = f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = set)
        f.entry(a, SQUAT)
        f.entry(b, DEADLIFT)
        val draft = repo.draft(routine)!!

        saved(
            draft.copy(
                days = listOf(
                    draft.days[0].copy(exercises = draft.days[0].exercises.filter { it.exerciseId == SQUAT }),
                ),
            ),
        )

        val days = repo.days(routine)
        assertEquals(listOf(a), days.map { it.id })
        assertEquals(listOf(SQUAT), days.single().exercises.map { it.exerciseId })
        assertNull(f.trainingLog.setById(logged)!!.routineSetId)
        f.assertNoOrphans()
    }

    @Test
    fun keptSetsKeepTheirIdsSoTheirLogsStayLinked() {
        val routine = f.routine()
        val entry = f.entry(f.day(routine), BENCH)
        val (first, second) = f.predefined(entry, SetValues(100.0, 5), SetValues(105.0, 3))
        val logged = f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = first)
        val draft = repo.draft(routine)!!
        val bench = draft.days[0].exercises[0]

        saved(
            draft.copy(
                days = listOf(
                    draft.days[0].copy(
                        exercises = listOf(
                            bench.copy(
                                sets = listOf(
                                    RoutineSetDraft(first, SetValues(102.5, 5)),
                                    RoutineSetDraft(values = SetValues(60.0, 10)),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val sets = repo.sets(entry)
        assertEquals(first, sets[0].id)
        assertTrue(sets.none { it.id == second })
        assertEquals(listOf(SetValues(102.5, 5), SetValues(60.0, 10)), sets.map { it.values })
        assertEquals(first, f.trainingLog.setById(logged)!!.routineSetId)
    }

    @Test
    fun anExerciseMovedToAnotherDayKeepsItsEntryAndSets() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val c = f.day(routine, "C")
        val squatA = f.entry(a, SQUAT)
        val sets = f.predefined(squatA, SetValues(100.0, 5))
        val squatB = f.entry(b, SQUAT)
        f.entry(c, BENCH)
        val draft = repo.draft(routine)!!
        val (dayA, dayB, dayC) = draft.days

        // B's squat goes to C, then A's squat takes its place in B: the order of the moves must not matter.
        saved(
            draft.copy(
                days = listOf(
                    dayA.copy(exercises = emptyList()),
                    dayB.copy(exercises = dayA.exercises),
                    dayC.copy(exercises = dayC.exercises + dayB.exercises),
                ),
            ),
        )

        val days = repo.days(routine)
        assertTrue(days[0].exercises.isEmpty())
        assertEquals(listOf(squatA), days[1].exercises.map { it.id })
        assertEquals(sets, days[1].exercises.single().sets.map { it.id })
        assertEquals(listOf(BENCH, SQUAT), days[2].exercises.map { it.exerciseId })
        assertEquals(squatB, days[2].exercises[1].id)
        assertEquals(2, days[2].exercises[1].sortOrder, "an exercise moved in goes after the day's last one")
    }

    @Test
    fun aRemovedExerciseCanBeAddedBackToTheSameDay() {
        val routine = f.routine()
        val day = f.day(routine)
        val old = f.entry(day, SQUAT)
        val draft = repo.draft(routine)!!

        saved(draft.copy(days = listOf(draft.days[0].copy(exercises = listOf(EntryDraft(exerciseId = SQUAT))))))

        val entry = repo.days(routine).single().exercises.single()
        assertEquals(SQUAT, entry.exerciseId)
        assertTrue(entry.id != old)
    }

    @Test
    fun reorderingRewritesSortOrderFromZeroAndAppendingKeepsIt() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val squat = f.entry(a, SQUAT)
        val bench = f.entry(a, BENCH)

        val appended = repo.draft(routine)!!
        saved(appended.copy(days = appended.days + DayDraft(name = "C")))
        assertEquals(listOf(1, 2, 3), repo.days(routine).map { it.sortOrder }, "only appended: kept as they were")

        val draft = repo.draft(routine)!!
        val (dayA, dayB, dayC) = draft.days
        saved(
            draft.copy(
                days = listOf(dayB, dayC, dayA.copy(exercises = dayA.exercises.reversed())),
            ),
        )

        val days = repo.days(routine)
        assertEquals(listOf(b to 0, a to 2), listOf(days[0].id to days[0].sortOrder, days[2].id to days[2].sortOrder))
        assertEquals(listOf(bench to 0, squat to 1), days[2].exercises.map { it.id to it.sortOrder })
    }

    @Test
    fun aDraftThatBreaksARuleIsRefusedBeforeAnythingIsWritten() {
        val routine = f.routine()
        val before = f.harness.snapshot()
        val twice = RoutineDraft(
            id = routine,
            name = "X",
            days = listOf(
                DayDraft(
                    name = "A",
                    exercises = listOf(EntryDraft(exerciseId = SQUAT), EntryDraft(exerciseId = SQUAT)),
                ),
            ),
        )
        val unnamedDay = RoutineDraft(id = routine, name = "X", days = listOf(DayDraft(name = " ")))
        val emptyPredefined = RoutineDraft(
            id = routine,
            name = "X",
            days = listOf(
                DayDraft(
                    name = "A",
                    exercises = listOf(
                        EntryDraft(exerciseId = SQUAT, populateSetsType = PopulateSetsType.PREDEFINED_SETS),
                    ),
                ),
            ),
        )

        listOf(twice, unnamedDay, emptyPredefined).forEach {
            assertFailsWith<IllegalArgumentException> { repo.save(it) }
        }
        assertEquals(before, f.harness.snapshot())
    }

    @Test
    fun theListShowsEachRoutinesDayAndExerciseCounts() = runTest {
        val a = f.routine("Alpha")
        val day = f.day(a, "1")
        f.entry(day, SQUAT)
        f.entry(day, BENCH)
        f.entry(f.day(a, "2"), DEADLIFT)
        f.routine("beta")

        val summaries = repo.observeSummaries().first()

        assertEquals(
            listOf(RoutineSummary(a, "Alpha", days = 2, exercises = 3), RoutineSummary(summaries[1].id, "beta", 0, 0)),
            summaries,
        )
    }
}
