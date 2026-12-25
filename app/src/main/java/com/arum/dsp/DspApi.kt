package com.arum.dsp

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class FxMeta(
    val id: String,
    val name: String,
    val min: Int,
    val max: Int,
    val step: Int,
    val unit: String
)

data class DspState(
    val schemaVersion: Int = 1,
    val vol: Int = 75,
    val preset: Int = 0,
    val inputSource: Int = 0,
    val inputGain: Float = 0f,
    val txTrim: String = "",
    val chSelected: Int = 0,
    val screen: String = "HOME",
    val staIp: String = "",
    val micVoice: Int = 0,
    val mute: List<Boolean> = List(4) { false },
    val gain: List<Int> = List(4) { 0 },
    val eq: List<Int> = List(5) { 0 },
    val xoverFreq: List<Int> = List(4) { 120 },
    val xoverType: List<String> = listOf("LPF", "BPF", "BPF", "HPF"),
    val fx: List<Int> = emptyList(),
    val fxValues: Map<String, Int> = emptyMap(),
    val fxMeta: List<FxMeta> = emptyList(),
    val channels: Int = 4,
    val peqBands: Int = 5,
    val inputGainMin: Float = -24f,
    val inputGainMax: Float = 12f
)

class DspApi(private val baseUrl: String) {

    fun getState(): Result<DspState> = runCatching {
        val url = URL("${baseUrl.trimEnd('/')}/api/state")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 2500
            readTimeout = 3500
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = readAll(stream)
            if (code !in 200..299) error("HTTP $code: $body")
            parseState(body)
        } finally {
            conn.disconnect()
        }
    }

    fun postJson(path: String, payload: JSONObject): Result<DspState> =
        postJson(path, payload.toString())

    fun postJson(path: String, rawJson: String): Result<DspState> = runCatching {
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        val url = URL("${baseUrl.trimEnd('/')}$cleanPath")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 2500
            readTimeout = 3500
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(rawJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = readAll(stream)
            if (code !in 200..299) error("HTTP $code: $body")
            parseState(body)
        } finally {
            conn.disconnect()
        }
    }

    fun setInput(source: Int? = null, gainDb: Float? = null): Result<DspState> =
        postJson("/api/input", JSONObject().apply {
            source?.let {
                put("inputSource", it)
                put("input", it)
            }
            gainDb?.let { put("inputGain", it.toDouble()) }
        })

    fun setMute(ch: Int, mute: Boolean): Result<DspState> =
        postJson("/api/mute", JSONObject().apply {
            put("ch", ch)
            put("mute", mute)
        })

    fun setAllMute(allMute: Boolean): Result<DspState> =
        postJson("/api/mute", JSONObject().apply {
            if (allMute) put("allMute", true) else put("allUnmute", true)
        })

    fun setVol(vol: Int): Result<DspState> =
        postJson("/api/gain", JSONObject().apply { put("vol", vol) })

    fun setChannelGain(ch: Int, gainDb: Int): Result<DspState> =
        postJson("/api/gain", JSONObject().apply {
            put("ch", ch)
            put("gain", gainDb)
        })

    fun setEqBand(band: Int, gainDb: Int): Result<DspState> =
        postJson("/api/eq", JSONObject().apply {
            put("band", band)
            put("gain", gainDb)
        })

    fun setCrossover(ch: Int, freqHz: Int, type: String? = null): Result<DspState> =
        postJson("/api/xover", JSONObject().apply {
            put("ch", ch)
            put("freq", freqHz)
            type?.let { put("type", it) }
        })

    fun setFx(id: String, value: Float): Result<DspState> =
        postJson("/api/fx", JSONObject().apply {
            put("id", id)
            put("value", value.toDouble())
        })

    fun setMicVoice(voiceIdx: Int): Result<DspState> =
        postJson("/api/fx", JSONObject().apply { put("micVoice", voiceIdx) })

    fun setPreset(preset: Int): Result<DspState> =
        postJson("/api/preset", JSONObject().apply { put("preset", preset) })

    fun encodeQuery(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    private fun readAll(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseState(raw: String): DspState {
        val obj = JSONObject(raw)
        val muteArr = obj.optJSONArray("mute")
        val gainArr = obj.optJSONArray("gain")
        val eqArr = obj.optJSONArray("eq")
        val xoFreqArr = obj.optJSONArray("xoverFreq")
        val xoTypeArr = obj.optJSONArray("xoverType")
        val fxArr = obj.optJSONArray("fx")
        val fxValsObj = obj.optJSONObject("fxValues")
        val fxMetaArr = obj.optJSONArray("fxMeta")
        val capsObj = obj.optJSONObject("caps")

        val muteList = (0 until 4).map { i -> muteArr?.optBoolean(i, false) ?: false }
        val gainList = (0 until 4).map { i -> gainArr?.optInt(i, 0) ?: 0 }
        val eqList = (0 until 5).map { i -> eqArr?.optInt(i, 0) ?: 0 }
        val xoFreqList = (0 until 4).map { i -> xoFreqArr?.optInt(i, 120) ?: 120 }
        val xoTypeList = (0 until 4).map { i -> xoTypeArr?.optString(i, "LPF") ?: "LPF" }
        val fxList = if (fxArr != null) (0 until fxArr.length()).map { i -> fxArr.optInt(i, 0) } else emptyList()

        val fxMap = linkedMapOf<String, Int>()
        if (fxValsObj != null) {
            val keys = fxValsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                fxMap[k] = fxValsObj.optInt(k, 0)
            }
        }

        val metaList = mutableListOf<FxMeta>()
        if (fxMetaArr != null) {
            for (i in 0 until fxMetaArr.length()) {
                val m: JSONObject = fxMetaArr.optJSONObject(i) ?: continue
                metaList.add(
                    FxMeta(
                        id = m.optString("id", ""),
                        name = m.optString("name", ""),
                        min = m.optInt("min", 0),
                        max = m.optInt("max", 100),
                        step = m.optInt("step", 1),
                        unit = m.optString("unit", "")
                    )
                )
            }
        }

        val inputSrc = if (obj.has("inputSource")) obj.optInt("inputSource", 0) else obj.optInt("input", 0)

        return DspState(
            schemaVersion = obj.optInt("schemaVersion", 1),
            vol = obj.optInt("vol", 75),
            preset = obj.optInt("preset", 0),
            inputSource = inputSrc,
            inputGain = obj.optDouble("inputGain", 0.0).toFloat(),
            txTrim = obj.optString("txTrim", ""),
            chSelected = obj.optInt("chSelected", 0),
            screen = obj.optString("screen", "HOME"),
            staIp = obj.optString("staIp", ""),
            micVoice = obj.optInt("micVoice", 0),
            mute = muteList,
            gain = gainList,
            eq = eqList,
            xoverFreq = xoFreqList,
            xoverType = xoTypeList,
            fx = fxList,
            fxValues = fxMap,
            fxMeta = metaList,
            channels = capsObj?.optInt("channels", 4) ?: 4,
            peqBands = capsObj?.optInt("peqBands", 5) ?: 5,
            inputGainMin = capsObj?.optDouble("inputGainMin", -24.0)?.toFloat() ?: -24f,
            inputGainMax = capsObj?.optDouble("inputGainMax", 12.0)?.toFloat() ?: 12f
        )
    }
}

fun JSONArray.toIntList(): List<Int> = (0 until length()).map { optInt(it, 0) }
