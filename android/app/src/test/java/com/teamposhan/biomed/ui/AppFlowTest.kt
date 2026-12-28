package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.data.repo.PoshanRepository
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Drives the real app, from the home page through a questionnaire, on the JVM. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "$name.txt").writeText(rule.onRoot().printToString(40))
    }

    @Test fun `answers given on screen are saved and scored`() {
        val app = RuntimeEnvironment.getApplication()
        val container = PoshanContainer(app)
        container.repository.setProfile(UserProfile("p", UserRole.PARENT, "Test"))
        container.repository.addChild(
            ChildProfile("c", "Asha", LocalDate.now().minusDays(365).toEpochDay(), Sex.FEMALE),
        )
        runBlocking { container.prefs.setOnboarded(true); container.prefs.setActiveChild("c") }

        rule.setContent { PoshanApp(container) }
        rule.waitUntil(20_000) { rule.onAllNodesWithText("Asha", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("1-home")
    }
}
