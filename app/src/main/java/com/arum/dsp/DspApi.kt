package com.arum.dsp

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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

                val url = URL("$cleanBase$cleanPath$query")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 3500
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
}
