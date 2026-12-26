package com.arum.audio.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.log10

data class DspMeterState(
val vol: Int = 70,
val preset: Int = 0,
val inputGain: Float = -10.0f,
val inRms: Float = 0f,
val outRms: Float = 0f,
val clip: Boolean = false,
val eq: List<Int> = List(5) { 0 },
val mute: List<Boolean> = List(4) { false }
)

private suspend fun fetchDspMeterState(baseUrl: String): DspMeterState? = withContext(Dispatchers.IO) {
try {
val conn = (URL("${baseUrl.trimEnd('/')}/api/state").openConnection() as HttpURLConnection).apply {
connectTimeout = 400
readTimeout = 400
}
val body = conn.inputStream.bufferedReader().use { it.readText() }
conn.disconnect()
val j = JSONObject(body)
val eqArr = j.optJSONArray("eq")
val eq = List(5) { idx -> eqArr?.optInt(idx, 0) ?: 0 }
val muteArr = j.optJSONArray("mute")
val mute = List(4) { idx -> muteArr?.optBoolean(idx, false) ?: false }
DspMeterState(
vol = j.optInt("vol", 70),
preset = j.optInt("preset", 0),
inputGain = j.optDouble("inputGain", -10.0).toFloat(),
inRms = j.optDouble("inRms", 0.0).toFloat(),
outRms = j.optDouble("outRms", 0.0).toFloat(),
clip = j.optBoolean("clip", false),
eq = eq,
mute = mute
)
} catch (_: Exception) {
null
}
}

private suspend fun postDspEndpoint(
baseUrl: String,
path: String,
jsonBody: String = "{}"
): Boolean = withContext(Dispatchers.IO) {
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

@Composable
fun ArumLogoBadge(modifier: Modifier = Modifier) {
Row(
modifier = modifier,
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
Canvas(modifier = Modifier.size(30.dp)) {
val w = size.width
val h = size.height
drawCircle(color = Color(0xFF0B2545))
val bars = listOf(0.35f, 0.65f, 1.0f, 0.72f, 0.45f)
val gap = w * 0.05f
val barW = (w * 0.56f) / bars.size
val startX = w * 0.20f
bars.forEachIndexed { i, ratio ->
val bh = h * 0.56f * ratio
drawRoundRect(
color = if (i == 2) Color(0xFF22D3EE) else Color(0xFF4ADE80),
topLeft = Offset(startX + i * (barW + gap), (h - bh) / 2f),
size = Size(barW, bh),
cornerRadius = CornerRadius(2f, 2f)
)
}
}
Column {
Text(
text = "ARUM AUDIO",
color = Color(0xFF7CE8FF),
fontSize = 13.sp,
fontWeight = FontWeight.Bold
)
Text(
text = "DLMS DSP",
color = Color(0xFF94A3B8),
fontSize = 10.sp
)
}
}
}

@Composable
fun ArumSplashScreen(
onFinished: () -> Unit,
durationMs: Long = 1500L
) {
LaunchedEffect(Unit) {
delay(durationMs)
onFinished()
}

Box(
modifier = Modifier
.fillMaxSize()
.background(Color(0xFF05080D))
.clickable { onFinished() },
contentAlignment = Alignment.Center
) {
Column(
horizontalAlignment = Alignment.CenterHorizontally,
verticalArrangement = Arrangement.spacedBy(14.dp)
) {
Box(
modifier = Modifier
.size(104.dp)
.clip(CircleShape)
.background(Color(0xFF0B2545))
.border(2.dp, Color(0xFF22D3EE), CircleShape),
contentAlignment = Alignment.Center
) {
Canvas(modifier = Modifier.size(64.dp)) {
val bars = listOf(0.32f, 0.58f, 0.85f, 1.0f, 0.78f, 0.52f, 0.30f)
val gap = size.width * 0.05f
val barW = (size.width - gap * (bars.size - 1)) / bars.size
bars.forEachIndexed { i, ratio ->
val bh = size.height * ratio
drawRoundRect(
color = when (i) {
3 -> Color(0xFF22D3EE)
2, 4 -> Color(0xFF4ADE80)
else -> Color(0xFF38BDF8)
},
topLeft = Offset(i * (barW + gap), (size.height - bh) / 2f),
size = Size(barW, bh),
cornerRadius = CornerRadius(4f, 4f)
)
}
}
}
Text(
text = "ARUM AUDIO",
color = Color(0xFF7CE8FF),
fontSize = 24.sp,
fontWeight = FontWeight.ExtraBold
)
Text(
text = "4-CH DLMS DSP CONTROLLER",
color = Color(0xFF94A3B8),
fontSize = 12.sp
)
}
}
}

@Composable
fun ArumWithSplash(
baseUrl: String = "http://192.168.4.1",
content: @Composable () -> Unit
) {
var showSplash by remember { mutableStateOf(true) }
if (showSplash) {
ArumSplashScreen(onFinished = { showSplash = false })
} else {
Column(modifier = Modifier.fillMaxSize()) {
ArumLiveMonitorCard(
baseUrl = baseUrl,
modifier = Modifier.padding(12.dp)
)
Box(modifier = Modifier.weight(1f)) {
content()
}
}
}
}

@Composable
fun ArumLiveMonitorCard(
baseUrl: String = "http://192.168.4.1",
modifier: Modifier = Modifier
) {
var state by remember { mutableStateOf(DspMeterState()) }
var peakIn by remember { mutableFloatStateOf(0f) }
var peakOut by remember { mutableFloatStateOf(0f) }
val scope = rememberCoroutineScope()
var actionStatus by remember { mutableStateOf<String?>(null) }
var isBusy by remember { mutableStateOf(false) }

LaunchedEffect(baseUrl) {
while (isActive) {
fetchDspMeterState(baseUrl)?.let { next ->
state = next
peakIn = maxOf(next.inRms.coerceIn(0f, 1f), peakIn * 0.94f)
peakOut = maxOf(next.outRms.coerceIn(0f, 1f), peakOut * 0.94f)
}
delay(130)
}
}

val animIn by animateFloatAsState(state.inRms.coerceIn(0f, 1f), tween(90), label = "in")
val animOut by animateFloatAsState(state.outRms.coerceIn(0f, 1f), tween(90), label = "out")
val deltaDb = (20f * log10(state.outRms.coerceAtLeast(0.0001f) / state.inRms.coerceAtLeast(0.0001f))).coerceIn(-24f, 24f)
val eqLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")

Column(
modifier = modifier
.fillMaxWidth()
.background(Color(0xFF0E1520), RoundedCornerShape(10.dp))
.border(1.dp, Color(0xFF284B63), RoundedCornerShape(10.dp))
.padding(12.dp),
verticalArrangement = Arrangement.spacedBy(8.dp)
) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
ArumLogoBadge()
Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
Text(
text = "Δ ${if (deltaDb >= 0) "+" else ""}${"%.1f".format(deltaDb)} dB",
color = Color(0xFFE2E8F0),
fontSize = 12.sp,
fontWeight = FontWeight.Medium
)
Box(
modifier = Modifier
.background(if (state.clip) Color(0xFFB91C1C) else Color(0xFF1E293B), RoundedCornerShape(4.dp))
.padding(horizontal = 6.dp, vertical = 2.dp)
) {
Text(
text = if (state.clip) "CLIP" else "OK",
color = if (state.clip) Color.White else Color(0xFF4ADE80),
fontSize = 11.sp,
fontWeight = FontWeight.Bold
)
}
}
}

MeterRow("IN", animIn, peakIn, Color(0xFF22C55E))
MeterRow("OUT", animOut, peakOut, Color(0xFF06B6D4))

Row(
modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
state.eq.forEachIndexed { idx, gain ->
val norm = ((gain + 12f) / 24f).coerceIn(0f, 1f)
Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
Box(
modifier = Modifier
.fillMaxWidth()
.height(28.dp)
.background(Color(0xFF05080D), RoundedCornerShape(4.dp))
.border(1.dp, Color(0xFF334155), RoundedCornerShape(4.dp)),
contentAlignment = Alignment.BottomCenter
) {
Box(
modifier = Modifier
.fillMaxWidth()
.fillMaxHeight(norm)
.background(if (gain >= 0) Color(0xFF38BDF8) else Color(0xFFF59E0B), RoundedCornerShape(3.dp))
)
}
Text(eqLabels[idx], color = Color(0xFF94A3B8), fontSize = 9.sp)
Text("${if (gain > 0) "+" else ""}$gain", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
}
}
}

Row(
modifier = Modifier
.fillMaxWidth()
.padding(top = 4.dp),
horizontalArrangement = Arrangement.spacedBy(8.dp),
verticalAlignment = Alignment.CenterVertically
) {
Button(
onClick = {
if (isBusy) return@Button
scope.launch {
isBusy = true
actionStatus = "Menyimpan..."
val ok = postDspEndpoint(
baseUrl = baseUrl,
path = "/api/preset/save",
jsonBody = """{"slot":${state.preset}}"""
)
actionStatus = if (ok) "Preset #${state.preset + 1} tersimpan" else "Gagal simpan"
isBusy = false
}
},
enabled = !isBusy,
modifier = Modifier.weight(1f),
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xFF0E7490),
contentColor = Color.White
)
) {
Text("Simpan Preset", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}

Button(
onClick = {
if (isBusy) return@Button
scope.launch {
isBusy = true
actionStatus = "Reset..."
val ok = postDspEndpoint(
baseUrl = baseUrl,
path = "/api/reset"
)
actionStatus = if (ok) "Reset factory OK" else "Gagal reset"
isBusy = false
}
},
enabled = !isBusy,
modifier = Modifier.weight(1f),
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xFF7F1D1D),
contentColor = Color.White
)
) {
Text("Reset Factory", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}
}

actionStatus?.let { msg ->
Text(
text = msg,
color = if (msg.startsWith("Gagal")) Color(0xFFF87171) else Color(0xFF4ADE80),
fontSize = 10.sp
)
}
}
}

@Composable
private fun MeterRow(label: String, value: Float, peak: Float, baseColor: Color) {
Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
Canvas(
modifier = Modifier
.weight(1f)
.height(18.dp)
.background(Color(0xFF05080D), RoundedCornerShape(4.dp))
.border(1.dp, Color(0xFF334155), RoundedCornerShape(4.dp))
) {
val segCount = 24
val gap = 2.dp.toPx()
val segW = ((size.width - gap * (segCount - 1)) / segCount).coerceAtLeast(2f)
val active = (value * segCount).toInt().coerceIn(0, segCount)
val peakSeg = (peak * segCount).toInt().coerceIn(0, segCount - 1)
for (i in 0 until segCount) {
val col = when {
i >= (segCount * 0.85).toInt() -> Color(0xFFEF4444)
i >= (segCount * 0.65).toInt() -> Color(0xFFFACC15)
else -> baseColor
}
drawRoundRect(
color = if (i < active) col else Color(0xFF1E293B),
topLeft = Offset(i * (segW + gap), 3.dp.toPx()),
size = Size(segW, size.height - 6.dp.toPx()),
cornerRadius = CornerRadius(2f, 2f)
)
}
if (peak > 0.05f) {
drawRect(
color = Color.White,
topLeft = Offset(peakSeg * (segW + gap), 2.dp.toPx()),
size = Size(segW, size.height - 4.dp.toPx())
)
}
}
Text("${(value * 100).toInt()}%", color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.width(38.dp))
}
}

