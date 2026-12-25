package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnitChoice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Exercise search (Detail §5): every word must appear, in any order, ignoring case; matches are bolded. */
class ExerciseSearchTest {
    private data class Row(val name: String, val categoryId: Long)

    private val rows = listOf(
        Row("Barbell Flat Bench Press", 4),
        Row("Dumbbell Flat Bench Press", 4),
        Row("Barbell Squat", 6),
        Row("EZ Bar Curl", 3),
        Row("Barbell Curl", 3),
    )

    private fun search(query: String) = ExerciseSearch.search(query, rows) { it.name }

    private fun names(query: String) = search(query).map { it.item.name }

    private fun info(id: Long, name: String, categoryId: Long) = ExerciseInfo(
        id = id,
        name = name,
        displayName = name,
        builtinKey = null,
        categoryId = categoryId,
        type = ExerciseType.WEIGHT_AND_REPS,
        weightUnit = WeightUnitChoice.DEFAULT,
        isFavourite = false,
        lastUsed = null,
    )

    @Test
    fun everyWordMustAppearInAnyOrder() {
        assertEquals(listOf("Barbell Flat Bench Press", "Dumbbell Flat Bench Press"), names("press bench"))
        assertEquals(listOf("Barbell Flat Bench Press"), names("bench barbell"))
        assertTrue(names("bench squat").isEmpty())
    }

    @Test
    fun matchingIgnoresLetterCaseAndExtraSpaces() {
        assertEquals(listOf("Barbell Squat"), names("  SQUAT   barBELL "))
    }

    @Test
    fun wordsMatchInsideLongerWords() {
        assertEquals(listOf("EZ Bar Curl", "Barbell Curl"), names("cur"))
        assertEquals(
            listOf("Barbell Flat Bench Press", "Barbell Squat", "EZ Bar Curl", "Barbell Curl"),
            names("bar"),
            "results keep the list's order",
        )
    }

    @Test
    fun aBlankQueryMatchesEverythingWithNothingBolded() {
        val all = search("   ")
        assertEquals(rows.map { it.name }, all.map { it.item.name })
        assertTrue(all.all { it.ranges.isEmpty() })
    }

    @Test
    fun searchInsideACategoryIsScopedToItAndFromTheListSearchesAll() {
        val exercises = rows.mapIndexed { index, row -> info(index + 1L, row.name, row.categoryId) }
        val inBiceps = ExerciseSearch.search("barbell", exercises, categoryId = 3).map { it.item.displayName }
        assertEquals(listOf("Barbell Curl"), inBiceps)
        assertTrue(ExerciseSearch.search("bench", exercises, categoryId = 3).isEmpty())
        assertEquals(3, ExerciseSearch.search("barbell", exercises, categoryId = null).size)
    }

    @Test
    fun matchRangesCoverEachWordInTheOriginalText() {
        val match = search("bench PRESS").single { it.item.name == "Barbell Flat Bench Press" }
        assertEquals(listOf(13..17, 19..23), match.ranges)
    }

    @Test
    fun overlappingAndRepeatedMatchesAreMergedAndAllBolded() {
        assertEquals(listOf(0..4), ExerciseSearch.matchRanges("Bench", listOf("ben", "bench", "nch")))
        assertEquals(listOf(0..2, 4..6), ExerciseSearch.matchRanges("Row Row", listOf("row")))
        assertEquals(listOf(0..5), ExerciseSearch.matchRanges("abcdef", listOf("abc", "def")), "adjacent ranges join")
    }

    @Test
    fun aMissingWordMeansNoMatch() {
        assertNull(ExerciseSearch.matchRanges("Barbell Squat", listOf("squat", "front")))
    }
}
