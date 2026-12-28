package com.teamposhan.biomed

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.teamposhan.biomed.locale.Phrases
import com.teamposhan.biomed.ui.PoshanApp

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars; every screen applies its own safe-area insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Before any page is drawn. The activity carries the chosen language; it is made anew
        // when that changes.
        Phrases.load(this)
        val container = (application as PoshanApplication).container
        setContent {
            PoshanApp(container)
        }
    }

    override fun onStop() {
        // The system may kill the process any time after this returns.
        (application as PoshanApplication).container.repository.flush()
        super.onStop()
    }
}
