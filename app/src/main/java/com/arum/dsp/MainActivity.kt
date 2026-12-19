package com.arum.dsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.exp
import kotlin.math.pow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                ArumDspScreen()
            }
        }
    }
}

@Composable
fun ArumDspScreen() {
    var hostUrl by remember { mutableStateOf("http://192.168.4.1") }
    var gainDb by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Siap terhubung ke ESP32-S3") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "ARUM AUDIO v12.5 Controller",
            style = MaterialTheme.typography.titleLarge
        )

        OutlinedTextField(
            value = hostUrl,
            onValueChange = { hostUrl = it },
            label = { Text("Endpoint DSP (Wi-Fi Hotspot)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Text(text = "Master Gain: ${"%.1f".format(gainDb)} dB")
        Slider(
            value = gainDb,
            onValueChange = { gainDb = it },
            valueRange = -24f..12f
        )

        PeqCurveCanvas(
            gainDb = gainDb,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                DspApi.sendCommand(hostUrl, "/api/gain?db=$gainDb") { ok, msg ->
                    statusText = if (ok) "OK: $msg" else "Gagal: $msg"
                }
            }) {
                Text("Kirim Gain")
            }

            Button(onClick = {
                DspApi.sendCommand(hostUrl, "/api/ping") { ok, msg ->
                    statusText = if (ok) "Online: $msg" else "Offline: $msg"
                }
            }) {
                Text("Cek Koneksi")
            }
        }

        Text(text = statusText, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PeqCurveCanvas(gainDb: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = Color.Gray.copy(alpha = 0.4f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 2f
        )

        val path = Path()
        val steps = 40
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * size.width
            val bell = kotlin.math.exp(-kotlin.math.pow((t - 0.5f) * 5f, 2.0)).toFloat()
            val y = (midY - (gainDb / 12f) * (size.height * 0.35f) * bell)
                .coerceIn(8f, size.height - 8f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = Color(0xFF00BFA5),
            style = Stroke(width = 4f)
        )
    }
}
