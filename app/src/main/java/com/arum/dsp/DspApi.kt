package com.arum.dsp

import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class FxMeta(
    val id: String,
    val name: String,
    val min: Float = 0f,
    val max: Float = 100f,
    val step: Float = 1f,
    val unit: String = ""
)

data class DspCaps(
    val channels: Int = 4,
    val peqBands: Int = 5,
    val inputGainMin: Float = -24f,
    val inputGainMax: Float = 12f
)

data class DspState(
    val vol: Int = 75,
    val preset: Int = 0,
    val inputSource: Int = 0,
    val inputGain: Float = 0f,
    val mute: List<Boolean> = List(4) { false },
    val gain: List<Int> = List(4) { 0 },
    val eq: List<Int> = List(5) { 0 },
    val txTrim: String = "0.05",
    val schemaVersion: Int = 1,
    val xoverFreq: List<Int> = emptyList(),
    val xoverType: List<String> = emptyList(),
    val fxValues: Map<String, Float> = emptyMap(),
    val caps: DspCaps = DspCaps(),
    val fxMeta: List<FxMeta> = emptyList()
)

private fun JSONArray?.toBoolList(minSize: Int, defaultVal: Boolean): List<Boolean> {
    val out = ArrayList<Boolean>(maxOf(minSize, this?.length() ?: 0))
    if (this != null) {
        for (i in 0 until length()) out.add(optBoolean(i, defaultVal))
    }
    while (out.size < minSize) out.add(defaultVal)
    return out
}

private fun JSONArray?.toIntList(minSize: Int, defaultVal: Int): List<Int> {
    val out = ArrayList<Int>(maxOf(minSize, this?.length() ?: 0))
    if (this != null) {
        for (i in 0 until length()) out.add(optInt(i, defaultVal))
    }
    while (out.size < minSize) out.add(defaultVal)
    return out
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) out.add(optString(i, ""))
    return out
}

fun parseDspState(raw: String): DspState {
    val obj = JSONObject(raw)
    val txTrimRaw = if (obj.has("txTrim") && !obj.isNull("txTrim")) {
        obj.opt("txTrim").toString()
    } else {
        "0.05"
    }

    val capsObj = obj.optJSONObject("caps")
    val caps = DspCaps(
        channels = capsObj?.optInt("channels", 4) ?: 4,
        peqBands = capsObj?.optInt("peqBands", 5) ?: 5,
        inputGainMin = (capsObj?.optDouble("inputGainMin", -24.0) ?: -24.0).toFloat(),
        inputGainMax = (capsObj?.optDouble("inputGainMax", 12.0) ?: 12.0).toFloat()
    )

    val fxMetaList = mutableListOf<FxMeta>()
    obj.optJSONArray("fxMeta")?.let { arr ->
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id", "")
            if (id.isNotEmpty()) {
                fxMetaList += FxMeta(
                    id = id,
                    name = item.optString("name", id),
                    min = (item.optDouble("min", 0.0)).toFloat(),
                    max = (item.optDouble("max", 100.0)).toFloat(),
                    step = (item.optDouble("step", 1.0)).toFloat(),
                    unit = item.optString("unit", "")
                )
            }
        }
    }

    val fxValuesMap = mutableMapOf<String, Float>()
    obj.optJSONObject("fxValues")?.let { fxObj ->
        val keys = fxObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            fxValuesMap[k] = fxObj.optDouble(k, 0.0).toFloat()
        }
    }

    return DspState(
        vol = obj.optInt("vol", 75),
        preset = obj.optInt("preset", 0),
        inputSource = obj.optInt("inputSource", 0),
        inputGain = obj.optDouble("inputGain", 0.0).toFloat(),
        mute = obj.optJSONArray("mute").toBoolList(4, false),
        gain = obj.optJSONArray("gain").toIntList(4, 0),
        eq = obj.optJSONArray("eq").toIntList(5, 0),
        txTrim = txTrimRaw,
        schemaVersion = obj.optInt("schemaVersion", 1),
        xoverFreq = obj.optJSONArray("xoverFreq").toIntList(0, 0),
        xoverType = obj.optJSONArray("xoverType").toStringList(),
        fxValues = fxValuesMap,
        caps = caps,
        fxMeta = fxMetaList
    )
}

class DspApi(
    private val baseUrl: String = "http://192.168.4.1",
    private val connectTimeoutMs: Int = 1500,
    private val readTimeoutMs: Int = 2500
) {
    fun getState(): Result<DspState> = runCatching {
        val conn = (URL("$baseUrl/api/state").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
        }
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseDspState(body)
        } finally {
            conn.disconnect()
        }
    }

    fun postJson(path: String, payload: JSONObject): Result<DspState> = runCatching {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (body.trim().startsWith("{")) parseDspState(body) else getState().getOrThrow()
        } finally {
            conn.disconnect()
        }
    }

    fun setInput(source: Int, gainDb: Float): Result<DspState> =
        postJson(
            "/api/input",
            JSONObject()
                .put("inputSource", source)
                .put("inputGain", gainDb)
        )

    fun setFx(id: String, value: Float): Result<DspState> =
        postJson(
            "/api/fx",
            JSONObject()
                .put("id", id)
                .put("value", value)
        )

    fun setVol(vol: Int): Result<DspState> =
        postJson("/api/gain", JSONObject().put("vol", vol))

    fun setTxTrim(trim: String): Result<DspState> {
        val encoded = URLEncoder.encode(trim, "UTF-8")
        return postJson("/api/trim?val=$encoded", JSONObject().put("txTrim", trim))
    }
}
