package io.github.masgzy.miuixdetector

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.masgzy.miuixdetector.ui.DetectorApp
import io.github.masgzy.miuixdetector.ui.DetectorTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DetectorTheme {
                DetectorApp()
            }
        }
    }
}
