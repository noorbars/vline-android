package com.vpnclient.app.vpn.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object RealDelayProbe {

    private const val PROBE_URL = "https://www.gstatic.com/generate_204"
    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()

    private fun getProbeClient(httpPort: Int, timeoutMs: Long): OkHttpClient {
        val key = "$httpPort:$timeoutMs"
        return clientCache.getOrPut(key) {
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", httpPort))
            OkHttpClient.Builder()
                .proxy(proxy)
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }

    data class ProbeResult(
        val avgDelayMs: Long,
        val successCount: Int,
        val totalCount: Int
    ) {
        val isHealthy: Boolean get() = successCount > 0
        val hasZeroPacketLoss: Boolean get() = successCount == totalCount && totalCount > 0
    }

    /**
     * Runs multiple consecutive HTTPS probes through the local Xray proxy to detect packet loss.
     * Forces Connection: close so each attempt tests a fresh round-trip instead of masking loss over Keep-Alive.
     */
    suspend fun testRealDelayStable(
        httpPort: Int = 10809,
        timeoutMs: Long = 2200L,
        attempts: Int = 2
    ): ProbeResult = withContext(Dispatchers.IO) {
        var successCount = 0
        var totalDelay = 0L
        repeat(attempts) {
            val d = testRealDelay(httpPort = httpPort, timeoutMs = timeoutMs, closeConnection = true)
            if (d > 0) {
                successCount++
                totalDelay += d
            }
        }
        val avg = if (successCount > 0) totalDelay / successCount else -1L
        ProbeResult(avgDelayMs = avg, successCount = successCount, totalCount = attempts)
    }

    /**
     * Measures HTTP Real Delay to https://www.gstatic.com/generate_204 through the local Xray HTTP proxy port.
     */
    suspend fun testRealDelay(
        httpPort: Int = 10809,
        timeoutMs: Long = 2500L,
        closeConnection: Boolean = false
    ): Long = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val client = getProbeClient(httpPort, timeoutMs)

            val requestBuilder = Request.Builder()
                .url(PROBE_URL)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .header("Cache-Control", "no-cache")
            if (closeConnection) {
                requestBuilder.header("Connection", "close")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.isSuccessful || response.code == 204) {
                    System.currentTimeMillis() - start
                } else {
                    -1L
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            -1L
        }
    }
}
