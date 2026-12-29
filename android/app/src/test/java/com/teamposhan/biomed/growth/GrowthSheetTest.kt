package com.teamposhan.biomed.growth

import com.teamposhan.biomed.domain.scoring.Scoring
import com.teamposhan.biomed.domain.report.ReportBuilder
import com.teamposhan.biomed.domain.report.AnswerTranscript
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AssessmentAnswer
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.report.PdfReportWriter
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class GrowthSheetTest {
    private val born = LocalDate.now().minusMonths(30)
    private fun child(vararg m: Triple<Int, Float, Float>) = ChildProfile("c", "Lakshmi", born.toEpochDay(), Sex.FEMALE, createdAt = 0, measurements = m.map { (months, kg, cm) -> Measured(born.plusMonths(months.toLong()).toEpochDay(), kg, cm) })
    private val lakshmi = child(Triple(2, 5.0f, 57f), Triple(6, 6.6f, 64f), Triple(9, 7.2f, 67f), Triple(12, 7.6f, 70f), Triple(18, 8.3f, 75f), Triple(24, 9.0f, 79f), Triple(30, 9.4f, 81.5f))

    private fun keep(name: String, bitmap: Bitmap) { System.getenv("POSHAN_SHOTS")?.let { File(it, "$name.png").outputStream().use { o -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, o) } } }

    @Test fun `each point is drawn exactly where its age and value are`() {
        // One measurement right on the middle curve at one year: the pixel there has the point's colour.
        val m = GrowthStandards.lmsAt(GrowthStandards.Metric.WEIGHT_FOR_AGE, Sex.FEMALE, 12f).m
        val sheet = GrowthSheet(GrowthStandards.Metric.WEIGHT_FOR_AGE, Sex.FEMALE, ChartBand.BIRTH_TO_2, listOf(GrowthPoint(12f, m)))
        assertEquals(0f, sheet.z(GrowthPoint(12f, m)), 0.001f)
        val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888); sheet.draw(Canvas(b), RectF(0f, 0f, 1200f, 900f), 2.5f)
        // The age under a place on the sheet is found again from that place.
        val at = (0 until 1200).minByOrNull { kotlin.math.abs(sheet.monthAt(it.toFloat()) - 12f) }!!
        val column = (0 until 900).filter { b.getPixel(at + 9, it) == SheetLook.DAY.middle }
        assertTrue("the point is not on the line of one year", column.size > 10)
        assertEquals(12f, sheet.nearest(at.toFloat())!!.ageMonths, 0f)
        assertNull(sheet.nearest(at + 300f))
    }

    @Test fun `the whole way from birth is on one sheet`() {
        val history = growthHistoryFor(GrowthStandards.Metric.WEIGHT_FOR_AGE, lakshmi, emptyList())
        assertEquals(7, history.size)
        assertEquals(ChartBand.BIRTH_TO_5, ChartBand.of(history, 30f))
        assertEquals(ChartBand.BIRTH_TO_2, ChartBand.of(history.take(3), 9f))
        assertEquals(ChartBand.TWO_TO_5, ChartBand.of(history.takeLast(1), 30f))
        for ((name, look) in listOf("day" to SheetLook.DAY, "night" to SheetLook.NIGHT)) for (metric in GrowthStandards.Metric.entries.take(3)) {
            val b = Bitmap.createBitmap(1000, 760, Bitmap.Config.ARGB_8888); val h = growthHistoryFor(metric, lakshmi, emptyList())
            GrowthSheet(metric, Sex.FEMALE, ChartBand.of(h, 30f), h, look).draw(Canvas(b), RectF(0f, 0f, 1000f, 760f), 2.6f); keep("sheet-$name-${metric.name}", b)
        }
    }

    @Test fun `the shared picture holds the chart and its numbers`() {
        val context = RuntimeEnvironment.getApplication()
        val pages = growthPages(lakshmi, emptyList())
        assertEquals("no arm chart for a child whose arm was never measured", 3, pages.size)
        assertEquals(7, pages.first().table.rows.size)
        assertEquals("9.4", pages.first().table.rows.first()[2])
        val picture = growthPicture(context, lakshmi, pages.first())
        BitmapFactory.decodeFile(picture.path).let { assertEquals(1600, it.width); keep("sheet-shared", it) }
    }

    /** The PDF of Android cannot be opened in a test, so its pages are drawn on pictures instead. */
    @Test fun `the report on paper has the charts, the points and nothing over the edge`() {
        val visit = AssessmentSession(
            "s", "c", ageMonthsAtAssessment = 30f, startedAt = System.currentTimeMillis(), growth = GrowthMeasurement(weightKg = 9.4f, heightCm = 81.5f), growthZ = GrowthStandards.z(Sex.FEMALE, 30f, 9.4f, 81.5f, null),
            answers = MilestoneBank.asked(30f).mapIndexed { i, q -> AssessmentAnswer(q.id, q.category, ResponseType.entries[if (i % 5 == 0) i / 5 % 4 else 0]) },
        ).let { it.copy(categoryResults = Scoring.evaluate(30f, 30f, it.answers).categories, dq = Scoring.evaluate(30f, 30f, it.answers).dq) }
        val drawn = mutableListOf<Bitmap>()
        PdfReportWriter.draw(
            object : PdfReportWriter.Pages {
                override fun next(number: Int) = Bitmap.createBitmap(PdfReportWriter.WIDTH * 2, PdfReportWriter.HEIGHT * 2, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); drawn += it }.let { Canvas(it).apply { scale(2f, 2f) } }
                override fun done() = Unit
            },
            ReportBuilder.report(lakshmi, visit), AnswerTranscript.all(lakshmi, visit), growthPages(lakshmi, listOf(visit)),
        )
        drawn.forEachIndexed { i, b -> keep("paper-$i", b) }
        assertTrue("${drawn.size} pages", drawn.size in 4..14)
        for (b in drawn) for (y in 0 until b.height step 7) { assertEquals(android.graphics.Color.WHITE, b.getPixel(8, y)); assertEquals(android.graphics.Color.WHITE, b.getPixel(b.width - 8, y)) }
    }
}
