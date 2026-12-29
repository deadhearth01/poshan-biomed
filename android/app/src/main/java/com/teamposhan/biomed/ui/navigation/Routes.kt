package com.teamposhan.biomed.ui.navigation



object Routes {
    const val LANGUAGE = "language"
    const val GUIDE = "guide"
    const val LOGIN = "login"
    const val LOGIN_CODE = "login_code"

    /** The code from another phone instead of the one from the SMS. */
    const val LOGIN_PHONE = "login_phone"

    /** The six digits that log in on another phone, right without internet. */
    const val YOUR_CODE = "your_code"
    const val CONSENT = "consent"
    const val PERMISSIONS = "permissions"
    const val USER_TYPE = "user_type"
    const val PROFILE_SETUP = "profile_setup"

    /** The signed-in person's own details, shown back to them and editable. */
    const val PROFILE = "profile"

    const val HOME = "home"

    /** The twelve checks from two months to five years, and every visit that was made. */
    const val TIMELINE = "timeline"
    const val CHILD_LIST = "child_list"
    const val CHILD_FORM = "child_form"

    /** The same form, pre-filled, for correcting a child's details after enrolment. */
    const val CHILD_EDIT = "child_edit/{childId}"

    /** Every question and answer for one module of the current assessment. */
    const val MODULE_DETAIL = "module_detail/{module}?visit={visit}"
    const val CHILD_DETAIL = "child_detail/{childId}"

    const val ASSESSMENT_INTRO = "assessment_intro"
    const val CATEGORY_OVERVIEW = "category_overview"
    const val CATEGORY_INTRO = "category_intro/{category}"
    /** [question] with `only` set corrects one answer and returns. */
    const val QUESTION = "question/{category}?only={only}"
    const val CATEGORY_REVIEW = "category_review/{category}"
    const val NUTRITION = "nutrition"

    /** Age-banded feeding-practice questions. */
    const val NUTRITION_QUESTIONS = "nutrition_questions"

    /** One-off household background and risk factors. */
    const val NUTRITION_BACKGROUND = "nutrition_background"

    const val NUTRITION_RESULT = "nutrition_result"
    const val GROWTH = "growth"
    /** The plus button: a weight and height of any day so far. */
    const val MEASURE = "measure"
    const val ASSESSMENT_REVIEW = "assessment_review"
    const val RESULT = "result"

    const val ATTENTION_INTRO = "attention_intro"

    const val ATTENTION_SESSION = "attention_session"
    const val ATTENTION_RESULT = "attention_result"

    /** Module 2's caregiver-report half: early markers from the developmental guide. */
    const val EARLY_MARKERS_INTRO = "early_markers_intro"
    const val EARLY_MARKERS_QUESTIONS = "early_markers_questions"
    const val EARLY_MARKERS_RESULT = "early_markers_result"

    const val VITAMIN_D = "vitamin_d"
    const val IMMUNIZATION = "immunization"
    const val REPORT = "report"

    /** One specific past assessment, opened from the child timeline. */
    const val SESSION_REPORT = "session_report/{sessionId}"

    /** Every calculation the app performs, shown transparently. */
    const val ABOUT = "about"

    /** Full-screen WHO growth chart for one indicator, opened from the report. */
    const val GROWTH_CHART = "growth_chart/{metric}?sample={sample}"

    fun sessionReport(sessionId: String) = "session_report/$sessionId"

    fun growthChart(metric: String, sample: Boolean = false) = "growth_chart/$metric?sample=$sample"

    fun childDetail(childId: String) = "child_detail/$childId"

    fun childEdit(childId: String) = "child_edit/$childId"

    /** @param visit whose answers; without it those of the current visit */
    fun moduleDetail(module: String, visit: String? = null) = "module_detail/$module" + (visit?.let { "?visit=$it" } ?: "")
    fun categoryIntro(category: String) = "category_intro/$category"
    fun question(category: String, only: String? = null) = "question/$category" + (only?.let { "?only=$it" } ?: "")
    fun categoryReview(category: String) = "category_review/$category"
}
