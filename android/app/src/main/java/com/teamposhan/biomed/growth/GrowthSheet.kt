package com.teamposhan.biomed.growth

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.text.tr
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The WHO publishes each indicator as a birth-to-2 and a 2-to-5 sheet. */
enum class ChartBand(val from: Float, val to: Float, val label: String) {
    BIRTH_TO_2(0f, 24f, "Birth to 2 years"),
    TWO_TO_5(24f, 60f, "2 to 5 years"),
    BIRTH_TO_5(0f, 60f, "Birth to 5 years");

    companion object {
        fun forAge(ageMonths: Float): ChartBand = if (ageMonths < 24f) BIRTH_TO_2 else TWO_TO_5

        /** The sheet that shows everything measured so far, and no more empty paper than that needs. */
        fun of(history: List<GrowthPoint>, ageMonths: Float): ChartBand {
            val young = history.any { it.ageMonths < 24f }
            return if (young && (ageMonths >= 24f || history.any { it.ageMonths >= 24f })) BIRTH_TO_5 else forAge(ageMonths)
        }
    }
}

/** A measurement to plot. [day] is when it was taken, where that is known. */
data class GrowthPoint(val ageMonths: Float, val value: Float, val day: Long? = null)

/**
 * Every measurement of one kind, oldest first, so that the chart shows how the child grew and not
 * a single dot: those of the visits, and those added with the plus button.
 */
fun growthHistoryFor(metric: GrowthStandards.Metric, child: ChildProfile, sessions: List<AssessmentSession>): List<GrowthPoint> =
    GrowthLog.of(child, sessions).mapNotNull { entry ->
        val value = GrowthStandards.measuredValue(metric, entry.weightKg, entry.heightCm, entry.muacMm)?.takeIf { it > 0f } ?: return@mapNotNull null
        val age = AgeCalculator.assessmentMonths(child, entry.day)
        if (entry.day < child.dateOfBirthEpochDay || age < GrowthStandards.firstMonth(metric)) null else GrowthPoint(age, value, entry.day)
    }

/** The colours of the sheet, for light and dark. Paper and the shared picture are always light. */
class SheetLook(
    val paper: Int, val ink: Int, val quiet: Int, val grid: Int, val fine: Int, val year: Int,
    val fair: Int, val edge: Int, val far: Int, val middle: Int, val one: Int, val two: Int, val three: Int,
) {
    fun line(sd: Float) = when (abs(sd)) { 0f -> middle; 1f -> one; 2f -> two; else -> three }

    /** The colour of a measurement: how far it is from the middle. */
    fun of(z: Float) = when { abs(z) > 3f -> far(); abs(z) > 2f -> two; abs(z) > 1f -> one; else -> middle }
    private fun far() = if (this === NIGHT) 0xFFFF6B61.toInt() else 0xFFB3140F.toInt()

    companion object {
        val DAY = SheetLook(
            paper = Color.WHITE, ink = 0xFF16302B.toInt(), quiet = 0xFF5E6E6A.toInt(), grid = 0xFFD5DDDA.toInt(), fine = 0xFFECF0EE.toInt(), year = 0xFF93A39E.toInt(),
            fair = 0xFFE2F5E7.toInt(), edge = 0xFFFFF1D3.toInt(), far = 0xFFFFEAE7.toInt(), middle = 0xFF00843D.toInt(), one = 0xFFDB6C12.toInt(), two = 0xFFCF1B47.toInt(), three = 0xFF1D1D1D.toInt(),
        )
        val NIGHT = SheetLook(
            paper = 0xFF16211E.toInt(), ink = 0xFFE7F1EE.toInt(), quiet = 0xFFA3B4AF.toInt(), grid = 0x33FFFFFF, fine = 0x17FFFFFF, year = 0x77FFFFFF,
            fair = 0xFF16372A.toInt(), edge = 0xFF3B3218.toInt(), far = 0xFF41211F.toInt(), middle = 0xFF5BD695.toInt(), one = 0xFFFFAA5C.toInt(), two = 0xFFFF7A9A.toInt(), three = 0xFFF2F2F2.toInt(),
        )
    }
}

/**
 * The WHO growth chart, drawn once for every place it is seen: on the phone, in the PDF, where it
 * stays sharp at any size because it is lines and not a picture, and in the picture that is sent.
 *
 * The zones say what a parent needs, the curves and numbers what a doctor needs: a line for every
 * month and every unit, the WHO's own colours for the curves, and each measurement at its exact
 * place with its value beside it.
 *
 * @param values whether each point carries its number, which needs room
 */
class GrowthSheet(val metric: GrowthStandards.Metric, val sex: Sex, val band: ChartBand, val history: List<GrowthPoint>, private val look: SheetLook = SheetLook.DAY, private val values: Boolean = true) {
    val info = GrowthStandards.info(metric, if (band == ChartBand.TWO_TO_5) 24f else 0f)
    private val rows = GrowthStandards.curve(metric, sex, band.from, band.to)
    private val points = history.filter { it.ageMonths in band.from..band.to }
    private val step = if (band == ChartBand.BIRTH_TO_2) info.youngStep else info.olderStep
    private val low: Float
    private val high: Float

    init {
        // From just under the lowest curve to just over the highest, and wider if the child is outside.
        val lowest = minOf(rows.minOf { GrowthStandards.valueAt(it, -3f) }, points.minOfOrNull { it.value } ?: Float.MAX_VALUE)
        val highest = maxOf(rows.maxOf { GrowthStandards.valueAt(it, 3f) }, points.maxOfOrNull { it.value } ?: 0f)
        low = floor(lowest / step - .15f).coerceAtLeast(0f) * step; high = ceil(highest / step + .15f) * step
    }

    fun z(p: GrowthPoint): Float = GrowthStandards.zFor(metric, sex, p.ageMonths, p.value)
    fun text(value: Float): String = "%.${info.decimals}f".format(value)

    // Where the paper is, set by [draw] and used by the reading under a finger.
    private var u = 1f
    private val plot = RectF()
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private fun x(month: Float) = plot.left + (month - band.from) / (band.to - band.from) * plot.width() * zoom + panX
    private fun y(value: Float) = plot.bottom - (value - low) / (high - low) * plot.height() * zoom + panY
    private fun ink(colour: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = colour; textSize = size * u; textAlign = align; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    private fun stroke(colour: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.STROKE; strokeWidth = width * u; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun fill(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }

    /**
     * @param unit how large one step of text and line is in the canvas's own measure
     * @param grown how much of the child's line is there, for drawing it in
     */
    fun draw(canvas: Canvas, area: RectF, unit: Float, grown: Float = 1f, zoom: Float = 1f, panX: Float = 0f, panY: Float = 0f) {
        u = unit; this.zoom = zoom; this.panX = panX; this.panY = panY
        val numbers = ink(look.quiet, 9.5f)
        val wide = numbers.measureText(tick(high)).coerceAtLeast(numbers.measureText("00"))
        plot.set(area.left + wide + 22 * u, area.top + 8 * u, area.right - 34 * u, area.bottom - 34 * u)
        canvas.drawRoundRect(area, 12 * u, 12 * u, fill(look.paper))
        canvas.save(); canvas.clipRect(plot)
        zones(canvas); grid(canvas); curves(canvas)
        canvas.restore()
        axes(canvas, area)
        canvas.save(); canvas.clipRect(plot.left - 6 * u, plot.top - 6 * u, plot.right + 6 * u, plot.bottom)
        child(canvas, grown)
        canvas.restore()
    }

    /** Green is where most healthy children are; yellow is worth a look; red needs a doctor. */
    private fun zones(canvas: Canvas) {
        canvas.drawColor(look.far)
        for ((sd, colour) in listOf(3f to look.edge, 2f to look.fair)) {
            val path = Path()
            rows.forEachIndexed { i, r -> val at = y(GrowthStandards.valueAt(r, sd)); if (i == 0) path.moveTo(x(r.month), at) else path.lineTo(x(r.month), at) }
            rows.asReversed().forEach { r -> path.lineTo(x(r.month), y(GrowthStandards.valueAt(r, -sd))) }
            path.close(); canvas.drawPath(path, fill(colour))
        }
    }

    private val monthStep get() = if (band == ChartBand.BIRTH_TO_5) 3 else 1

    private fun grid(canvas: Canvas) {
        // The finer lines come when there is room between them, so zooming in reads more exactly.
        val rowHeight = step / (high - low) * plot.height() * zoom; val parts = when { rowHeight > 60 * u -> 10; rowHeight > 26 * u -> 5; rowHeight > 13 * u -> 2; else -> 1 }
        var i = 0
        while (true) { val v = low + i * step / parts; if (v > high + .001f) break; canvas.drawLine(plot.left, y(v), plot.right, y(v), stroke(if (i % parts == 0) look.grid else look.fine, if (i % parts == 0) .8f else .5f)); i++ }
        val monthWidth = plot.width() * zoom / (band.to - band.from)
        var m = band.from
        while (m <= band.to + .001f) {
            val year = m % 12f == 0f
            if (year || m % monthStep == 0f) canvas.drawLine(x(m), plot.top, x(m), plot.bottom, stroke(if (year) look.year else look.grid, if (year) 1.1f else .6f))
            else if (monthWidth > 9 * u) canvas.drawLine(x(m), plot.top, x(m), plot.bottom, stroke(look.fine, .5f))
            m += 1f
        }
    }

    private fun curves(canvas: Canvas) {
        for (sd in listOf(3f, -3f, 2f, -2f, 1f, -1f, 0f)) {
            val path = Path(); rows.forEachIndexed { i, r -> val at = y(GrowthStandards.valueAt(r, sd)); if (i == 0) path.moveTo(x(r.month), at) else path.lineTo(x(r.month), at) }
            canvas.drawPath(path, stroke(look.line(sd), if (sd == 0f) 2f else if (abs(sd) == 1f) .9f else 1.3f))
        }
    }

    private fun axes(canvas: Canvas, area: RectF) {
        canvas.drawRect(plot, stroke(look.year, .9f))
        val left = ink(look.quiet, 9.5f, align = Paint.Align.RIGHT); var last = Float.MAX_VALUE; var i = 0
        while (true) {
            val v = low + i * step; if (v > high + .001f) break
            val at = y(v); if (at in plot.top - 1..plot.bottom + 1 && last - at > 13 * u) { canvas.drawText(tick(v), plot.left - 5 * u, at + 3.3f * u, left); last = at }
            i++
        }
        // The number of each curve at the edge where it ends, kept apart where they come together.
        val end = rows.last(); var above = Float.MAX_VALUE
        for (sd in listOf(-3f, -2f, -1f, 0f, 1f, 2f, 3f)) {
            val at = y(GrowthStandards.valueAt(end, sd)); if (at < plot.top - 4 * u || at > plot.bottom + 4 * u || above - at < 9 * u) continue
            above = at; canvas.drawText(if (sd > 0) "+${sd.toInt()}" else "${sd.toInt()}".replace("-", "−"), plot.right + 5 * u, at + 3.6f * u, ink(look.line(sd), 10.5f, bold = true))
        }
        val centre = ink(look.quiet, 9f, align = Paint.Align.CENTER); val years = ink(look.ink, 10f, bold = true, align = Paint.Align.CENTER); val gap = centre.measureText("00") + 4 * u; var seen = -Float.MAX_VALUE; var m = band.from.toInt()
        while (m <= band.to) {
            val at = x(m.toFloat())
            if (at in plot.left - 1..plot.right + 1) {
                if (m % 12 == 0) canvas.drawText(when (val n = m / 12) { 0 -> tr("Birth"); 1 -> tr("1 year"); else -> tr("{0} years", n) }, at.coerceIn(plot.left + 8 * u, plot.right - 4 * u), plot.bottom + 25 * u, years)
                else if (at - seen > gap && m % monthStep == 0) { canvas.drawText("${m % 12}", at, plot.bottom + 12 * u, centre); seen = at }
            }
            m++
        }
        canvas.save(); val midY = plot.centerY(); canvas.rotate(-90f, area.left + 11 * u, midY); canvas.drawText(info.axisTitle, area.left + 11 * u, midY + 3 * u, ink(look.quiet, 9.5f, align = Paint.Align.CENTER)); canvas.restore()
    }

    private fun child(canvas: Canvas, grown: Float) {
        if (points.isEmpty()) return
        val way = Path(); points.forEachIndexed { i, p -> if (i == 0) way.moveTo(x(p.ageMonths), y(p.value)) else way.lineTo(x(p.ageMonths), y(p.value)) }
        val shown = if (grown >= .999f) way else Path().also { PathMeasure(way, false).run { getSegment(0f, length * grown.coerceIn(0f, 1f), it, true) } }
        // A light edge under the line keeps it apart from the curves it crosses.
        canvas.drawPath(shown, stroke(look.paper, 5f)); canvas.drawPath(shown, stroke(look.ink, 2.2f))
        val latest = points.last(); val lx = x(latest.ageMonths); val ly = y(latest.value)
        for (end in listOf(plot.left to ly, lx to plot.bottom)) canvas.drawLine(lx, ly, end.first, end.second, stroke(look.of(z(latest)), 1f).apply { alpha = 150; pathEffect = DashPathEffect(floatArrayOf(3 * u, 3 * u), 0f) })
        val taken = mutableListOf<RectF>()
        // From the newest back, so that it is the older numbers that give way where room is short.
        for ((n, p) in points.withIndex().reversed()) {
            if (n > (points.lastIndex * grown + .001f)) continue
            val newest = n == points.lastIndex; val px = x(p.ageMonths); val py = y(p.value); val colour = look.of(z(p)); val r = if (newest) 6f else 4f
            if (newest) canvas.drawCircle(px, py, 11 * u * grown, fill(colour).apply { alpha = 45 })
            canvas.drawCircle(px, py, (r + 1.4f) * u, fill(look.paper)); canvas.drawCircle(px, py, r * u, fill(colour)); if (newest) canvas.drawCircle(px, py, 2.1f * u, fill(look.paper))
            if (newest || values) number(canvas, p, px, py, colour, newest, taken)
        }
    }

    /** The value in a small plate beside its point, on whichever side there is room. */
    private fun number(canvas: Canvas, p: GrowthPoint, px: Float, py: Float, colour: Int, newest: Boolean, taken: MutableList<RectF>) {
        val said = text(p.value) + if (newest) " ${info.unit}" else ""; val pen = ink(look.ink, if (newest) 11.5f else 9f, bold = newest); val w = pen.measureText(said) + 10 * u; val h = (if (newest) 18f else 14f) * u
        val box = listOf(0f to -1f, 0f to 1f, 0f to -1.9f, 0f to 1.9f, -1f to 0f, 1f to 0f, 0f to -2.8f, 0f to 2.8f).map { (sx, sy) ->
            val mx = px + sx * (w / 2 + 12 * u); val my = py + sy * (h / 2 + (if (newest) 13 else 9) * u); RectF(mx - w / 2, my - h / 2, mx + w / 2, my + h / 2)
        }
            .firstOrNull { b -> b.left >= plot.left && b.right <= plot.right && b.top >= plot.top && b.bottom <= plot.bottom && taken.none { RectF.intersects(it, b) } && points.none { q -> q !== p && b.contains(x(q.ageMonths), y(q.value)) } } ?: return
        taken += box; canvas.drawRoundRect(box, 5 * u, 5 * u, fill(look.paper).apply { alpha = 235 }); canvas.drawRoundRect(box, 5 * u, 5 * u, stroke(colour, if (newest) 1.2f else .7f)); canvas.drawText(said, box.left + 5 * u, box.centerY() + pen.textSize * .36f, pen)
    }

    // ---- what is under a finger

    fun monthAt(px: Float): Float = (band.from + (px - panX - plot.left) / (plot.width() * zoom) * (band.to - band.from)).coerceIn(maxOf(band.from, GrowthStandards.firstMonth(metric)), band.to)

    /** The measurement near a place on the sheet; never a value in between that nobody measured. */
    fun nearest(px: Float): GrowthPoint? = monthAt(px).let { at -> points.minByOrNull { abs(it.ageMonths - at) }?.takeIf { abs(it.ageMonths - at) <= 2f } }

    fun probe(canvas: Canvas, px: Float) {
        val hit = nearest(px); val at = x(hit?.ageMonths ?: monthAt(px)); canvas.drawLine(at, plot.top, at, plot.bottom, stroke(look.ink, 1.2f).apply { alpha = 150 })
        val lines = if (hit == null) listOf(AgeCalculator.format(monthAt(px).roundToInt().toFloat()) to look.ink, tr("no measurement") to look.quiet)
        else listOf(AgeCalculator.format(hit.ageMonths) to look.ink, "${text(hit.value)} ${info.unit}" to look.ink, "%+.1f SD".format(z(hit)) to look.of(z(hit)))
        hit?.let { canvas.drawCircle(at, y(it.value), 9 * u, stroke(look.ink, 2f)) }
        val pens = lines.mapIndexed { i, (_, c) -> ink(c, 11f, bold = i == 0) }; val w = lines.indices.maxOf { pens[it].measureText(lines[it].first) } + 18 * u; val h = lines.size * 15 * u + 12 * u; val left = if (at + 12 * u + w > plot.right) at - 12 * u - w else at + 12 * u; val box = RectF(left, plot.top + 6 * u, left + w, plot.top + 6 * u + h)
        canvas.drawRoundRect(box, 9 * u, 9 * u, fill(look.paper)); canvas.drawRoundRect(box, 9 * u, 9 * u, stroke(look.year, .9f)); lines.forEachIndexed { i, (text, _) -> canvas.drawText(text, box.left + 9 * u, box.top + 17 * u + i * 15 * u, pens[i]) }
    }

    private fun tick(v: Float) = if (abs(v - v.roundToInt()) < .05f) "${v.roundToInt()}" else "%.1f".format(v)
}
