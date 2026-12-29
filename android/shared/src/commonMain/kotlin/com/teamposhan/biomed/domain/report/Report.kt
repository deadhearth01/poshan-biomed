package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.text.tr

/**
 * A report before anyone decides how to draw it.
 *
 * The screen, the message, the PDF and the table file used to be written separately. They drifted
 * apart, and the one with columns lined up by spaces cannot line up in Hindi or Telugu.
 */
class Report(val title: String, val about: List<Row>, val sections: List<Section>, val closing: String) {

    class Section(val title: String, val lines: List<Line>)

    sealed interface Line

    /** A name and its value. */
    class Row(val name: String, val value: String, val worry: Boolean = false) : Line
    class Point(val text: String, val worry: Boolean = false) : Line
    class Say(val text: String) : Line
    class Heading(val text: String) : Line

    /** Numbers side by side. The first column names the row; [worry] holds the rows that stand out. */
    class Table(val columns: List<String>, val rows: List<List<String>>, val worry: Set<Int> = emptySet()) : Line

    /** For a message, and for reading aloud. */
    fun asText(): String = buildString {
        appendLine(title)
        appendLine()
        about.forEach { appendLine("${it.name}: ${it.value}") }
        for (section in sections) {
            appendLine()
            appendLine(section.title)
            for (line in section.lines) when (line) {
                is Row -> appendLine("${line.name}: ${line.value}")
                is Point -> appendLine((if (line.worry) "! " else "- ") + line.text)
                is Say -> appendLine(line.text)
                is Heading -> { appendLine(); appendLine(line.text) }
                // A message has no columns, so each number carries its name.
                is Table -> line.rows.forEach { row -> appendLine("${row.first()}: " + row.drop(1).mapIndexed { i, v -> "${line.columns[i + 1]} $v" }.joinToString(", ")) }
            }
        }
        appendLine()
        append(closing)
    }

    /** Headings and tables that a spreadsheet, a notebook or another system can read back. */
    fun asMarkdown(answers: List<Pair<String, List<AnswerTranscript.Section>>>): String = buildString {
        fun table(rows: List<Row>) {
            appendLine("| | |")
            appendLine("|---|---|")
            rows.forEach { appendLine("| ${cell(it.name)} | ${if (it.worry) "**${cell(it.value)}**" else cell(it.value)} |") }
            appendLine()
        }
        appendLine("# $title")
        appendLine()
        table(about)
        for (section in sections) {
            appendLine("## ${section.title}")
            appendLine()
            val rows = mutableListOf<Row>()
            fun flush() { if (rows.isNotEmpty()) { table(rows); rows.clear() } }
            section.lines.forEachIndexed { i, line ->
                if (line is Row) { rows += line; return@forEachIndexed }
                flush()
                when (line) {
                    is Point -> {
                        appendLine("- " + if (line.worry) "**${line.text}**" else line.text)
                        if (section.lines.getOrNull(i + 1) !is Point) appendLine()
                    }
                    is Say -> { appendLine(line.text); appendLine() }
                    is Heading -> { appendLine("### ${line.text}"); appendLine() }
                    is Table -> {
                        appendLine("| ${line.columns.joinToString(" | ", transform = ::cell)} |")
                        appendLine("|" + line.columns.indices.joinToString("|") { if (it == 0) "---" else "---:" } + "|")
                        line.rows.forEachIndexed { n, row -> appendLine("| ${row.joinToString(" | ") { if (n in line.worry) "**${cell(it)}**" else cell(it) }} |") }
                        appendLine()
                    }
                    is Row -> Unit
                }
            }
            flush()
        }
        for ((part, blocks) in answers) for (block in blocks) {
            appendLine("## $part: ${block.title}")
            appendLine()
            val points = block.entries.any { it.points != null }
            appendLine("| | ${tr("Question")} | ${tr("Answer")} |" + if (points) " ${tr("Points")} |" else "")
            appendLine("|---|---|---|" + if (points) "---:|" else "")
            block.entries.forEach { appendLine("| ${if (it.flagged) "!" else ""} | ${cell(it.text)} | ${it.answerLabel} |" + if (points) " ${it.points.orEmpty()} |" else "") }
            appendLine()
        }
        appendLine("---")
        appendLine()
        appendLine("_${closing}_")
    }

    /** A pipe or a line break inside a cell would break the table. */
    private fun cell(text: String) = text.replace("|", "/").replace("\n", " ")
}
