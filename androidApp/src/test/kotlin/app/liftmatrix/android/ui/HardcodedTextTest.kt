package app.liftmatrix.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Keeps interface text in string resources (FR-005, Constitution: Technology & Platform Constraints). Android lint's
 * HardcodedText covers XML only, so this scans the Kotlin UI code for what lint can't see:
 * - English words in a string literal passed as text, a label or a description;
 * - punctuation that joins parts of a label or line (", ", " · ", " – ", "×"), which a translation may need to
 *   change or reorder: use the join resources (`separator_list`, `separator_dot`, `value_with_unit`…) through
 *   `listText`, `dotText` and `valueWithUnit` instead;
 * - a number shown with `toString()`, which ignores the locale's digits: use `wholeNumber` or the `NumberFormatter`.
 *
 * Seeded names are data, not interface text, and plain spaces between styled parts are layout; neither is flagged.
 */
class HardcodedTextTest {
    private val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()

    @Test
    fun theUiCodeHasNoHardCodedText() {
        check(sources.isNotEmpty()) { "No sources under ${File("src/main/kotlin").absolutePath}" }
        val findings = sources.flatMap { file ->
            code(file).mapNotNull { (number, line) ->
                RULES.firstOrNull { (_, pattern) -> pattern.containsMatchIn(line) }
                    ?.let { (rule, _) -> "${file.path}:$number $rule: ${line.trim()}" }
            }
        }
        assertEquals("Move these to string resources or the locale formatters:\n", "", findings.joinToString("\n"))
    }

    /** Numbered lines that are code: comments and KDoc are left out. */
    private fun code(file: File): List<Pair<Int, String>> {
        var inComment = false
        return file.readLines().mapIndexedNotNull { index, raw ->
            val line = raw.trim()
            val skip = inComment || line.startsWith("//") || line.startsWith("/*") || line.startsWith("*")
            if (line.startsWith("/*") && !line.contains("*/")) inComment = true
            if (inComment && line.contains("*/")) inComment = false
            if (skip) null else index + 1 to withoutExpressions(raw.substringBefore(" // "))
        }
    }

    /** `${…}` expressions and escapes are code, not text: `${a.padStart(2, '0')}` becomes `$x`, `\n` a space. */
    private fun withoutExpressions(line: String): String = line
        .replace(Regex("""\$\{[^}]*\}"""), Regex.escapeReplacement("\$x"))
        .replace(Regex("""\\[nt]"""), " ")

    private companion object {
        private const val TEXT_ARGUMENT =
            """(\bText\(|\b(text|title|label|message|contentDescription|stateDescription)\s*=)"""

        val RULES = listOf(
            "English text" to Regex("""$TEXT_ARGUMENT\s*"[^"$]*[A-Za-z]{2,}"""),
            "joined with punctuation" to Regex("""joinToString\("[^"]*[^\s"\\][^"]*"\)"""),
            "punctuation in a template" to Regex(""""[^"]*\$[^"]*(, | · | – |×)[^"]*""""),
            "punctuation before a template" to Regex(""""[^"]*(, | · | – |×)[^"]*\$[^"]*""""),
            "number shown with toString()" to Regex(
                """(\bText\(|SummaryTile\(|Stat\()\s*[\w.]*""" +
                    """(count|Count|size|reps|Reps|sets|Sets|day|number|Seconds)\.toString\(\)""",
            ),
        )
    }
}
