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
    var channel by remember { mutableStateOf("MAIN") }
    var muted by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Siap") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("ARUM AUDIO DSP Controller", style = MaterialTheme.typography.titleLarge)

        OutlinedTextField(
            value = hostUrl,
            onValueChange = { hostUrl = it },
            label = { Text("ESP32-S3 Host URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Channel: $channel | Gain: ${"%.1f".format(gainDb)} dB")

        Slider(
            value = gainDb,
            onValueChange = { gainDb = it },
            valueRange = -12f..12f,
            modifier = Modifier.fillMaxWidth()
        )

        PeqCurveCanvas(
            gainDb = gainDb,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                DspApi.sendCommand(
                    hostUrl,
                    "/api/gain",
                    mapOf("ch" to channel, "db" to "%.1f".format(gainDb))
                ) { ok, msg ->
                    statusText = if (ok) "OK: $msg" else "Gagal: $msg"
                }
            }) {
                Text("Kirim Gain")
            }

            Button(onClick = {
                DspApi.sendCommand(hostUrl, "/api/ping") { ok, msg ->
                    statusText = if (ok) "Ping OK: $msg" else "Gagal: $msg"
                }
            }) {
                Text("Cek Koneksi")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("MAIN", "SUB", "AUX").forEach { ch ->
                Button(onClick = {
                    channel = ch
                    DspApi.sendCommand(hostUrl, "/api/dsp", mapOf("ch" to ch)) { ok, msg ->
                        statusText = if (ok) "CH $ch: $msg" else "Gagal: $msg"
                    }
                }) {
                    Text(ch)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                muted = !muted
                DspApi.sendCommand(
                    hostUrl,
                    "/api/dsp",
                    mapOf("ch" to channel, "mute" to if (muted) "1" else "0")
                ) { ok, msg ->
                    statusText = if (ok) "Mute=$muted: $msg" else "Gagal: $msg"
                }
            }) {
                Text(if (muted) "Unmute" else "Mute")
            }

            Button(onClick = {
                DspApi.sendCommand(
                    hostUrl,
                    "/api/dsp",
                    mapOf("ch" to channel, "hpf" to "80", "lpf" to "16000")
                ) { ok, msg ->
                    statusText = if (ok) "X-Over OK: $msg" else "Gagal: $msg"
                }
            }) {
                Text("HPF 80Hz")
            }

            Button(onClick = {
                DspApi.sendCommand(hostUrl, "/api/preset", mapOf("slot" to "1")) { ok, msg ->
                    statusText = if (ok) "Preset 1: $msg" else "Gagal: $msg"
                }
            }) {
                Text("Preset 1")
            }
        }

        Text("Status: $statusText")
    }
}

@Composable
fun PeqCurveCanvas(
    gainDb: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val midY = size.height / 2f

        drawLine(
            color = Color.Gray.copy(alpha = 0.5f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 2f
        )

        val path = Path()
        val steps = 40
        for (i in 0..steps) {
            val t = i.toDouble() / steps.toDouble()
            val x = (t * size.width).toFloat()
            val d = (t - 0.5) * 5.0
            val bell = exp(-(d * d)).toFloat()
            val y = (midY - (gainDb / 12f) * (size.height * 0.35f) * bell)
                .coerceIn(8f, size.height - 8f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = Color(0xFF00E5FF),
            style = Stroke(width = 4f)
        )
    }
}
