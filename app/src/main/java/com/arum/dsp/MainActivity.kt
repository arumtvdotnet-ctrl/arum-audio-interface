package com.arum.dsp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.exp

private val MixerBg = Color(0xFF0C1017)
private val MixerPanel = Color(0xFF151C26)
private val MixerCard = Color(0xFF1B2432)
private val MixerBorder = Color(0xFF2B384C)
private val AccentCyan = Color(0xFF00D2E6)
private val AccentTeal = Color(0xFF00BFA5)
private val AccentAmber = Color(0xFFFFB020)
private val AccentRed = Color(0xFFFF4D5E)
private val TextPrimary = Color(0xFFEAF0F8)
private val TextMuted = Color(0xFF8C9BB0)

private val MixerColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF051318),
    secondary = AccentAmber,
    onSecondary = Color(0xFF1A1200),
    background = MixerBg,
    onBackground = TextPrimary,
    surface = MixerPanel,
    onSurface = TextPrimary,
    outline = MixerBorder
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = MixerColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MixerBg
                ) {
                    ArumMixerScreen()
                }
            }
        }
    }
}

@Composable
fun ArumMixerScreen() {
    var hostUrl by remember { mutableStateOf("http://192.168.4.1") }
    var state by remember { mutableStateOf(DspState()) }
    var selectedCh by remember { mutableIntStateOf(0) }
    var gainDb by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("READY • 192.168.4.1") }
    var isOnline by remember { mutableStateOf(false) }
    var autoSync by remember { mutableStateOf(false) }

    val presetNames = listOf("FLAT", "HOREK", "VOCAL", "LIVE PA")
    val inputSources = listOf("ADC/I2S", "AUX 1", "AUX 2", "BT/NET")
    val chRoles = listOf("SUB", "LOW", "MID", "HIGH")
    val eqLabels = listOf("60", "230", "910", "3.6k", "14k")

    fun syncState() {
        DspApi.sendCommand(hostUrl, "/api/state") { ok, msg ->
            runCatching {
                if (ok) {
                    val parsed = DspApi.parseStateJson(msg)
                    if (parsed != null) {
                        state = parsed
                        gainDb = parsed.gain.getOrElse(selectedCh) { 0 }.toFloat()
                        isOnline = true
                        statusText = "ONLINE • TRIM ${parsed.txTrim}"
                    } else {
                        isOnline = true
                        statusText = "OK: ${msg.take(60)}"
                    }
                } else {
                    isOnline = false
                    statusText = "OFFLINE: ${msg.take(60)}"
                }
            }
        }
    }

    LaunchedEffect(autoSync, hostUrl) {
        while (autoSync) {
            syncState()
            delay(2000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MixerPanel,
            border = BorderStroke(1.dp, MixerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ARUM CONSOLE",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "DLMS v12.11 • $statusText",
                            color = if (isOnline) AccentTeal else TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isOnline) Color(0xFF0E2B29) else Color(0xFF28171C))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isOnline) AccentTeal else AccentRed)
                        )
                        Text(
                            text = if (isOnline) "LIVE" else "AP",
                            color = if (isOnline) AccentTeal else AccentRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedTextField(
                    value = hostUrl,
                    onValueChange = { hostUrl = it },
                    label = { Text("IP DSP", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = MixerBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = AccentCyan,
                        unfocusedLabelColor = TextMuted
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            state = state.copy(mute = List(4) { true })
                            DspApi.postJson(hostUrl, "/api/mute", """{"allMute":true}""") { ok, msg ->
                                statusText = if (ok) "ALL MUTE" else "ERR: ${msg.take(40)}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF3A161D),
                            contentColor = AccentRed
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("MUTE ALL", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            state = state.copy(vol = 40, gain = List(4) { 0 }, mute = List(4) { false }, inputGain = 0f)
                            gainDb = 0f
                            DspApi.postJson(hostUrl, "/api/gain", """{"ch":0,"gain":0,"vol":40}""") { _, _ -> }
                            DspApi.postJson(hostUrl, "/api/input", """{"input":${state.inputSource},"inputGain":0.0}""") { _, _ -> }
                            DspApi.postJson(hostUrl, "/api/mute", """{"allUnmute":true}""") { ok, msg ->
                                statusText = if (ok) "0dB + UNMUTE" else "ERR: ${msg.take(40)}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentAmber,
                            contentColor = Color(0xFF151003)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("0dB SAFE", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    FilterChip(
                        selected = autoSync,
                        onClick = { autoSync = !autoSync },
                        label = { Text(if (autoSync) "SYNC" else "MANUAL", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF0F2D36),
                            selectedLabelColor = AccentCyan
                        )
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MixerPanel,
            border = BorderStroke(1.dp, MixerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "OUTPUT STRIP",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (ch in 0..3) {
                        val isSelected = selectedCh == ch
                        val muted = state.mute.getOrElse(ch) { false }
                        val chGain = state.gain.getOrElse(ch) { 0 }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MixerCard else MixerBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) AccentCyan else MixerBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedCh = ch
                                    gainDb = chGain.toFloat()
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "CH ${ch + 1}",
                                    color = if (isSelected) AccentCyan else TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = chRoles[ch],
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                                val level = ((chGain + 24f) / 36f).coerceIn(0.08f, 1f)
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF090D12)),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((54f * level).dp)
                                            .background(
                                                if (muted) Color(0xFF4B2028) else AccentCyan
                                            )
                                    )
                                }
                                Text(
                                    text = "${chGain}dB",
                                    color = TextPrimary,
                                    fontSize = 10.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (muted) AccentRed else Color(0xFF233044))
                                        .clickable {
                                            val nextMute = !muted
                                            val nextList = state.mute.toMutableList().apply { this[ch] = nextMute }
                                            state = state.copy(mute = nextList)
                                            DspApi.postJson(
                                                hostUrl,
                                                "/api/mute",
                                                """{"ch":$ch,"mute":$nextMute}"""
                                            ) { ok, msg ->
                                                statusText = if (ok) "CH${ch + 1} ${if (nextMute) "MUTE" else "ON"}" else "ERR: ${msg.take(30)}"
                                            }
                                        }
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (muted) "M" else "ON",
                                        color = if (muted) Color.White else TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MixerPanel,
            border = BorderStroke(1.dp, MixerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "INPUT SOURCE & GAIN",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    inputSources.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = state.inputSource == idx,
                            onClick = {
                                state = state.copy(inputSource = idx)
                                DspApi.postJson(
                                    hostUrl,
                                    "/api/input",
                                    """{"input":$idx,"source":$idx,"inputGain":${"%.1f".format(state.inputGain)}}"""
                                ) { ok, msg ->
                                    statusText = if (ok) "INPUT $label" else "ERR: ${msg.take(35)}"
                                }
                            },
                            label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.22f),
                                selectedLabelColor = AccentCyan
                            )
                        )
                    }
                }
                Text(
                    text = "INPUT GAIN: ${"%.1f".format(state.inputGain)} dB",
                    color = if (state.inputGain > 6f) AccentAmber else AccentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = state.inputGain,
                    onValueChange = { v -> state = state.copy(inputGain = v) },
                    onValueChangeFinished = {
                        DspApi.postJson(
                            hostUrl,
                            "/api/input",
                            """{"input":${state.inputSource},"inputGain":${"%.1f".format(state.inputGain)}}"""
                        ) { ok, msg ->
                            statusText = if (ok) "IN GAIN ${"%.1f".format(state.inputGain)}dB" else "ERR: ${msg.take(35)}"
                        }
                    },
                    valueRange = -24f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentAmber,
                        activeTrackColor = AccentAmber,
                        inactiveTrackColor = MixerBorder
                    )
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MixerPanel,
            border = BorderStroke(1.dp, MixerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "PEQ CURVE • CH ${selectedCh + 1}",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${"%.1f".format(gainDb)} dB  |  VOL ${state.vol}%",
                        color = AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                MixerCurveCanvas(
                    eqDb = state.eq,
                    activeGainDb = gainDb,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0A0F16))
                )

                Slider(
                    value = gainDb,
                    onValueChange = { gainDb = it },
                    valueRange = -24f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentCyan,
                        activeTrackColor = AccentCyan,
                        inactiveTrackColor = MixerBorder
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val gInt = gainDb.toInt()
                            val nextGain = state.gain.toMutableList().apply { this[selectedCh] = gInt }
                            state = state.copy(gain = nextGain)
                            DspApi.postJson(
                                hostUrl,
                                "/api/gain",
                                """{"ch":$selectedCh,"gain":$gInt,"vol":${state.vol}}"""
                            ) { ok, msg ->
                                statusText = if (ok) "GAIN OK" else "ERR: ${msg.take(40)}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentCyan,
                            contentColor = Color(0xFF041318)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("APPLY GAIN", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { syncState() },
                        border = BorderStroke(1.dp, MixerBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("POLL", color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MixerPanel,
            border = BorderStroke(1.dp, MixerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "5-BAND EQ",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (b in 0..4) {
                        val db = state.eq.getOrElse(b) { 0 }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MixerBg)
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(eqLabels[b], color = TextMuted, fontSize = 10.sp)
                            Text(
                                text = if (db > 0) "+$db" else "$db",
                                color = if (db == 0) TextPrimary else AccentAmber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val nextDb = (db - 1).coerceIn(-12, 12)
                                        val list = state.eq.toMutableList().apply { this[b] = nextDb }
                                        state = state.copy(eq = list)
                                        DspApi.postJson(hostUrl, "/api/eq", """{"band":$b,"db":$nextDb}""") { ok, msg ->
                                            statusText = if (ok) "EQ ${eqLabels[b]}: $nextDb" else "ERR: ${msg.take(30)}"
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(28.dp),
                                    border = BorderStroke(1.dp, MixerBorder)
                                ) { Text("-", color = TextPrimary, fontSize = 13.sp) }
                                OutlinedButton(
                                    onClick = {
                                        val nextDb = (db + 1).coerceIn(-12, 12)
                                        val list = state.eq.toMutableList().apply { this[b] = nextDb }
                                        state = state.copy(eq = list)
                                        DspApi.postJson(hostUrl, "/api/eq", """{"band":$b,"db":$nextDb}""") { ok, msg ->
                                            statusText = if (ok) "EQ ${eqLabels[b]}: $nextDb" else "ERR: ${msg.take(30)}"
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(28.dp),
                                    border = BorderStroke(1.dp, MixerBorder)
                                ) { Text("+", color = TextPrimary, fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presetNames.forEachIndexed { idx, label ->
                FilterChip(
                    selected = state.preset == idx,
                    onClick = {
                        state = state.copy(preset = idx)
                        DspApi.postJson(hostUrl, "/api/preset", """{"preset":$idx}""") { ok, msg ->
                            statusText = if (ok) "PRESET $label" else "ERR: ${msg.take(30)}"
                        }
                    },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentTeal.copy(alpha = 0.22f),
                        selectedLabelColor = AccentTeal
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
fun MixerCurveCanvas(
    eqDb: List<Int>,
    activeGainDb: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val gridColor = Color(0xFF1D293B)
        for (i in 1..4) {
            val x = size.width * (i / 5f)
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        }
        drawLine(Color(0xFF364863), Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.5f)

        val centers = listOf(0.10f, 0.30f, 0.50f, 0.72f, 0.90f)
        val path = Path()
        val fillPath = Path()
        val steps = 64

        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * size.width
            var sum = 0f
            for (b in 0..4) {
                val bandDb = eqDb.getOrElse(b) { 0 }.toFloat()
                val d = (t - centers[b]) * 9f
                sum += bandDb * exp(-(d * d).toDouble()).toFloat()
            }
            val gNorm = (t - 0.5f) * 3.5f
            val gainBell = exp(-(gNorm * gNorm).toDouble()).toFloat()
            val totalDb = (sum * 0.7f) + (activeGainDb * 0.35f * gainBell)
            val y = (midY - (totalDb / 14f) * (size.height * 0.42f))
                .coerceIn(8f, size.height - 8f)

            if (i == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(AccentCyan.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = AccentCyan,
            style = Stroke(width = 3f)
        )
    }
}
