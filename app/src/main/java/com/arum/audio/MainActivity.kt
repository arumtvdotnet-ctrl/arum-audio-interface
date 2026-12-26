package com.arum.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arum.audio.ui.ArumWithSplash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF05080D)
                ) {
                    ArumWithSplash(initialBaseUrl = "http://192.168.4.1") { activeBaseUrl ->
                        ArumControlPanel(baseUrl = activeBaseUrl)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArumControlPanel(baseUrl: String) {
    val scope = rememberCoroutineScope()
    var masterVol by remember { mutableFloatStateOf(70f) }
    var eqGains by remember { mutableStateOf(List(5) { 0 }) }
    var mutes by remember { mutableStateOf(List(4) { false }) }
    var statusText by remember { mutableStateOf("Siap") }

    val eqFreqs = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
    val chLabels = listOf("CH1 SUB", "CH2 LOW", "CH3 MID", "CH4 HI")
    val presetNames = listOf("FLAT", "HOREK", "VOCAL", "LIVE")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Master Volume
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1520), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF284B63), RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("MASTER VOL", color = Color(0xFF7CE8FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("${masterVol.toInt()}%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = masterVol,
                onValueChange = { masterVol = it },
                onValueChangeFinished = {
                    val v = masterVol.toInt()
                    scope.launch {
                        val ok = postJson(baseUrl, "/api/gain", """{"vol":$v}""")
                        statusText = if (ok) "Vol $v% terkirim" else "Gagal kirim Vol"
                    }
                },
                valueRange = 0f..100f
            )
        }

        // Mute CH1 - CH4
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (ch in 0 until 4) {
                val isMuted = mutes[ch]
                Button(
                    onClick = {
                        val nextMute = !isMuted
                        mutes = mutes.toMutableList().also { it[ch] = nextMute }
                        scope.launch {
                            val ok = postJson(baseUrl, "/api/mute", """{"ch":$ch,"mute":$nextMute}""")
                            statusText = if (ok) "${chLabels[ch]} ${if (nextMute) "MUTE" else "ON"}" else "Gagal mute"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMuted) Color(0xFF7F1D1D) else Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Text(
                        text = if (isMuted) "MUTE" else chLabels[ch].substringBefore(" "),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Preset cepat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presetNames.forEachIndexed { idx, name ->
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val ok = postJson(baseUrl, "/api/preset", """{"preset":$idx}""")
                            statusText = if (ok) "Preset $name aktif" else "Gagal preset"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)
                ) {
                    Text(name, fontSize = 10.sp, color = Color(0xFF7CE8FF))
                }
            }
        }

        // 5-Band EQ
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1520), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF284B63), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("5-BAND EQ (dB)", color = Color(0xFF7CE8FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            for (band in 0 until 5) {
                val gain = eqGains[band]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(eqFreqs[band], color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.width(48.dp))
                    OutlinedButton(
                        onClick = {
                            val next = (gain - 1).coerceIn(-12, 12)
                            eqGains = eqGains.toMutableList().also { it[band] = next }
                            scope.launch {
                                val ok = postJson(baseUrl, "/api/eq", """{"band":$band,"gain":$next}""")
                                statusText = if (ok) "EQ ${eqFreqs[band]}: $next dB" else "Gagal EQ"
                            }
                        },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(34.dp)
                    ) { Text("-", fontWeight = FontWeight.Bold) }

                    Text(
                        text = "${if (gain > 0) "+" else ""}$gain",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(34.dp),
                        maxLines = 1
                    )

                    OutlinedButton(
                        onClick = {
                            val next = (gain + 1).coerceIn(-12, 12)
                            eqGains = eqGains.toMutableList().also { it[band] = next }
                            scope.launch {
                                val ok = postJson(baseUrl, "/api/eq", """{"band":$band,"gain":$next}""")
                                statusText = if (ok) "EQ ${eqFreqs[band]}: $next dB" else "Gagal EQ"
                            }
                        },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(34.dp)
                    ) { Text("+", fontWeight = FontWeight.Bold) }
                }
            }
        }

        Text(
            text = "Status: $statusText  •  $baseUrl",
            color = Color(0xFF94A3B8),
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

private suspend fun postJson(baseUrl: String, path: String, jsonBody: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val url = URL("${baseUrl.trimEnd('/')}${if (path.startsWith("/")) path else "/$path"}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 700
                readTimeout = 700
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.bufferedWriter().use { it.write(jsonBody) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }
