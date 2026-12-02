package com.lm.ll.nerdcontrol.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** One latency test result. Times are in milliseconds. */
data class LatencyResult(
    val host: String,
    val port: Int,
    /** Round-trip samples that completed, in order. */
    val samples: List<Long>,
    /** Hosts that answered nothing at all; [samples] is empty in that case. */
    val failures: Int,
) {
    val reachable: Boolean get() = samples.isNotEmpty()
    val min: Long get() = samples.minOrNull() ?: 0L
    val max: Long get() = samples.maxOrNull() ?: 0L
    val average: Long get() = if (samples.isEmpty()) 0L else samples.sum() / samples.size

    /**
     * Mean absolute difference between consecutive samples. This is the figure
     * that actually predicts how a terminal session feels; a steady 180 ms is
     * fine, a 40-300 ms spread is not.
     */
    val jitter: Long
        get() {
            if (samples.size < 2) return 0L
            val deltas = samples.zipWithNext { a, b -> kotlin.math.abs(b - a) }
            return deltas.sum() / deltas.size
        }
}

/**
 * Measures latency as the time a TCP handshake takes, not ICMP echo.
 *
 * This is deliberate and is the only thing an unrooted Android app can do:
 * raw sockets need CAP_NET_RAW, so `ping` is unavailable to third-party apps
 * (and `Runtime.exec("ping")` fails the same way). A completed TCP handshake
 * is one network round trip plus the server's SYN-ACK scheduling, so it reads
 * a few milliseconds above `ping` but is far more relevant — it measures
 * whether the VPS is actually accepting connections.
 *
 * A closed port is NOT a failure signal: most hosts answer a SYN to a closed
 * port with RST, which still proves the round trip. Only a timeout counts as a
 * failure, since that is the case where nothing came back.
 */
object LatencyProbe {

    private const val SAMPLES = 5
    private const val CONNECT_TIMEOUT_MS = 3000
    private const val GAP_MS = 250L

    /** SSH is the port we can name with most confidence and is open on every plan. */
    fun defaultPort(sshPort: Int?): Int = sshPort ?: 22

    suspend fun measure(
        host: String,
        port: Int = 22,
        samples: Int = SAMPLES,
    ): LatencyResult = withContext(Dispatchers.IO) {
        val target = host.trim().removeSurrounding("[", "]")
        if (target.isBlank()) {
            return@withContext LatencyResult(host = host, port = port, samples = emptyList(), failures = samples)
        }

        val times = mutableListOf<Long>()
        var failures = 0
        // The first handshake always pays extra: the socket gets its route, the
        // radio may still be in a low-power state, and ART is still warming the
        // TLS/Inet code paths. Measured runs showed a first sample around 110 ms
        // against 13 ms for the rest, which would otherwise dominate both the
        // average and the jitter. Burn one connection that we do not record.
        connectOnce(target, port)
        repeat(samples) { index ->
            if (index > 0) delay(GAP_MS)
            val elapsed = connectOnce(target, port)
            if (elapsed == null) failures++ else times += elapsed
        }
        LatencyResult(host = target, port = port, samples = times, failures = failures)
    }

    /**
     * Returns the handshake time, or null when nothing answered within the
     * timeout. A refused connection still counts: the RST came back, so the
     * round trip did happen even though no port is listening.
     */
    private fun connectOnce(host: String, port: Int): Long? {
        val socket = Socket()
        val started = System.nanoTime()
        return try {
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            (System.nanoTime() - started) / 1_000_000
        } catch (e: java.net.SocketTimeoutException) {
            // Nothing came back at all — this is the only real failure.
            null
        } catch (e: java.net.ConnectException) {
            // RST: the host is up and answered, it just has no listener here.
            (System.nanoTime() - started) / 1_000_000
        } catch (e: java.io.IOException) {
            null
        } finally {
            runCatching { socket.close() }
        }
    }
}
