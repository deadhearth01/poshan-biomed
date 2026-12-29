package com.teamposhan.biomed

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import com.teamposhan.biomed.locale.Phrases
import com.teamposhan.biomed.ui.PoshanApp
import com.teamposhan.biomed.ui.dev.DeveloperDoor
import com.teamposhan.biomed.ui.dev.Shake

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars; every screen applies its own safe-area insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Before any page is drawn. The activity carries the chosen language; it is made anew
        // when that changes.
        Phrases.load(this)
        val app = application as PoshanApplication
        setContent {
            val developing by app.developer.on.collectAsState()
            if (BuildConfig.DEV_TOOLS) DeveloperDoor(app.developer)
            // Two apps that share nothing but the code.
            key(developing) { PoshanApp(if (developing) app.practice else app.container, developer = app.developer.takeIf { BuildConfig.DEV_TOOLS }, updates = true) }
        }
    }

    private val shake by lazy { Shake(this) { (application as PoshanApplication).developer.shaken.value = true } }

    override fun onResume() {
        super.onResume()
        if (BuildConfig.DEV_TOOLS) shake.start()
    }

    override fun onPause() {
        if (BuildConfig.DEV_TOOLS) shake.stop()
        super.onPause()
    }

    override fun onStop() {
        // The system may kill the process any time after this returns.
        val app = application as PoshanApplication
        app.container.repository.flush()
        if (app.developer.on.value) app.practice.repository.flush()
        super.onStop()
    }
}
