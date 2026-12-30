package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.data.ExerciseInfo

/** An item that matched a search, with the character ranges of its name to draw in bold. */
data class SearchMatch<T>(val item: T, val ranges: List<IntRange>)

/**
 * Exercise search (Detail §5): the text is split on whitespace and every word must appear in the displayed name, in
 * any order, ignoring letter case. Results keep the list's order. Matches are bolded: every occurrence of every word,
 * with overlapping or touching ranges joined.
 */
object ExerciseSearch {
    private val whitespace = Regex("\\s+")

    fun words(query: String): List<String> = query.trim().split(whitespace).filter { it.isNotEmpty() }

    /** Searches [exercises] by displayed name, only within [categoryId] when the list is showing one. */
    fun search(query: String, exercises: List<ExerciseInfo>, categoryId: Long?): List<SearchMatch<ExerciseInfo>> =
        search(query, exercises.filter { categoryId == null || it.categoryId == categoryId }) { it.displayName }

    fun <T> search(query: String, items: List<T>, name: (T) -> String): List<SearchMatch<T>> {
        val words = words(query)
        return items.mapNotNull { item -> matchRanges(name(item), words)?.let { SearchMatch(item, it) } }
    }

    /** The bold ranges of [words] in [name], or null when a word is missing. No words matches with nothing bolded. */
    fun matchRanges(name: String, words: List<String>): List<IntRange>? {
        val found = mutableListOf<IntRange>()
        for (word in words) {
            val start = found.size
            var index = name.indexOf(word, ignoreCase = true)
            while (index >= 0) {
                found += index until index + word.length
                index = name.indexOf(word, startIndex = index + 1, ignoreCase = true)
            }
            if (found.size == start) return null
        }
        return merge(found)
    }

    private fun merge(ranges: List<IntRange>): List<IntRange> =
        ranges.sortedBy { it.first }.fold(mutableListOf()) { merged, range ->
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) {
                merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
            } else {
                merged += range
            }
            merged
        }
}
