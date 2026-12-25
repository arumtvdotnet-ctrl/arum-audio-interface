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
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

data class DspStateDto(
    val vol: Int = 75,
    val preset: Int = 0,
    val micVoice: Int = 0,
    val mute: List<Boolean> = List(4) { false },
    val gain: List<Int> = List(4) { 0 },
    val eq: List<Int> = List(5) { 0 },
    val xoverFreq: List<Int> = listOf(120, 450, 2200, 6500),
    val fx: List<Int> = emptyList(),
    val txTrim: Float? = null
)

data class MuteRequest(
    val ch: Int? = null,
    val mute: Boolean? = null,
    val allMute: Boolean? = null,
    val allUnmute: Boolean? = null
)

data class GainRequest(
    val ch: Int,
    val gain: Int,
    val vol: Int? = null
)

data class EqRequest(
    val band: Int,
    val db: Int
)

data class FxRequest(
    val id: Int? = null,
    @SerializedName("val") val value: Int? = null,
    val micVoice: Int? = null
)

data class PresetRequest(
    val preset: Int
)

data class ApiOkResponse(val ok: Boolean = false)

interface ArumDspApi {
    @GET("api/state")
    suspend fun getState(): DspStateDto

    @POST("api/mute")
    suspend fun setMute(@Body req: MuteRequest): ApiOkResponse

    @POST("api/gain")
    suspend fun setGain(@Body req: GainRequest): ApiOkResponse

    @POST("api/eq")
    suspend fun setEq(@Body req: EqRequest): ApiOkResponse

    @POST("api/fx")
    suspend fun setFx(@Body req: FxRequest): ApiOkResponse

    @POST("api/preset")
    suspend fun setPreset(@Body req: PresetRequest): ApiOkResponse
}

object DspClient {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .writeTimeout(2, TimeUnit.SECONDS)
        .build()

    val api: ArumDspApi by lazy {
        Retrofit.Builder()
            .baseUrl("http://192.168.4.1/")
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ArumDspApi::class.java)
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
    var state by remember { mutableStateOf(DspStateDto()) }
    var connected by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Menunggu AP 192.168.4.1") }
    var selectedCh by remember { mutableIntStateOf(0) }
    var lastEditMs by remember { mutableLongStateOf(0L) }

    val presetNames = listOf("FLAT", "HOREK", "VOCAL", "LIVE PA")
    val chRoles = listOf("SUB", "LOW", "MID", "HIGH")
    val eqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")

    suspend fun fetchState() {
        try {
            val res = withContext(Dispatchers.IO) { DspClient.api.getState() }
            state = res
            connected = true
            statusText = "Terhubung • TRIM ${res.txTrim ?: 0.05f}"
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
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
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
                    sendAction { DspClient.api.setMute(MuteRequest(allMute = true)) }
                }
            ) { Text("ALL MUTE") }

            Button(
                onClick = {
                    state = state.copy(vol = 40, gain = List(4) { 0 }, mute = List(4) { false })
                    sendAction {
                        for (ch in 0..3) {
                            DspClient.api.setGain(GainRequest(ch = ch, gain = 0, vol = if (ch == 0) 40 else null))
                        }
                        DspClient.api.setMute(MuteRequest(allUnmute = true))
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
                sendAction { DspClient.api.setGain(GainRequest(ch = selectedCh, gain = g, vol = volInt)) }
            },
            valueRange = 0f..100f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (ch in 0..3) {
                val muted = state.mute.getOrElse(ch) { false }
                ElevatedCard(
                    onClick = {
                        selectedCh = ch
                        val nextMute = !muted
                        val nextList = state.mute.toMutableList().apply { if (size == 4) this[ch] = nextMute }
                        state = state.copy(mute = nextList)
                        sendAction { DspClient.api.setMute(MuteRequest(ch = ch, mute = nextMute)) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("CH ${ch + 1}", style = MaterialTheme.typography.titleSmall)
                        Text(if (muted) "MUTE" else chRoles[ch], style = MaterialTheme.typography.bodySmall)
                        Text("${state.gain.getOrElse(ch) { 0 }} dB", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Text("5-Band EQ (CH ${selectedCh + 1})", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (b in 0..4) {
                val db = state.eq.getOrElse(b) { 0 }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(eqLabels[b], style = MaterialTheme.typography.labelSmall)
                    Text(if (db > 0) "+$db" else "$db", style = MaterialTheme.typography.bodyMedium)
                    Row {
                        SmallFloatingActionButton(
                            onClick = {
                                val nextDb = (db - 1).coerceIn(-12, 12)
                                val list = state.eq.toMutableList().apply { if (size == 5) this[b] = nextDb }
                                state = state.copy(eq = list)
                                sendAction { DspClient.api.setEq(EqRequest(band = b, db = nextDb)) }
                            }
                        ) { Text("-") }
                        SmallFloatingActionButton(
                            onClick = {
                                val nextDb = (db + 1).coerceIn(-12, 12)
                                val list = state.eq.toMutableList().apply { if (size == 5) this[b] = nextDb }
                                state = state.copy(eq = list)
                                sendAction { DspClient.api.setEq(EqRequest(band = b, db = nextDb)) }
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
                            DspClient.api.setPreset(PresetRequest(preset = idx))
                            fetchState()
                        }
                    },
                    label = { Text(label) }
                )
            }
        }
    }
}
