package com.arum.audio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arum.audio.net.ArumEndpointResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class DspMeterState(
    val online: Boolean = false,
    val activeUrl: String = "http://192.168.4.1",
    val modeLabel: String = "AP FALLBACK",
    val vol: Int = 70,
    val preset: Int = 0,
    val inputGainDb: Float = -10.0f,
    val inRms: Float = 0.0f,
    val outRms: Float = 0.0f,
    val clip: Boolean = false,
    val statusNote: String = "Menunggu koneksi DSP"
)

@Composable
fun ArumLogoBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(Color(0xFF0C1829), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF22D3EE), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val heights = listOf(0.35f, 0.65f, 1.0f, 0.72f, 0.45f)
            val count = heights.size
            val gap = size.width / (count + 1)
            heights.forEachIndexed { i, h ->
                val x = gap * (i + 1)
                val barH = size.height * h * 0.8f
                val y0 = (size.height - barH) * 0.5f
                drawLine(
                    color = if (i == 2) Color(0xFF22D3EE) else Color(0xFF4ADE80),
                    start = Offset(x, y0 + barH),
                    end = Offset(x, y0),
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
            }
        }
        Column {
            Text(
                text = "ARUM AUDIO",
                color = Color(0xFF22D3EE),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "DLMS DSP",
                color = Color(0xFF94A3B8),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ArumWithSplash(
    initialBaseUrl: String = "http://192.168.4.1",
    content: @Composable (activeBaseUrl: String) -> Unit
) {
    var showSplash by remember { mutableStateOf(true) }
    var activeUrl by remember { mutableStateOf(initialBaseUrl) }
    var linkLabel by remember { mutableStateOf("AP 192.168.4.1") }

    LaunchedEffect(initialBaseUrl) {
        val resolved = ArumEndpointResolver.resolve(initialBaseUrl)
        activeUrl = resolved.baseUrl
        linkLabel = resolved.label
        delay(1200)
        showSplash = false
    }

    if (showSplash) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05080D)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArumLogoBadge()
                Text(
                    text = "LINK: $linkLabel",
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                CircularProgressIndicator(
                    color = Color(0xFF22D3EE),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            ArumLiveMonitorCard(
                initialBaseUrl = activeUrl,
                onEndpointResolved = { url, label ->
                    activeUrl = url
                    linkLabel = label
                }
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content(activeUrl)
            }
        }
    }
}

@Composable
fun ArumLiveMonitorCard(
    initialBaseUrl: String = "http://192.168.4.1",
    onEndpointResolved: (String, String) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(DspMeterState(activeUrl = initialBaseUrl)) }

    LaunchedEffect(initialBaseUrl) {
        var currentUrl = initialBaseUrl
        var missCount = 0
        while (true) {
            if (missCount >= 3) {
                val resolved = ArumEndpointResolver.resolve(currentUrl)
                currentUrl = resolved.baseUrl
                onEndpointResolved(resolved.baseUrl, resolved.label)
                missCount = 0
            }
            val polled = fetchState(currentUrl)
            if (polled != null) {
                missCount = 0
                state = polled.copy(
                    online = true,
                    activeUrl = currentUrl,
                    modeLabel = if (currentUrl.contains("192.168.4.1")) "AP FALLBACK" else "LAN STA"
                )
            } else {
                missCount++
                state = state.copy(
                    online = false,
                    activeUrl = currentUrl,
                    statusNote = "Mencoba ulang ($missCount/3)"
                )
            }
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(Color(0xFF0C131E), RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = if (state.clip) Color(0xFFEF4444) else Color(0xFF1E3A5F),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArumLogoBadge()
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (state.online) "ONLINE • ${state.modeLabel}" else "OFFLINE",
                    color = if (state.online) Color(0xFF4ADE80) else Color(0xFFF87171),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = state.activeUrl.removePrefix("http://"),
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp
                )
            }
        }

        MeterBarRow(label = "IN", value = state.inRms, barColor = Color(0xFF4ADE80))
        MeterBarRow(label = "OUT", value = state.outRms, barColor = Color(0xFF22D3EE))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "VOL ${state.vol}% • PAD ${state.inputGainDb}dB • P${state.preset + 1}",
                color = Color(0xFFCBD5E1),
                fontSize = 10.sp
            )
            Text(
                text = if (state.clip) "CLIP" else "OK",
                color = if (state.clip) Color(0xFFEF4444) else Color(0xFF4ADE80),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val ok = postAction(state.activeUrl, "/api/preset/save", """{"slot":${state.preset}}""")
                        state = state.copy(statusNote = if (ok) "Preset #${state.preset + 1} tersimpan" else "Gagal simpan NVS")
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                Text("Simpan Preset", fontSize = 11.sp, color = Color(0xFF22D3EE))
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val ok = postAction(state.activeUrl, "/api/reset", "{}")
                        state = state.copy(statusNote = if (ok) "Reset factory dikirim" else "Gagal reset")
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                Text("Reset Factory", fontSize = 11.sp, color = Color(0xFFF87171))
            }
        }

        Text(
            text = state.statusNote,
            color = Color(0xFF94A3B8),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun MeterBarRow(label: String, value: Float, barColor: Color) {
    val clamped = value.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = Color(0xFFCBD5E1),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(30.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .background(Color(0xFF1E293B), RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .background(barColor, RoundedCornerShape(5.dp))
            )
        }
    }
}

private suspend fun fetchState(baseUrl: String): DspMeterState? = withContext(Dispatchers.IO) {
    try {
        val url = URL("${baseUrl.trimEnd('/')}/api/state")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 600
            readTimeout = 600
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            return@withContext null
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        DspMeterState(
            online = true,
            activeUrl = baseUrl,
            vol = extractInt(body, "vol", 70),
            preset = extractInt(body, "preset", 0),
            inputGainDb = extractFloat(body, "inputGain", -10.0f),
            inRms = extractFloat(body, "inRms", 0.0f),
            outRms = extractFloat(body, "outRms", 0.0f),
            clip = body.contains("\"clip\":true"),
            statusNote = "Terhubung"
        )
    } catch (_: Exception) {
        null
    }
}

private suspend fun postAction(baseUrl: String, path: String, jsonBody: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val url = URL("${baseUrl.trimEnd('/')}${if (path.startsWith("/")) path else "/$path"}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 800
                readTimeout = 800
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

private fun extractInt(json: String, key: String, fallback: Int): Int {
    val idx = json.indexOf("\"$key\":")
    if (idx < 0) return fallback
    val start = idx + key.length + 3
    val raw = json.substring(start).takeWhile { it.isDigit() || it == '-' }
    return raw.toIntOrNull() ?: fallback
}

private fun extractFloat(json: String, key: String, fallback: Float): Float {
    val idx = json.indexOf("\"$key\":")
    if (idx < 0) return fallback
    val start = idx + key.length + 3
    val raw = json.substring(start).takeWhile { it.isDigit() || it == '-' || it == '.' }
    return raw.toFloatOrNull() ?: fallback
}
