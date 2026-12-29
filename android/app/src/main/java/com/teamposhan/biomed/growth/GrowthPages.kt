package com.teamposhan.biomed.growth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.report.Report
import com.teamposhan.biomed.domain.report.save
import com.teamposhan.biomed.text.shortDate
import com.teamposhan.biomed.text.tr
import java.io.File
import kotlin.math.abs

/** What a distance from the middle means, in the words the measuring page uses. */
fun growthWords(z: Float): String = when {
    z < -3f -> tr("Much less than other children of this age")
    z < -2f -> tr("Less than most children of this age")
    z > 2f -> tr("More than most children of this age")
    else -> tr("Like most children of this age")
}

/** "-2.6 SD", and never "-0.0". */
fun sdText(z: Float): String = if (abs(z) < .05f) "0.0 SD" else "%+.1f SD".format(z)

/** One chart with every number that is on it, for paper. */
class GrowthPage(val sheet: GrowthSheet, val about: String, val table: Report.Table)

/** A page for each kind of measurement the child has. Put together on the main thread, for the words. */
fun growthPages(child: ChildProfile, sessions: List<AssessmentSession>): List<GrowthPage> = GrowthStandards.Metric.entries.mapNotNull { metric -> growthPage(child, metric, growthHistoryFor(metric, child, sessions)) }

fun growthPage(child: ChildProfile, metric: GrowthStandards.Metric, history: List<GrowthPoint>): GrowthPage? {
    val last = history.lastOrNull() ?: return null
    val sheet = GrowthSheet(metric, child.sex, ChartBand.of(history, last.ageMonths), history)
    val table = Report.Table(
        listOf(tr("Date"), tr("Age"), sheet.info.axisTitle, tr("Distance from average"), tr("Meaning")),
        history.asReversed().map { p -> listOf(p.day?.let { shortDate(it) }.orEmpty(), p.day?.let { AgeCalculator.real(child, it) } ?: AgeCalculator.format(p.ageMonths), sheet.text(p.value), sdText(sheet.z(p)), growthWords(sheet.z(p))) },
        history.asReversed().indices.filter { abs(sheet.z(history.asReversed()[it])) > 2f }.toSet(),
    )
    return GrowthPage(sheet, "${sheet.info.title} · ${tr(sheet.band.label)} · ${if (child.sex == Sex.FEMALE) tr("Girl") else if (child.sex == Sex.MALE) tr("Boy") else tr("Other")}", table)
}

/**
 * The chart as a picture for a message: who, the chart, the last measurements with their meaning,
 * and where the curves are from. Large enough to zoom into on another phone.
 */
fun growthPicture(context: Context, child: ChildProfile, page: GrowthPage): File {
    val w = 1600; val rows = page.table.rows.take(6); val rowsAt = 1290f; val h = (rowsAt + 74 + rows.size * 58 + 120).toInt(); val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bitmap); val look = SheetLook.DAY
    fun pen(size: Float, colour: Int = look.ink, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textSize = size; color = colour; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    fun fit(text: String, p: TextPaint, room: Float) = TextUtils.ellipsize(text, p, room, TextUtils.TruncateAt.END).toString()
    c.drawColor(0xFFF4FAF7.toInt()); c.drawRect(0f, 0f, w.toFloat(), 14f, Paint().apply { color = 0xFF0E6B5C.toInt() })
    pen(60f, bold = true).let { c.drawText(fit(child.name, it, w - 160f), 80f, 112f, it) }; pen(36f, look.quiet).let { c.drawText(fit("${page.about} · ${AgeCalculator.real(child)}", it, w - 160f), 80f, 170f, it) }
    page.sheet.draw(c, RectF(60f, 210f, w - 60f, 1210f), 2.9f)
    val at = floatArrayOf(80f, 330f, 760f, 1010f, 1010f); val widths = floatArrayOf(240f, 420f, 240f, 0f, 510f)
    // The distance in SD is on the chart; in a message its meaning is what matters.
    fun line(cells: List<String>, y: Float, p: TextPaint) = cells.forEachIndexed { i, text -> if (widths[i] > 0) c.drawText(fit(text, p, widths[i]), at[i], y, p) }
    line(page.table.columns, rowsAt, pen(28f, look.quiet, true)); rows.forEachIndexed { i, row -> val y = rowsAt + 66 + i * 58; if (i % 2 == 0) c.drawRoundRect(RectF(60f, y - 40, w - 60f, y + 18), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }); line(row, y, pen(32f, if (i in page.table.worry) look.two else look.ink, i in page.table.worry)) }
    pen(26f, look.quiet).let { c.drawText(fit("Poshan · " + tr("Curves: WHO Child Growth Standards. This is not a diagnosis."), it, w - 160f), 80f, h - 44f, it) }
    return save(context, child.name, "png") { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.also { bitmap.recycle() }
}
