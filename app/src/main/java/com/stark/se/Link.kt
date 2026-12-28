package com.stark.se

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class StarkLink(private val host: String) {
    init { require(host.split('.').let { it.size == 4 && it.all { p -> (p.toIntOrNull() ?: -1) in 0..255 } }) { "Enter an IPv4 address" } }
    suspend fun telemetry(): JSONObject = withContext(Dispatchers.IO) {
        val c = URL("http://$host/api/status").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 900; c.readTimeout = 900
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }
}
