package com.teamposhan.biomed.domain.risk

import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.CompositeRisk
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.MuacBand
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.VitaminDResult
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.milestones.RedFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositeRiskTest {

    private val perfect = DevelopmentalQuotient(12f, 12f, 100f)

    private fun cats(vararg status: DomainStatus) =
        status.mapIndexed { i, s -> CategoryResult(AssessmentCategory.entries[i], status = s) }

    private fun compute(
        categories: List<CategoryResult> = cats(DomainStatus.ON_TRACK),
        flags: List<RedFlag> = emptyList(),
        growth: GrowthZ? = null,
        muac: MuacBand = MuacBand.NOT_APPLICABLE,
        attention: AttentionResult? = null,
        vitD: VitaminDResult? = null,
        overdue: Float = 0f,
    ): CompositeRisk = CompositeRiskEngine.compute(categories, flags, perfect, growth, attention, vitD, overdue, muac)

    @Test fun `nothing wrong is on track with zero risk`() {
        val r = compute(growth = GrowthZ(0f, 0f, 0f))
        assertEquals(RiskBand.ON_TRACK, r.band)
        assertEquals(0f, r.overall, 0f)
        assertTrue(r.referrals.isEmpty())
    }

    @Test fun `any red flag is priority`() =
        assertEquals(RiskBand.PRIORITY, compute(flags = MilestoneBank.redFlags.take(1)).band)

    @Test fun `delays escalate`() {
        assertEquals(RiskBand.MONITOR, compute(cats(DomainStatus.CONCERN)).band)
        val one = compute(cats(DomainStatus.DELAYED))
        assertEquals(RiskBand.REVIEW, one.band)
        assertEquals(listOf("Physiotherapy referral"), one.referrals)
        assertEquals(RiskBand.PRIORITY, compute(cats(DomainStatus.DELAYED, DomainStatus.DELAYED)).band)
    }

    @Test fun `undernutrition by z-score is reviewed and referred`() {
        val r = compute(growth = GrowthZ(-2.4f, -1f, -1f))
        assertEquals(RiskBand.REVIEW, r.band)
        assertEquals(1, r.referrals.size)
    }

    @Test fun `severe malnutrition on the arm tape counts even when the z-scores look fine`() {
        val normal = GrowthZ(-1f, -0.5f, -1f)
        val sam = compute(growth = normal, muac = MuacBand.SAM)
        assertEquals(RiskBand.REVIEW, sam.band)
        assertEquals(1f, sam.growthScore, 0f)
        assertTrue(sam.referrals.any { "Nutrition Rehabilitation" in it })
        assertEquals(RiskBand.REVIEW, compute(growth = normal, muac = MuacBand.MAM).band)
        assertEquals(RiskBand.ON_TRACK, compute(growth = normal, muac = MuacBand.NORMAL).band)
    }

    @Test fun `severe overweight counts even when height is ordinary`() =
        assertEquals(RiskBand.MONITOR, compute(growth = GrowthZ(2.8f, 0f, 3.4f)).band)

    @Test fun `being tall is not a risk`() =
        assertEquals(RiskBand.ON_TRACK, compute(growth = GrowthZ(1f, 3.5f, 0f)).band)

    @Test fun `attention from the version that could not tell left from right never contributes`() {
        assertEquals(RiskBand.ON_TRACK, compute(attention = AttentionResult(band = RiskBand.PRIORITY, inconclusive = false)).band)
    }

    @Test fun `inconclusive attention never contributes`() {
        val poor = AttentionResult(engine = 1, band = RiskBand.PRIORITY, inconclusive = true)
        assertEquals(RiskBand.ON_TRACK, compute(attention = poor).band)
        assertEquals(RiskBand.REVIEW, compute(attention = poor.copy(inconclusive = false)).band)
    }

    @Test fun `overall stays within zero and one`() {
        val worst = compute(
            cats(DomainStatus.DELAYED, DomainStatus.DELAYED), MilestoneBank.redFlags, GrowthZ(-5f, -5f, -5f),
            MuacBand.SAM, AttentionResult(engine = 1, band = RiskBand.PRIORITY, inconclusive = false),
            VitaminDResult(9, RiskBand.PRIORITY), 5f,
        )
        assertEquals(1f, worst.overall, 0.001f)
        assertEquals(RiskBand.PRIORITY, worst.band)
    }
}
