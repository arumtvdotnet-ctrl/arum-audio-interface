package com.arum.audio.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class ResolvedEndpoint(
    val baseUrl: String,
    val label: String,
    val isLan: Boolean
)

object ArumEndpointResolver {
    private const val AP_URL = "http://192.168.4.1"

    suspend fun resolve(
        preferredBaseUrl: String = AP_URL,
        extraCandidates: List<String> = emptyList()
    ): ResolvedEndpoint = withContext(Dispatchers.IO) {
        val candidates = buildList {
            add(normalizeUrl(preferredBaseUrl))
            extraCandidates.forEach { add(normalizeUrl(it)) }
            add(AP_URL)
        }.distinct()

        for (candidate in candidates) {
            if (isReachable(candidate)) {
                val isLan = !candidate.contains("192.168.4.1")
                val label = if (isLan) {
                    "LAN ${candidate.removePrefix("http://")}"
                } else {
                    "AP 192.168.4.1"
                }
                return@withContext ResolvedEndpoint(
                    baseUrl = candidate,
                    label = label,
                    isLan = isLan
                )
            }
        }

        ResolvedEndpoint(
            baseUrl = AP_URL,
            label = "AP 192.168.4.1",
            isLan = false
        )
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return AP_URL
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun isReachable(baseUrl: String): Boolean {
        return try {
            val conn = (URL("$baseUrl/api/state").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 450
                readTimeout = 450
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }
}
