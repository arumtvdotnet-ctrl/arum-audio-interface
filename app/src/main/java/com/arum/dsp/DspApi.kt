package com.arum.dsp

import java.net.HttpURLConnection
import java.net.URL

object DspApi {
    fun sendCommand(baseUrl: String, path: String, callback: (Boolean, String) -> Unit) {
        Thread {
            try {
                val cleanBase = baseUrl.trim().trimEnd('/')
                val cleanPath = if (path.startsWith("/")) path else "/$path"
                val url = URL("$cleanBase$cleanPath")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                }
                val code = conn.responseCode
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                callback(code in 200..299, body.ifBlank { "HTTP $code" })
            } catch (e: Exception) {
                callback(false, e.message ?: "Connection error")
            }
        }.start()
    }
}
