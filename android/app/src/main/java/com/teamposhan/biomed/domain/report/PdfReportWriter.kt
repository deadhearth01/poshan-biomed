package com.teamposhan.biomed.domain.report

import android.graphics.Canvas
import android.graphics.RectF
import com.teamposhan.biomed.growth.GrowthPage
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.teamposhan.biomed.text.tr
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The report on paper, with every question and answer after it.
 *
 * What a referral needs is the evidence: what was asked and what was answered. That has to
 * survive being printed and carried to a clinic where the app does not exist.
 *
 * A4 at 72 dpi. Deliberately plain: no pictures and no filled areas, nothing that costs ink or
 * fails on a cheap printer. Worrying lines are red and also carry a mark, so a grey print still
 * shows them.
 */
object PdfReportWriter {

    internal const val WIDTH = 595
    internal const val HEIGHT = 842
    private const val MARGIN = 42f
    private const val BOTTOM = HEIGHT - 46f
    private const val ROOM = WIDTH - 2 * MARGIN

    private fun ink(size: Float, colour: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = colour
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private val title = ink(21f, Color.BLACK, bold = true)
    private val heading = ink(14f, Color.rgb(12, 100, 88), bold = true)
    private val sub = ink(11f, Color.BLACK, bold = true)
    private val body = ink(10.5f, Color.rgb(40, 40, 40))
    private val quiet = ink(9f, Color.rgb(110, 110, 110))
    private val worry = ink(10.5f, Color.rgb(176, 40, 34), bold = true)
    private val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.7f }

    /** Where the pages come from: a PDF, or pictures that a test can look at. */
    internal interface Pages { fun next(number: Int): Canvas; fun done() }

    private class PdfPages(private val doc: PdfDocument) : Pages {
        private var page: PdfDocument.Page? = null
        override fun next(number: Int): Canvas = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create()).also { page = it }.canvas
        override fun done() { page?.let(doc::finishPage) }
    }

    /** A growing document that starts a new page when the next piece does not fit. */
    private class Paper(private val pages: Pages) {
        private var number = 1
        private var canvas = pages.next(number)
        var y = MARGIN

        fun gap(height: Float) { y += height }

        /** Makes sure [height] fits, so a heading is never left alone at the foot of a page. */
        fun need(height: Float) {
            if (y + height <= BOTTOM) return
            finish()
            number++
            canvas = pages.next(number)
            y = MARGIN
        }

        fun rule() { canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, line) }

        /** Several texts side by side, each wrapped in its own column; as tall as the tallest. */
        fun columns(vararg cells: Cell) {
            val laid = cells.map { cell ->
                StaticLayout.Builder.obtain(cell.text, 0, cell.text.length, cell.ink, cell.width.toInt())
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.12f).setIncludePad(false).build()
            }
            val height = laid.maxOf { it.height }.toFloat()
            // Longer than a page: drawn from the top of a fresh one and cut there, which no text here reaches.
            need(height)
            laid.forEachIndexed { i, layout ->
                canvas.save()
                canvas.translate(MARGIN + cells[i].x, y)
                layout.draw(canvas)
                canvas.restore()
            }
            y += height
        }

        fun picture(height: Float, draw: (Canvas, RectF) -> Unit) { need(height); draw(canvas, RectF(MARGIN, y, WIDTH - MARGIN, y + height)); y += height }

        fun text(text: String, ink: TextPaint, x: Float = 0f) = columns(Cell(text, ink, x, ROOM - x))

        fun finish() {
            canvas.drawText("$number", WIDTH - MARGIN - quiet.measureText("$number"), HEIGHT - 26f, quiet)
            pages.done()
        }
    }

    private class Cell(val text: String, val ink: TextPaint, val x: Float, val width: Float)

    /**
     * Writes the report into the cache folder the FileProvider exposes. Cache rather than files:
     * a shared PDF is passing by, and the child's record already lives in the store.
     */
    fun write(context: Context, childName: String, report: Report, answers: List<Pair<String, List<AnswerTranscript.Section>>>, charts: List<GrowthPage> = emptyList()): File {
        val doc = PdfDocument()
        draw(PdfPages(doc), report, answers, charts)
        return save(context, childName, "pdf") { doc.writeTo(it) }.also { doc.close() }
    }

    internal fun draw(pages: Pages, report: Report, answers: List<Pair<String, List<AnswerTranscript.Section>>>, charts: List<GrowthPage>) {
        val paper = Paper(pages)
        paper.text(report.title, title)
        paper.gap(4f)
        paper.text("Poshan · " + stamp("d MMM yyyy, HH:mm"), quiet)
        paper.gap(8f)
        paper.rule()
        paper.gap(10f)
        report.about.forEach { paper.row(it) }

        for (section in report.sections) {
            paper.gap(16f)
            paper.need(56f)
            paper.text(section.title, heading)
            paper.gap(3f)
            paper.rule()
            paper.gap(7f)
            for (item in section.lines) when (item) {
                is Report.Row -> paper.row(item)
                is Report.Point -> {
                    paper.columns(Cell(if (item.worry) "!" else "•", if (item.worry) worry else body, 0f, 12f), Cell(item.text, if (item.worry) worry else body, 14f, ROOM - 14f))
                    paper.gap(3f)
                }
                is Report.Say -> { paper.text(item.text, body); paper.gap(4f) }
                is Report.Table -> paper.table(item)
                is Report.Heading -> { paper.gap(6f); paper.need(34f); paper.text(item.text, sub); paper.gap(3f) }
            }
        }
        charts(paper, charts)
        paper.gap(12f)
        paper.text(report.closing, quiet)

        for ((part, blocks) in answers) for ((i, block) in blocks.withIndex()) {
            paper.gap(if (i == 0) 22f else 12f)
            paper.need(70f)
            if (i == 0) {
                paper.text(tr("Questions and answers: {0}", part), heading)
                paper.gap(3f)
                paper.rule()
                paper.gap(7f)
            }
            paper.text(
                block.title + "   " + tr("{0} answered", block.answered) + if (block.flagged > 0) ", " + tr("{0} worth a look", block.flagged) else "", sub,
            )
            paper.gap(4f)
            block.entries.forEach { entry ->
                val ink = if (entry.flagged) worry else body
                paper.columns(Cell(if (entry.flagged) "!" else "", ink, 0f, 12f), Cell(entry.text, ink, 14f, ROOM - 140f), Cell(entry.answerLabel, ink, ROOM - 118f, 84f), Cell(entry.points.orEmpty(), ink, ROOM - 28f, 28f))
                paper.gap(4f)
            }
        }
        paper.finish()
    }

    /** Only the growth charts, for somebody who asks for nothing else. */
    fun writeCharts(context: Context, childName: String, about: List<Report.Row>, charts: List<GrowthPage>): File {
        val doc = PdfDocument(); val paper = Paper(PdfPages(doc))
        paper.text(tr("Growth charts"), title); paper.gap(4f); paper.text("Poshan · " + stamp("d MMM yyyy, HH:mm"), quiet); paper.gap(8f); paper.rule(); paper.gap(10f)
        about.forEach { paper.row(it) }
        charts(paper, charts, heading = false)
        paper.gap(8f); paper.text(tr("Curves: WHO Child Growth Standards. This is not a diagnosis."), quiet); paper.finish()
        return save(context, childName, "pdf") { doc.writeTo(it) }.also { doc.close() }
    }

    /** Drawn as lines, so that a doctor can enlarge them without losing anything. */
    private fun charts(paper: Paper, charts: List<GrowthPage>, heading: Boolean = true) {
        charts.forEachIndexed { i, page ->
            paper.gap(if (i == 0) 14f else 18f)
            paper.need(CHART + 90f)
            if (i == 0 && heading) { paper.text(tr("Growth charts"), this.heading); paper.gap(3f); paper.rule(); paper.gap(7f) }
            paper.text(page.about, sub); paper.gap(5f)
            paper.picture(CHART) { canvas, area -> page.sheet.draw(canvas, area, .82f) }
            paper.gap(6f); paper.table(page.table, listOf(72f, 92f, 78f, 98f))
        }
    }

    private const val CHART = 268f

    /** @param wide the columns' widths; the last one gets what is left */
    private fun Paper.table(table: Report.Table, wide: List<Float>? = null) {
        val widths = wide?.let { it + (ROOM - it.sum()) } ?: (listOf(128f) + List(table.columns.size - 1) { (ROOM - 128f) / (table.columns.size - 1) })
        fun line(cells: List<String>, ink: TextPaint) {
            columns(*cells.mapIndexed { i, text -> Cell(text, ink, widths.take(i).sum(), widths[i] - 8f) }.toTypedArray())
            gap(3f)
        }
        need(60f)
        line(table.columns, quiet)
        rule()
        gap(4f)
        table.rows.forEachIndexed { n, row -> line(row, if (n in table.worry) worry else body) }
        gap(4f)
    }

    private fun Paper.row(row: Report.Row) {
        val ink = if (row.worry) worry else body
        columns(Cell(row.name, quiet, 0f, 188f), Cell((if (row.worry) "! " else "") + row.value, ink, 196f, ROOM - 196f))
        gap(3f)
    }
}

private fun stamp(pattern: String) = DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault()).format(Instant.now())

/** Writes a report file where the FileProvider can hand it to another app. */
internal fun save(context: Context, childName: String, type: String, write: (java.io.OutputStream) -> Unit): File {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    val safe = childName.trim().replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "_").trim('_').take(24).ifEmpty { "child" }
    return File(dir, "poshan-$safe-${stamp("yyyyMMdd-HHmm")}.$type").apply { outputStream().use(write) }
}
