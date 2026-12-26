package com.arum.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF060A12)
                ) {
                    ArumControlPanel()
                }
            }
        }
    }
}

private object ArumHttp {
    fun getState(baseUrl: String): JSONObject? {
        return try {
            val clean = baseUrl.trim().trimEnd('/')
            val conn = (URL("$clean/api/state").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1500
                readTimeout = 1500
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                ""
            }
            conn.disconnect()
            if (body.isNotBlank()) JSONObject(body) else null
        } catch (_: Exception) {
            null
        }
    }

    fun postControl(baseUrl: String, jsonBody: String): JSONObject? {
        return try {
            val clean = baseUrl.trim().trimEnd('/')
            val conn = (URL("$clean/api/control").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 1800
                readTimeout = 1800
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                ""
            }
            conn.disconnect()
            if (body.isNotBlank()) JSONObject(body) else null
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun ArumControlPanel() {
    val scope = rememberCoroutineScope()

    var baseUrl by remember { mutableStateOf("http://192.168.4.1") }
    var connected by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Menunggu koneksi AP...") }
    var selectedTab by remember { mutableIntStateOf(0) }

    var masterVol by remember { mutableFloatStateOf(0.70f) }
    var routeDsp by remember { mutableIntStateOf(15) }
    var routeMic by remember { mutableIntStateOf(15) }
    var routeFx by remember { mutableIntStateOf(3) }
    var lockDsp by remember { mutableStateOf(false) }
    var lockMic by remember { mutableStateOf(false) }
    var lockFx by remember { mutableStateOf(false) }
    var presetScope by remember { mutableIntStateOf(0) }
    var activePreset by remember { mutableIntStateOf(0) }
    var micEnabled by remember { mutableStateOf(true) }
    var fxMode by remember { mutableIntStateOf(0) }
    var fxMix by remember { mutableFloatStateOf(0.25f) }

    // Cegah polling menimpa UI segera setelah tombol/chip ditekan
    var lastSentMs by remember { mutableLongStateOf(0L) }

    fun applyStateJson(j: JSONObject) {
        masterVol = j.optDouble("master", masterVol.toDouble()).toFloat().coerceIn(0f, 1.15f)
        activePreset = j.optInt("preset", activePreset)
        routeDsp = j.optInt("routeDsp", routeDsp) and 0x0F
        routeMic = j.optInt("routeMic", routeMic) and 0x0F
        routeFx = j.optInt("routeFx", routeFx) and 0x0F
        lockDsp = j.optBoolean("lockDsp", lockDsp)
        lockMic = j.optBoolean("lockMic", lockMic)
        lockFx = j.optBoolean("lockFx", lockFx)

        j.optJSONObject("mic")?.let { micObj ->
            micEnabled = micObj.optBoolean("enabled", micEnabled)
        }
        j.optJSONObject("fx")?.let { fxObj ->
            fxMode = fxObj.optInt("mode", fxMode)
            fxMix = fxObj.optDouble("mix", fxMix.toDouble()).toFloat().coerceIn(0f, 0.85f)
        }
    }

    fun send(payload: String, optimisticUpdate: (() -> Unit)? = null) {
        optimisticUpdate?.invoke()
        lastSentMs = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            val res = ArumHttp.postControl(baseUrl, payload)
            withContext(Dispatchers.Main) {
                if (res != null) {
                    connected = true
                    statusText = "OK -> ${baseUrl.trim()}"
                    applyStateJson(res)
                } else {
                    statusText = "Gagal kirim ke ${baseUrl.trim()}"
                }
            }
        }
    }

    LaunchedEffect(baseUrl) {
        while (true) {
            val j = withContext(Dispatchers.IO) { ArumHttp.getState(baseUrl) }
            if (j != null) {
                connected = true
                statusText = "LIVE (${j.optString("screen", "DSP")})"
                if (System.currentTimeMillis() - lastSentMs > 750L) {
                    applyStateJson(j)
                }
            } else {
                connected = false
                statusText = "Offline / cek IP AP"
            }
            delay(650L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060A12))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header IP + status
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
            shape = RoundedCornerShape(14.dp)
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
                    Text(
                        text = "ARUM AUDIO v12.17",
                        color = Color(0xFF22D3EE),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = if (connected) "CONNECTED" else "OFFLINE",
                        color = if (connected) Color(0xFF4ADE80) else Color(0xFFF87171),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    singleLine = true,
                    label = { Text("ESP32-S3 Base URL") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = statusText,
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        }

        // Tab navigasi
        val tabs = listOf("DSP & ROUTE", "MIC", "FX")
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF0E1624),
            contentColor = Color(0xFF22D3EE)
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        ArumPresetScopeBar(
                            presetScope = presetScope,
                            activePreset = activePreset,
                            onSelectScope = { presetScope = it },
                            onApplyPreset = { id ->
                                activePreset = id
                                send("{\"preset\":$id,\"presetScope\":$presetScope}")
                            }
                        )
                    }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "MASTER VOLUME: ${(masterVol * 100).toInt()}%",
                                    color = Color(0xFFF8FAFC),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Slider(
                                    value = masterVol,
                                    onValueChange = { masterVol = it },
                                    onValueChangeFinished = {
                                        send("{\"master\":$masterVol}")
                                    },
                                    valueRange = 0f..1.15f
                                )
                            }
                        }
                    }
                    item {
                        ArumDomainRouteLockCard(
                            title = "DSP ROUTE (CH1–CH4)",
                            accentColor = Color(0xFF22D3EE),
                            routeMask = routeDsp,
                            locked = lockDsp,
                            routeKey = "routeDsp",
                            lockKey = "lockDsp",
                            onOptimisticMask = { routeDsp = it },
                            onOptimisticLock = { lockDsp = it },
                            onSendControl = { payload, opt -> send(payload, opt) }
                        )
                    }
                }

                1 -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "MIC INPUT",
                                    color = Color(0xFFF59E0B),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Button(
                                    onClick = {
                                        val next = !micEnabled
                                        send("{\"micEn\":$next}") { micEnabled = next }
                                    }
                                ) {
                                    Text(if (micEnabled) "ON" else "OFF", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    item {
                        ArumDomainRouteLockCard(
                            title = "MIC ROUTE (CH1–CH4)",
                            accentColor = Color(0xFFF59E0B),
                            routeMask = routeMic,
                            locked = lockMic,
                            routeKey = "routeMic",
                            lockKey = "lockMic",
                            onOptimisticMask = { routeMic = it },
                            onOptimisticLock = { lockMic = it },
                            onSendControl = { payload, opt -> send(payload, opt) }
                        )
                    }
                }

                2 -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "FX MODE",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(0 to "OFF", 1 to "ECHO", 2 to "REVERB").forEach { (modeId, lbl) ->
                                        Button(
                                            onClick = {
                                                send("{\"fxMode\":$modeId}") { fxMode = modeId }
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (fxMode == modeId) Color(0xFF0284C7) else Color(0xFF1E293B)
                                            )
                                        ) {
                                            Text(lbl, fontSize = 11.sp)
                                        }
                                    }
                                }
                                Text(
                                    text = "FX MIX: ${(fxMix * 100).toInt()}%",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp
                                )
                                Slider(
                                    value = fxMix,
                                    onValueChange = { fxMix = it },
                                    onValueChangeFinished = {
                                        send("{\"fxMix\":$fxMix}")
                                    },
                                    valueRange = 0f..0.85f
                                )
                            }
                        }
                    }
                    item {
                        ArumDomainRouteLockCard(
                            title = "FX ROUTE (CH1–CH4)",
                            accentColor = Color(0xFF38BDF8),
                            routeMask = routeFx,
                            locked = lockFx,
                            routeKey = "routeFx",
                            lockKey = "lockFx",
                            onOptimisticMask = { routeFx = it },
                            onOptimisticLock = { lockFx = it },
                            onSendControl = { payload, opt -> send(payload, opt) }
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
fun ArumDomainRouteLockCard(
    title: String,
    accentColor: Color,
    routeMask: Int,
    locked: Boolean,
    routeKey: String,
    lockKey: String,
    onOptimisticMask: (Int) -> Unit,
    onOptimisticLock: (Boolean) -> Unit,
    onSendControl: (String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val nextLocked = !locked

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
        border = BorderStroke(
            1.dp,
            if (locked) Color(0xFFDC2626).copy(alpha = 0.75f) else accentColor.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(14.dp)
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
                Text(
                    text = title,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Button(
                    onClick = {
                        onSendControl("{\"$lockKey\":$nextLocked}") {
                            onOptimisticLock(nextLocked)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (locked) Color(0xFF991B1B) else Color(0xFF1E293B),
                        contentColor = Color(0xFFF8FAFC)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (locked) "LOCKED" else "UNLOCKED",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (ch in 0..3) {
                    val bit = 1 shl ch
                    val enabled = (routeMask and bit) != 0
                    FilterChip(
                        selected = enabled,
                        onClick = {
                            val nextMask = if (enabled) (routeMask and bit.inv()) else (routeMask or bit)
                            onSendControl("{\"$routeKey\":$nextMask}") {
                                onOptimisticMask(nextMask)
                            }
                        },
                        label = {
                            Text(
                                text = "CH${ch + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.24f),
                            selectedLabelColor = Color(0xFFF8FAFC),
                            containerColor = Color(0xFF090E17),
                            labelColor = Color(0xFF94A3B8)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ArumPresetScopeBar(
    presetScope: Int,
    activePreset: Int,
    onSelectScope: (Int) -> Unit,
    onApplyPreset: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1624)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "PRESET SCOPE (TIDAK MENIMPA DOMAIN TERKUNCI)",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0 to "EQ+Gain", 1 to "+FX", 2 to "+MIC").forEach { (scopeVal, label) ->
                    val selected = presetScope == scopeVal
                    Button(
                        onClick = { onSelectScope(scopeVal) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF0284C7) else Color(0xFF1E293B),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(label, fontSize = 11.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0 to "Flat", 1 to "Horek", 2 to "Vocal", 3 to "Live PA").forEach { (presetId, label) ->
                    val isActive = activePreset == presetId
                    OutlinedButton(
                        onClick = { onApplyPreset(presetId) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isActive) Color(0xFF22D3EE) else Color(0xFF334155)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = if (isActive) Color(0xFF22D3EE) else Color(0xFFF8FAFC)
                        )
                    }
                }
            }
        }
    }
}
