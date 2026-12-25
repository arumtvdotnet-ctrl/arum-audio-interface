package com.arum.dsp

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DspState(
    val vol: Int = 75,
    val preset: Int = 0,
    val inputSource: Int = 0,
    val inputGain: Float = 0f,
    val mute: List<Boolean> = List(4) { false },
    val gain: List<Int> = List(4) { 0 },
    val eq: List<Int> = List(5) { 0 },
    val txTrim: String = "0.05"
)

object DspApi {
    fun sendCommand(
        baseUrl: String,
        path: String,
        params: Map<String, String> = emptyMap(),
        callback: (Boolean, String) -> Unit
    ) {
        Thread {
            try {
                val cleanBase = baseUrl.trim().trimEnd('/')
                val cleanPath = if (path.startsWith("/")) path else "/$path"
                val query = if (params.isEmpty()) {
                    ""
                } else {
                    params.entries.joinToString("&", prefix = "?") { (k, v) ->
                        val ek = URLEncoder.encode(k, "UTF-8")
                        val ev = URLEncoder.encode(v, "UTF-8")
                        "$ek=$ev"
                    }
                }
                val conn = (URL("$cleanBase$cleanPath$query").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 2500
                    readTimeout = 2500
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                callback(code in 200..299, body.ifBlank { "HTTP $code" })
            } catch (e: Exception) {
                callback(false, e.message ?: "Connection error")
            }
        }.start()
    }

    fun postJson(
        baseUrl: String,
        path: String,
        jsonBody: String,
        callback: (Boolean, String) -> Unit
    ) {
        Thread {
            try {
                val cleanBase = baseUrl.trim().trimEnd('/')
                val cleanPath = if (path.startsWith("/")) path else "/$path"
                val conn = (URL("$cleanBase$cleanPath").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 2500
                    readTimeout = 2500
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                callback(code in 200..299, body.ifBlank { "HTTP $code" })
            } catch (e: Exception) {
                callback(false, e.message ?: "Connection error")
            }
        }.start()
    }

    fun parseStateJson(raw: String): DspState? {
        return try {
            val j = JSONObject(raw)
            val muteArr = j.optJSONArray("mute")
            val gainArr = j.optJSONArray("gain")
            val eqArr = j.optJSONArray("eq")
            val src = when {
                j.has("input") -> j.optInt("input", 0)
                j.has("source") -> j.optInt("source", 0)
                else -> 0
            }.coerceIn(0, 3)
            val inGain = when {
                j.has("inputGain") -> j.optDouble("inputGain", 0.0).toFloat()
                j.has("inGain") -> j.optDouble("inGain", 0.0).toFloat()
                else -> 0f
            }.coerceIn(-24f, 12f)

            DspState(
                vol = j.optInt("vol", 75).coerceIn(0, 100),
                preset = j.optInt("preset", 0).coerceIn(0, 3),
                inputSource = src,
                inputGain = inGain,
                mute = List(4) { i -> muteArr?.optBoolean(i, false) ?: false },
                gain = List(4) { i -> gainArr?.optInt(i, 0) ?: 0 },
                eq = List(5) { i -> eqArr?.optInt(i, 0) ?: 0 },
                txTrim = if (j.has("txTrim")) j.optDouble("txTrim", 0.05).toString() else "0.05"
            )
        } catch (_: Exception) {
            null
        }
    }
}
