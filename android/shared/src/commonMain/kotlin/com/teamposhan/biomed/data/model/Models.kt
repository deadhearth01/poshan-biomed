package com.teamposhan.biomed.data.model

import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.text.nowMillis
import kotlinx.serialization.Serializable

@Serializable
enum class Sex { MALE, FEMALE, OTHER }

@Serializable
enum class UserRole { PARENT, ANGANWADI_WORKER, HEALTHCARE_FACILITY, ADMIN }

@Serializable
enum class AssessmentCategory {
    GROSS_MOTOR,
    FINE_MOTOR,
    COMMUNICATION,
    SOCIAL_EMOTIONAL,
    NUTRITION,
}

/**
 * @param score the points a milestone gets for this answer; stated here once
 * @param counts false for "Not sure", which is no points and no missing points either: it is left
 *   out of every score and shown on its own. It used to count as nought, and a parent who had
 *   simply not looked made a child seem behind.
 */
@Serializable
enum class ResponseType(val score: Float, val counts: Boolean = true) {
    /** Yes: the child does this. */
    YES_OBSERVED(1f),

    /** Sometimes, or only just starting. */
    MAYBE(0.5f),

    /** Not yet. */
    NOT_YET(0f),

    /** The parent cannot say. */
    NOT_SURE(0f, counts = false);

    /** The milestone is known not to be there, or not securely. */
    val isConcern: Boolean get() = counts && score < 1f
}

@Serializable
enum class EvidenceSource { OBSERVATION, CAREGIVER_REPORT }

@Serializable
enum class DomainStatus { ON_TRACK, CONCERN, DELAYED, NOT_ASSESSED }

@Serializable
enum class RiskBand { ON_TRACK, MONITOR, REVIEW, PRIORITY }

@Serializable
enum class SessionStatus { DRAFT, COMPLETED, SYNCED }

@Serializable
enum class AttentionTaskType { PREFERENTIAL_LOOKING, RESPONSE_TO_NAME, DISENGAGEMENT, GENERAL_MOVEMENT }

@Serializable
data class UserProfile(
    val id: String,
    val role: UserRole,
    val displayName: String = "",
    val phone: String = "",
    val relationship: String = "",
    val location: String = "",
    /**
     * Coordinates of the last successful location fix.
     *
     * Kept alongside the human-readable location because the sun-window calculation needs a
     * latitude, and India spans 8 to 37 degrees north — far too wide to assume one.
     */
    val latitude: Double? = null,
    val longitude: Double? = null,
    val anganwadiName: String = "",
    val anganwadiCode: String = "",
    val facilityName: String = "",
    val hfrId: String = "",
    val employeeId: String = "",
    val isGuest: Boolean = true,
    val createdAt: Long = nowMillis(),

    /**
     * A doctor or health worker the parent chooses to send reports to.
     *
     * Entered by the parent, stored on this device only, and used for nothing except
     * addressing a message the parent themselves sends. The app never contacts this number
     * on its own — an app that silently messages a clinician about a child would be sharing
     * health data without anyone deciding to.
     */
    val doctorName: String = "",
    val doctorPhone: String = "",
)

@Serializable
data class ChildProfile(
    val id: String,
    val name: String,
    val dateOfBirthEpochDay: Long,
    val sex: Sex,
    val bornPremature: Boolean = false,
    val gestationalAgeWeeks: Int? = null,
    val parentName: String = "",
    val parentMobile: String = "",
    val village: String = "",
    /** Baseline anthropometry captured when the child profile is created. */
    val baselineWeightKg: Float? = null,
    val baselineHeightCm: Float? = null,
    val baselineMuacMm: Float? = null,
    val createdByRole: UserRole = UserRole.PARENT,
    val createdAt: Long = nowMillis(),
    /**
     * One-off nutrition background and risk factors, keyed by question id.
     *
     * Stored on the child because these describe circumstances — birth order, household
     * water, maternal education — that do not change between a 9-month and a 12-month
     * visit.
     */
    val nutritionBackground: Map<String, ResponseType> = emptyMap(),
    /** Weights and heights written down between the checks, or for a day before the app; see GrowthLog. */
    val measurements: List<Measured> = emptyList(),
)

/** A weight and height of one day. */
@Serializable
data class Measured(
    val day: Long,
    val weightKg: Float? = null,
    val heightCm: Float? = null,
    val muacMm: Float? = null,
    val addedAt: Long = nowMillis(),
)

@Serializable
data class AssessmentAnswer(
    val questionId: String,
    val category: AssessmentCategory,
    val response: ResponseType? = null,
    val evidence: EvidenceSource = EvidenceSource.OBSERVATION,
    val updatedAt: Long = nowMillis(),
) {
    val isConcern: Boolean
        get() = response == ResponseType.NOT_YET
    val isUnresolved: Boolean
        get() = response == null
}

@Serializable
data class GrowthMeasurement(
    val dateMillis: Long = nowMillis(),
    val weightKg: Float? = null,
    val heightCm: Float? = null,
    /** Mid-upper arm circumference in millimetres (WHO/India community screening). */
    val muacMm: Float? = null,
)

/** MUAC-based acute malnutrition classification (6–59 months). */
@Serializable
enum class MuacBand { NORMAL, MAM, SAM, NOT_APPLICABLE }

@Serializable
data class GrowthFinding(
    val label: String,
    val detail: String,
    val severity: DomainStatus,
)

@Serializable
data class GrowthZ(
    val weightForAge: Float? = null,
    val heightForAge: Float? = null,
    val bmiForAge: Float? = null,
    /** Arm circumference-for-age z; MUAC is also read against the fixed 115/125 mm cut-offs. */
    val muacForAge: Float? = null,
) {
    val worst: Float?
        get() = listOfNotNull(weightForAge, heightForAge, bmiForAge).minOrNull()
}

@Serializable
data class NutritionData(
    val feedingStatus: String = "",
    val foodGroups: List<String> = emptyList(),
    val mealsPerDay: Int? = null,
    val supplements: List<String> = emptyList(),
    val feedingDifficulty: Boolean = false,
    val recentIllness: Boolean = false,
    val foodAccessConcern: Boolean = false,
    val dietaryDiversityScore: Int = 0,
)

/** Eyes, head and lips through one watching game, one number a second. [UNSEEN] where it could not be measured. */
@Serializable
data class MovementTrack(
    /** Where on the screen, in hundredths of its width; a little under 0 or over 100 is beside it. */
    val eyesAcross: List<Int> = emptyList(),
    /** Degrees; positive is to the right as the phone sees it. */
    val headTurn: List<Int> = emptyList(),
    val headNod: List<Int> = emptyList(),
    /** Hundredths of the gap between the eyes. */
    val lipsOpen: List<Int> = emptyList(),
    val smile: List<Int> = emptyList(),
    val scenes: List<Mark> = emptyList(),
) {
    @Serializable
    data class Mark(val kind: String, val at: Int)

    val seconds: Int get() = eyesAcross.size

    companion object {
        const val UNSEEN = -999
        const val LEARNING = "LEARNING"
    }
}

@Serializable
data class AttentionResult(
    val taskType: AttentionTaskType = AttentionTaskType.PREFERENTIAL_LOOKING,
    val validFrameRatio: Float = 0f,
    val onScreenRatio: Float = 0f,
    val socialAttentionRatio: Float = 0f,
    val blinkRatePerMin: Float = 0f,
    val disengagementLatencyMs: Float? = null,
    val responseToNameRatio: Float? = null,
    val engagementIndex: Float = 0f,
    val band: RiskBand = RiskBand.ON_TRACK,
    val inconclusive: Boolean = true,
    val durationMs: Long = 0L,

    // ---- probes that were being computed and then discarded -----------------
    //
    // The recorder produces all of these; the conversion to this class simply did not carry
    // them, so three probes' worth of work was thrown away at the last step — run on the
    // child, scored, and never stored or reported. Every field defaults, so older records
    // deserialize unchanged.

    /**
     * Joint attention: share of gaze-following trials where the first fixation landed on the
     * cued side. Three trials run in every band and none of it reached the record.
     */
    val gazeFollowRatio: Float? = null,
    val gazeFollowLatencyMs: Float? = null,

    /**
     * Share of pair-trial looking time on the geometric side.
     *
     * Not merely the complement of [socialAttentionRatio]: time looking at neither side is
     * excluded from both, so the pair does not sum to 1. This is the GeoPref-style contrast
     * and is the half of the pair with published discriminative validity.
     */
    val geometricPreference: Float = 0f,

    /** Response-to-name latency, previously kept only as a ratio. */
    val responseToNameLatencyMs: Float? = null,

    /** Share of disengagement trials where the child shifted at all. */
    val disengagementRatio: Float? = null,

    // ---- smooth pursuit, from the drawn moving target -----------------------
    /** Correlation between gaze and the drawn target's known position. */
    val pursuitCorrelation: Float? = null,
    /** Share of samples with gaze within the on-target radius. */
    val pursuitTrackingFraction: Float? = null,

    // ---- data quality, needed to know whether any of the above is worth reading ----
    /** Overall trustworthiness of this session's data, 0..1. */
    val confidence: Float = 0f,
    /** Trials that met the usable-frames gate, and how many were attempted. */
    val validTrialCount: Int = 0,
    val seenTrialCount: Int = 0,

    /** Sustained attention across the session. */
    val sustainedAttention: Float = 0f,
    /** Mean fixation duration, a basic index of how settled the looking was. */
    val meanFixationMs: Long = 0L,
    val longestFixationMs: Long = 0L,
    /** Head angular travel per second — high values mean a restless or moving child. */
    val headMovementRate: Float = 0f,

    // ---- touch task ---------------------------------------------------------
    /** The bubble game ran and its results were discarded. */
    val touchTargetsShown: Int = 0,
    val touchTargetsPopped: Int = 0,
    val meanTouchLatencyMs: Long? = null,

    // ---- calibrated gaze engine ---------------------------------------------
    /**
     * Which engine measured this. 0 is the first one, which was never calibrated: tested on
     * photographs of real people it called nearly every look "centre", so its left and right
     * shares must not be shown or compared.
     */
    val engine: Int = 0,
    /** Looking time on people as a share of people and patterns. Null when not measured. */
    val peopleShare: Float? = null,
    val speakerShare: Float? = null,
    val cuesFollowed: Int = 0,
    val cuesSeen: Int = 0,
    val namesAnswered: Int = 0,
    val namesCalled: Int = 0,
    val shiftDelayMs: Float? = null,
    val glideMatch: Float? = null,
    /** NOTHING_NOTED, WATCH, ASK, NOT_ENOUGH or RECORD_ONLY; see Reading.Outcome. */
    val outcome: String = "",
    /** Topics that stood out: PEOPLE, TALKERS, FOLLOWING, NAME, FACING; see Reading.Topic. */
    val standsOut: List<String> = emptyList(),
    val calibration: String = "",
    val errorDegrees: Float? = null,
    val framesPerSecond: Float = 0f,
    val distanceCm: Float? = null,

    // ---- the face: while watching people, and while watching things ----------
    val facingPeople: Float? = null,
    val facingThings: Float? = null,
    val blinksPeople: Float? = null,
    val blinksThings: Float? = null,
    val headMovePeople: Float? = null,
    val headMoveThings: Float? = null,
    val smilingPeople: Float? = null,
    val interestedPeople: Float? = null,

    // ---- the games played with a finger --------------------------------------
    val bubbleMissMm: Float? = null,
    val butterflyMissMm: Float? = null,
    val butterflyTouching: Float? = null,

    /** The advanced view was open, which children look at, so the session is not judged. */
    val advancedView: Boolean = false,

    // ---- how the eyes, head and lips moved -----------------------------------
    /** Looks from one place to another, a minute. */
    val looksPerMinute: Float? = null,
    /** Degrees a second. */
    val headSpeed: Float? = null,
    val lipsMovingPeople: Float? = null,
    val lipsMovingThings: Float? = null,
    /** A child who had looked away, called back by the phone: by name, and by other sounds. */
    val backToName: Int = 0,
    val nameCalls: Int = 0,
    val backToSound: Int = 0,
    val soundCalls: Int = 0,
    /** Second by second. Stays on the phone; too long for the backup. */
    val movement: MovementTrack? = null,
) {
    /** Whether left and right mean anything in this record. */
    val calibrated: Boolean get() = engine >= 1
}

@Serializable
data class VitaminDResult(
    val score: Int = 0,
    val band: RiskBand = RiskBand.ON_TRACK,
    val factors: List<String> = emptyList(),
)

@Serializable
data class CategoryResult(
    val category: AssessmentCategory,
    val answered: Int = 0,
    val total: Int = 0,
    val concerns: Int = 0,
    val status: DomainStatus = DomainStatus.NOT_ASSESSED,
    val redFlags: List<String> = emptyList(),
    /**
     * Milestones from age bands the child has already passed that are still not achieved.
     * These are the delay signal: a 5-month skill missing at 11 months matters far more
     * than one the child is only just due to reach.
     */
    val missedEarlier: List<String> = emptyList(),
    /** The oldest band label containing a miss, for "delayed since ..." messaging. */
    val earliestMissBand: String? = null,
)

@Serializable
data class DevelopmentalQuotient(
    val developmentalAgeMonths: Float = 0f,
    val chronologicalAgeMonths: Float = 0f,
    val dq: Float = 0f,
    /** Age the questions were chosen for: corrected for preterm children. 0 in older records. */
    val assessedAgeMonths: Float = 0f,
) {
    /** The age the quotient compares against. */
    val referenceAgeMonths: Float
        get() = if (assessedAgeMonths > 0f) assessedAgeMonths else chronologicalAgeMonths
}

@Serializable
data class CompositeRisk(
    val devScore: Float = 0f,
    val growthScore: Float = 0f,
    val attentionScore: Float = 0f,
    val vitaminDScore: Float = 0f,
    val immunizationScore: Float = 0f,
    val overall: Float = 0f,
    val band: RiskBand = RiskBand.ON_TRACK,
    val reasons: List<String> = emptyList(),
    val referrals: List<String> = emptyList(),
)

@Serializable
data class AssessmentSession(
    val id: String,
    val childId: String,
    val startedAt: Long = nowMillis(),
    val completedAt: Long? = null,
    val ageMonthsAtAssessment: Float = 0f,
    val correctedAgeMonths: Float? = null,
    val answers: List<AssessmentAnswer> = emptyList(),
    val growth: GrowthMeasurement? = null,
    val growthZ: GrowthZ? = null,
    val nutrition: NutritionData? = null,
    val attention: AttentionResult? = null,
    val vitaminD: VitaminDResult? = null,
    val givenVaccines: List<String> = emptyList(),
    val dq: DevelopmentalQuotient? = null,
    /**
     * Module 2's caregiver-reported early markers, keyed by question id.
     *
     * Kept alongside the camera result rather than inside it: the two halves of module 2
     * are answered at different moments and either can be completed without the other.
     */
    val markerAnswers: Map<String, ResponseType> = emptyMap(),
    /**
     * Nutrition feeding-practice answers for this visit, keyed by question id.
     *
     * The background risk factors live on [ChildProfile] instead: they describe the
     * household rather than the visit, and re-asking them every few months would waste the
     * caregiver's patience on answers the app already holds.
     */
    val nutritionAnswers: Map<String, ResponseType> = emptyMap(),
    /** Vitamin D sign checks and counselling answers, keyed by question id. */
    val vitaminDAnswers: Map<String, ResponseType> = emptyMap(),
    /** Whether the infant is actually receiving the recommended daily drops. */
    val prophylaxisStatus: String = "NOT_ASKED",
    /**
     * Individual Typology Angle from the skin-tone camera reading, in degrees.
     *
     * A melanin proxy, used only to scale suggested sun-exposure time. It is explicitly not
     * a vitamin D level and must never be reported as one.
     */
    val skinItaDegrees: Double? = null,
    /** The urine test with the photometer, as measured; null when it was not done. */
    val urineTest: UrineTest? = null,
    val categoryResults: List<CategoryResult> = emptyList(),
    val composite: CompositeRisk? = null,
    val status: SessionStatus = SessionStatus.DRAFT,
    val assessorRole: UserRole = UserRole.PARENT,
) {
    fun answerFor(questionId: String): AssessmentAnswer? = answers.firstOrNull { it.questionId == questionId }

    val answeredCount: Int
        get() = answers.count { it.response != null }
}
