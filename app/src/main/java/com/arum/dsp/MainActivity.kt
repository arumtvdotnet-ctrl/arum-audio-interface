package com.arum.audio.dsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class DspUi(
    val vol: Int = 75,
    val preset: Int = 0,
    val mute: List<Boolean> = List(4) { false },
    val gain: List<Int> = List(4) { 0 },
    val eq: List<Int> = List(5) { 0 },
    val txTrim: String = "0.05"
)

private object DspHttp {
    private const val BASE = "http://192.168.4.1"

    fun getState(): DspUi {
        val conn = (URL("$BASE/api/state").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 2000
            readTimeout = 2000
        }
        return conn.useText { body ->
            val j = JSONObject(body)
            val muteArr = j.optJSONArray("mute")
            val gainArr = j.optJSONArray("gain")
            val eqArr = j.optJSONArray("eq")
            DspUi(
                vol = j.optInt("vol", 75).coerceIn(0, 100),
                preset = j.optInt("preset", 0).coerceIn(0, 3),
                mute = List(4) { i -> muteArr?.optBoolean(i, false) ?: false },
                gain = List(4) { i -> gainArr?.optInt(i, 0) ?: 0 },
                eq = List(5) { i -> eqArr?.optInt(i, 0) ?: 0 },
                txTrim = if (j.has("txTrim")) j.optDouble("txTrim", 0.05).toString() else "0.05"
            )
        }
    }

    fun postJson(path: String, jsonBody: String) {
        val conn = (URL("$BASE$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 2000
            readTimeout = 2000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
        conn.useText { }
    }

    private inline fun <T> HttpURLConnection.useText(block: (String) -> T): T {
        try {
            val stream = if (responseCode in 200..299) inputStream else errorStream
            val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            if (responseCode !in 200..299) error("HTTP $responseCode")
            return block(text)
        } finally {
            disconnect()
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ArumAudioScreen()
                }
            }
        }
    }
}

@Composable
fun ArumAudioScreen() {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(DspUi()) }
    var connected by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Menunggu AP 192.168.4.1") }
    var selectedCh by remember { mutableStateOf(0) }
    var lastEditMs by remember { mutableStateOf(0L) }

    val presetNames = listOf("FLAT", "HOREK", "VOCAL", "LIVE PA")
    val chRoles = listOf("SUB", "LOW", "MID", "HIGH")
    val eqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")

    suspend fun fetchState() {
        try {
            val res = withContext(Dispatchers.IO) { DspHttp.getState() }
            state = res
            connected = true
            statusText = "Terhubung • TRIM ${res.txTrim}"
        } catch (e: Exception) {
            connected = false
            statusText = "Offline: ${e.message ?: "cek WiFi"}"
        }
    }

    fun sendAction(block: suspend () -> Unit) {
        lastEditMs = System.currentTimeMillis()
        scope.launch {
            syncing = true
            try {
                withContext(Dispatchers.IO) { block() }
                statusText = "Tersimpan"
            } catch (e: Exception) {
                statusText = "Gagal kirim: ${e.message ?: "error"}"
            } finally {
                syncing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        fetchState()
        while (true) {
            delay(1500L)
            if (System.currentTimeMillis() - lastEditMs > 900L) {
                fetchState()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("ARUM AUDIO DSP", style = MaterialTheme.typography.titleLarge)
                Text(statusText, style = MaterialTheme.typography.bodySmall)
            }
            AssistChip(
                onClick = { scope.launch { fetchState() } },
                label = { Text(if (syncing) "SYNC..." else if (connected) "ONLINE" else "RETRY") }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    state = state.copy(mute = List(4) { true })
                    sendAction { DspHttp.postJson("/api/mute", """{"allMute":true}""") }
                }
            ) { Text("ALL MUTE") }

            Button(
                onClick = {
                    state = state.copy(vol = 40, gain = List(4) { 0 }, mute = List(4) { false })
                    sendAction {
                        for (ch in 0..3) {
                            val body = if (ch == 0) """{"ch":0,"gain":0,"vol":40}""" else """{"ch":$ch,"gain":0}"""
                            DspHttp.postJson("/api/gain", body)
                        }
                        DspHttp.postJson("/api/mute", """{"allUnmute":true}""")
                    }
                }
            ) { Text("0dB + UNMUTE") }
        }

        Text("Master Vol: ${state.vol}%", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = state.vol.toFloat(),
            onValueChange = { v ->
                val volInt = v.toInt().coerceIn(0, 100)
                val g = state.gain.getOrElse(selectedCh) { 0 }
                state = state.copy(vol = volInt)
                sendAction { DspHttp.postJson("/api/gain", """{"ch":$selectedCh,"gain":$g,"vol":$volInt}""") }
            },
            valueRange = 0f..100f
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (ch in 0..3) {
                val muted = state.mute.getOrElse(ch) { false }
                ElevatedCard(
                    onClick = {
                        selectedCh = ch
                        val nextMute = !muted
                        val nextList = state.mute.toMutableList().apply { this[ch] = nextMute }
                        state = state.copy(mute = nextList)
                        sendAction { DspHttp.postJson("/api/mute", """{"ch":$ch,"mute":$nextMute}""") }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("CH ${ch + 1}", style = MaterialTheme.typography.titleSmall)
                        Text(if (muted) "MUTE" else chRoles[ch], style = MaterialTheme.typography.bodySmall)
                        Text("${state.gain.getOrElse(ch) { 0 }} dB", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Text("5-Band EQ (CH ${selectedCh + 1})", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in 0..4) {
                val db = state.eq.getOrElse(b) { 0 }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(eqLabels[b], style = MaterialTheme.typography.labelSmall)
                    Text(if (db > 0) "+$db" else "$db", style = MaterialTheme.typography.bodyMedium)
                    Row {
                        SmallFloatingActionButton(
                            onClick = {
                                val nextDb = (db - 1).coerceIn(-12, 12)
                                val list = state.eq.toMutableList().apply { this[b] = nextDb }
                                state = state.copy(eq = list)
                                sendAction { DspHttp.postJson("/api/eq", """{"band":$b,"db":$nextDb}""") }
                            }
                        ) { Text("-") }
                        SmallFloatingActionButton(
                            onClick = {
                                val nextDb = (db + 1).coerceIn(-12, 12)
                                val list = state.eq.toMutableList().apply { this[b] = nextDb }
                                state = state.copy(eq = list)
                                sendAction { DspHttp.postJson("/api/eq", """{"band":$b,"db":$nextDb}""") }
                            }
                        ) { Text("+") }
                    }
                }
            }
        }

        Text("Preset", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(presetNames) { idx, label ->
                FilterChip(
                    selected = state.preset == idx,
                    onClick = {
                        state = state.copy(preset = idx)
                        sendAction {
                            DspHttp.postJson("/api/preset", """{"preset":$idx}""")
                            fetchState()
                        }
                    },
                    label = { Text(label) }
                )
            }
        }
    }
}
