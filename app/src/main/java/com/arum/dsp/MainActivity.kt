package com.arum.dsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.roundToInt

private val ArumDarkColors = darkColorScheme(
    primary = Color(0xFF00E5FF),
    secondary = Color(0xFF00E676),
    background = Color(0xFF080D14),
    surface = Color(0xFF121B26),
    onPrimary = Color(0xFF001F24),
    onBackground = Color(0xFFE6F1F8),
    onSurface = Color(0xFFE6F1F8)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = ArumDarkColors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ArumConsoleScreen()
                }
            }
        }
    }
}

@Composable
private fun ArumConsoleScreen() {
    val scope = rememberCoroutineScope()

    var baseUrl by remember { mutableStateOf("http://192.168.4.1") }
    var api by remember(baseUrl) { mutableStateOf(DspApi(baseUrl)) }
    var dspState by remember { mutableStateOf(DspState()) }
    var statusText by remember { mutableStateOf("Siap terhubung") }
    var isBusy by remember { mutableStateOf(false) }
    var autoPoll by remember { mutableStateOf(true) }
    var activeTab by remember { mutableIntStateOf(0) } // 0: Mixer, 1: EQ/Xover, 2: FX

    var selectedCh by remember { mutableIntStateOf(0) }
    var volDraft by remember { mutableFloatStateOf(75f) }
    var inGainDraft by remember { mutableFloatStateOf(0f) }
    var xoverFreqDraft by remember { mutableFloatStateOf(120f) }
    var xoverTypeDraft by remember { mutableStateOf("LPF") }
    var customPath by remember { mutableStateOf("/api/fx") }
    var customPayload by remember { mutableStateOf("""{"id":"loudness","value":1}""") }

    fun applyState(next: DspState, msg: String) {
        dspState = next
        volDraft = next.vol.toFloat()
        val ch = selectedCh.coerceIn(0, (next.channels - 1).coerceAtLeast(0))
        selectedCh = ch
        inGainDraft = next.inputGain.coerceIn(next.inputGainMin, next.inputGainMax)
        xoverFreqDraft = (next.xoverFreq.getOrElse(ch) { 120 }).toFloat()
        xoverTypeDraft = next.xoverType.getOrElse(ch) { "LPF" }
        statusText = msg
    }

    fun runApi(label: String, action: suspend (DspApi) -> Result<DspState>) {
        scope.launch {
            isBusy = true
            val result = withContext(Dispatchers.IO) { action(api) }
            isBusy = false
            result
                .onSuccess { applyState(it, "$label OK (v${it.schemaVersion})") }
                .onFailure { statusText = "$label gagal: ${it.message.orEmpty().take(90)}" }
        }
    }

    LaunchedEffect(api, autoPoll) {
        while (autoPoll) {
            if (!isBusy) {
                val res = withContext(Dispatchers.IO) { api.getState() }
                res.onSuccess { applyState(it, "LIVE ${it.screen} | ${it.staIp.ifBlank { "AP" }}") }
                    .onFailure { statusText = "Offline: ${it.message.orEmpty().take(60)}" }
            }
            delay(1500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header & koneksi
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ARUM CONSOLE", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
                    FilterChip(
                        selected = autoPoll,
                        onClick = { autoPoll = !autoPoll },
                        label = { Text(if (autoPoll) "AUTO SYNC" else "PAUSED") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it.trim() },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("ESP32 URL") }
                    )
                    Button(onClick = { runApi("SYNC") { it.getState() } }) {
                        Text("SYNC")
                    }
                }

                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = Color(0xFF90A4AE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Navigasi tab
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("MIXER", "EQ & XOVER", "FX & RAW").forEachIndexed { idx, title ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(title) }
                )
            }
        }

        when (activeTab) {
            0 -> MixerTab(
                state = dspState,
                selectedCh = selectedCh,
                volDraft = volDraft,
                inGainDraft = inGainDraft,
                onSelectCh = { ch ->
                    selectedCh = ch
                    xoverFreqDraft = (dspState.xoverFreq.getOrElse(ch) { 120 }).toFloat()
                    xoverTypeDraft = dspState.xoverType.getOrElse(ch) { "LPF" }
                },
                onVolChange = { volDraft = it },
                onVolCommit = { v -> runApi("VOL") { it.setVol(v.roundToInt()) } },
                onInputSource = { src -> runApi("SRC") { it.setInput(source = src, gainDb = inGainDraft) } },
                onInGainChange = { inGainDraft = it },
                onInGainCommit = { g -> runApi("IN GAIN") { it.setInput(source = dspState.inputSource, gainDb = g) } },
                onToggleMute = { ch ->
                    val nextMute = !(dspState.mute.getOrElse(ch) { false })
                    runApi("MUTE CH${ch + 1}") { it.setMute(ch, nextMute) }
                },
                onAllMute = { allMute -> runApi(if (allMute) "MUTE ALL" else "UNMUTE") { it.setAllMute(allMute) } },
                onChGainStep = { ch, delta ->
                    val nextGain = ((dspState.gain.getOrElse(ch) { 0 }) + delta).coerceIn(-12, 12)
                    runApi("GAIN CH${ch + 1}") { it.setChannelGain(ch, nextGain) }
                },
                onPreset = { p -> runApi("PRESET $p") { it.setPreset(p) } }
            )

            1 -> EqXoverTab(
                state = dspState,
                selectedCh = selectedCh,
                xoverFreqDraft = xoverFreqDraft,
                xoverTypeDraft = xoverTypeDraft,
                onSelectCh = { ch ->
                    selectedCh = ch
                    xoverFreqDraft = (dspState.xoverFreq.getOrElse(ch) { 120 }).toFloat()
                    xoverTypeDraft = dspState.xoverType.getOrElse(ch) { "LPF" }
                },
                onEqStep = { band, delta ->
                    val nextDb = ((dspState.eq.getOrElse(band) { 0 }) + delta).coerceIn(-12, 12)
                    runApi("EQ B$band") { it.setEqBand(band, nextDb) }
                },
                onXoverFreqChange = { xoverFreqDraft = it },
                onXoverTypeChange = { xoverTypeDraft = it },
                onApplyXover = {
                    runApi("XOVER") { it.setCrossover(selectedCh, xoverFreqDraft.roundToInt(), xoverTypeDraft) }
                }
            )

            else -> FxAndRawTab(
                state = dspState,
                customPath = customPath,
                customPayload = customPayload,
                onCustomPathChange = { customPath = it },
                onCustomPayloadChange = { customPayload = it },
                onFxStep = { meta, delta ->
                    val cur = dspState.fxValues[meta.id] ?: meta.min
                    val next = (cur + delta * meta.step).coerceIn(meta.min, meta.max)
                    runApi(meta.name) { it.setFx(meta.id, next.toFloat()) }
                },
                onMicVoice = { voice -> runApi("VOICE") { it.setMicVoice(voice) } },
                onSendRaw = {
                    runApi("POST") {
                        val json = JSONObject(customPayload)
                        it.postJson(customPath, json)
                    }
                }
            )
        }
    }
}

@Composable
private fun MixerTab(
    state: DspState,
    selectedCh: Int,
    volDraft: Float,
    inGainDraft: Float,
    onSelectCh: (Int) -> Unit,
    onVolChange: (Float) -> Unit,
    onVolCommit: (Float) -> Unit,
    onInputSource: (Int) -> Unit,
    onInGainChange: (Float) -> Unit,
    onInGainCommit: (Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onAllMute: (Boolean) -> Unit,
    onChGainStep: (Int, Int) -> Unit,
    onPreset: (Int) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MASTER VOL: ${volDraft.roundToInt()}%", fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = volDraft,
                        onValueChange = onVolChange,
                        onValueChangeFinished = { onVolCommit(volDraft) },
                        valueRange = 0f..100f
                    )

                    Text("INPUT SOURCE", fontSize = 12.sp, color = Color(0xFF90A4AE))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ADC/I2S", "AUX 1", "AUX 2", "BT/NET").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = state.inputSource == idx,
                                onClick = { onInputSource(idx) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("INPUT TRIM: ${String.format("%.1f", inGainDraft)} dB", fontSize = 12.sp)
                    Slider(
                        value = inGainDraft,
                        onValueChange = onInGainChange,
                        onValueChangeFinished = { onInGainCommit(inGainDraft) },
                        valueRange = state.inputGainMin..state.inputGainMax
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onAllMute(true) }, modifier = Modifier.weight(1f)) { Text("MUTE ALL") }
                OutlinedButton(onClick = { onAllMute(false) }, modifier = Modifier.weight(1f)) { Text("UNMUTE") }
            }
        }

        items(state.channels.coerceAtLeast(4)) { ch ->
            val muted = state.mute.getOrElse(ch) { false }
            val gain = state.gain.getOrElse(ch) { 0 }
            val isSel = selectedCh == ch
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (isSel) 2.dp else 1.dp,
                        color = if (isSel) Color(0xFF00E5FF) else Color(0xFF263238),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectCh(ch) },
                colors = CardDefaults.cardColors(
                    containerColor = if (muted) Color(0xFF3A1216) else MaterialTheme.colorScheme.surface
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("CH ${ch + 1}", fontWeight = FontWeight.Bold)
                        Text("Gain: ${if (gain > 0) "+$gain" else "$gain"} dB", fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onChGainStep(ch, -1) }) { Text("-") }
                        OutlinedButton(onClick = { onChGainStep(ch, 1) }) { Text("+") }
                        Button(
                            onClick = { onToggleMute(ch) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (muted) Color(0xFFD32F2F) else Color(0xFF00BFA5)
                            )
                        ) {
                            Text(if (muted) "MUTED" else "LIVE")
                        }
                    }
                }
            }
        }

        item {
            Text("PRESET", fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("FLAT", "HOREK", "VOCAL", "LIVE PA").forEachIndexed { idx, name ->
                    FilterChip(
                        selected = state.preset == idx,
                        onClick = { onPreset(idx) },
                        label = { Text(name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EqXoverTab(
    state: DspState,
    selectedCh: Int,
    xoverFreqDraft: Float,
    xoverTypeDraft: String,
    onSelectCh: (Int) -> Unit,
    onEqStep: (Int, Int) -> Unit,
    onXoverFreqChange: (Float) -> Unit,
    onXoverTypeChange: (String) -> Unit,
    onApplyXover: () -> Unit
) {
    val freqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("PEQ CURVE", fontWeight = FontWeight.SemiBold)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .background(Color(0xFF05080D), RoundedCornerShape(8.dp))
                    ) {
                        val midY = size.height / 2f
                        drawLine(Color(0xFF263238), Offset(0f, midY), Offset(size.width, midY), 1.5f)
                        val centers = listOf(0.08f, 0.29f, 0.50f, 0.71f, 0.92f)
                        val path = Path()
                        val steps = 64
                        for (i in 0..steps) {
                            val nx = i.toFloat() / steps
                            var num = 0f
                            var den = 0f
                            for (b in 0 until 5) {
                                val dx = (nx - centers[b]) / 0.16f
                                val w = exp(-(dx * dx))
                                num += (state.eq.getOrElse(b) { 0 }) * w
                                den += w
                            }
                            val db = if (den < 0.001f) 0f else (num / den).coerceIn(-12f, 12f)
                            val x = nx * size.width
                            val y = midY - (db / 12f) * (size.height * 0.42f)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = Color(0xFF00E5FF), style = Stroke(width = 3f, cap = StrokeCap.Round))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (b in 0 until state.peqBands.coerceAtLeast(5)) {
                            val db = state.eq.getOrElse(b) { 0 }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF1A2634), RoundedCornerShape(8.dp))
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(freqLabels.getOrElse(b) { "B$b" }, fontSize = 10.sp)
                                Text("${if (db > 0) "+$db" else "$db"}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Row {
                                    Text("-", modifier = Modifier.clickable { onEqStep(b, -1) }.padding(horizontal = 6.dp))
                                    Text("+", modifier = Modifier.clickable { onEqStep(b, 1) }.padding(horizontal = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CROSSOVER CH ${selectedCh + 1}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (ch in 0 until 4) {
                            FilterChip(
                                selected = selectedCh == ch,
                                onClick = { onSelectCh(ch) },
                                label = { Text("CH ${ch + 1}") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LPF", "BPF", "HPF").forEach { t ->
                            FilterChip(
                                selected = xoverTypeDraft == t,
                                onClick = { onXoverTypeChange(t) },
                                label = { Text(t) }
                            )
                        }
                    }
                    Text("FREQ: ${xoverFreqDraft.roundToInt()} Hz")
                    Slider(
                        value = xoverFreqDraft,
                        onValueChange = onXoverFreqChange,
                        valueRange = 40f..12000f
                    )
                    Button(onClick = onApplyXover, modifier = Modifier.fillMaxWidth()) {
                        Text("APPLY CROSSOVER")
                    }
                }
            }
        }
    }
}

@Composable
private fun FxAndRawTab(
    state: DspState,
    customPath: String,
    customPayload: String,
    onCustomPathChange: (String) -> Unit,
    onCustomPayloadChange: (String) -> Unit,
    onFxStep: (FxMeta, Int) -> Unit,
    onMicVoice: (Int) -> Unit,
    onSendRaw: () -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MIC VOICE: ${state.micVoice}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onMicVoice((state.micVoice - 1).coerceAtLeast(0)) }) { Text("PREV") }
                        OutlinedButton(onClick = { onMicVoice((state.micVoice + 1).coerceAtMost(30)) }) { Text("NEXT") }
                    }
                }
            }
        }

        items(state.fxMeta, key = { it.id }) { meta ->
            val cur = state.fxValues[meta.id] ?: meta.min
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(meta.name.ifBlank { meta.id }, fontWeight = FontWeight.SemiBold)
                        Text("$cur ${meta.unit}".trim(), fontSize = 12.sp, color = Color(0xFF00E676))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onFxStep(meta, -1) }) { Text("-") }
                        OutlinedButton(onClick = { onFxStep(meta, 1) }) { Text("+") }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CUSTOM POST", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = customPath,
                        onValueChange = onCustomPathChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Path") }
                    )
                    OutlinedTextField(
                        value = customPayload,
                        onValueChange = onCustomPayloadChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("JSON Payload") }
                    )
                    Button(onClick = onSendRaw, modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.width(4.dp))
                        Text("SEND POST")
                    }
                }
            }
        }
    }
}
