package com.arum.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.arum.audio.ui.ArumWithSplash

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ArumWithSplash(initialBaseUrl = "http://192.168.4.1") { activeBaseUrl ->
                // UI kontrol DSP kamu di sini
            }
        }
    }
}
