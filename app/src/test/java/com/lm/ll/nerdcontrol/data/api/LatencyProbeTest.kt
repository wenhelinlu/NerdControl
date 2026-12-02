package com.lm.ll.nerdcontrol.data.api

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

class LatencyProbeTest {

    @Test
    fun averagesMinMaxAndJitterOverTheSamples() {
        val result = LatencyResult(host = "203.0.113.10", port = 22, samples = listOf(40, 44, 52, 48), failures = 1)
        assertEquals(46, result.average)
        assertEquals(40, result.min)
        assertEquals(52, result.max)
        // |44-40| + |52-44| + |48-52| = 4 + 8 + 4 = 16, over 3 gaps.
        assertEquals(5, result.jitter)
        assertTrue(result.reachable)
        assertEquals(1, result.failures)
    }

    @Test
    fun reportsUnreachableWhenEverySampleTimedOut() {
        val result = LatencyResult(host = "203.0.113.99", port = 22, samples = emptyList(), failures = 5)
        assertFalse(result.reachable)
        assertEquals(0, result.average)
        assertEquals(0, result.jitter)
    }

    @Test
    fun singleSampleHasNoJitter() {
        val result = LatencyResult(host = "203.0.113.10", port = 22, samples = listOf(120), failures = 0)
        assertEquals(120, result.average)
        assertEquals(0, result.jitter)
    }

    @Test
    fun measuresAgainstAListeningSocket() = runBlocking {
        // A local listener completes the handshake immediately, so this pins the
        // happy path without depending on the network.
        ServerSocket(0).use { server ->
            val result = LatencyProbe.measure("127.0.0.1", server.localPort, samples = 2)
            assertTrue(result.reachable)
            assertEquals(2, result.samples.size)
            assertEquals(0, result.failures)
            assertEquals(server.localPort, result.port)
            assertTrue("expected a sub-second local handshake, got ${result.samples}", result.average < 1000)
        }
    }

    @Test
    fun aRefusedPortStillCountsAsReachable() = runBlocking {
        // Bind then close to obtain a port nothing is listening on. The RST that
        // comes back proves the round trip, which is exactly the semantic the
        // probe relies on: the host is up even though sshd is not.
        val deadPort = ServerSocket(0).use { it.localPort }
        val result = LatencyProbe.measure("127.0.0.1", deadPort, samples = 1)
        assertTrue("connection refused should count as a reply", result.reachable)
    }

    @Test
    fun blankHostIsTreatedAsUnreachableWithoutWaiting() = runBlocking {
        val result = LatencyProbe.measure("   ", port = 22, samples = 2)
        assertFalse(result.reachable)
        assertEquals(2, result.failures)
        assertTrue(result.samples.isEmpty())
    }

    @Test
    fun defaultsToSshPortWhenThePanelReportsOne() {
        assertEquals(22, LatencyProbe.defaultPort(null))
        assertEquals(21988, LatencyProbe.defaultPort(21988))
    }

    @Test
    fun acceptsAnIpv6LiteralInBrackets() = runBlocking {
        // KiwiVM reports v6 addresses unbracketed, but a user can paste one from
        // a URL. Stripping the brackets keeps InetSocketAddress from throwing.
        val result = LatencyProbe.measure("[::1]", port = 1, samples = 1)
        assertEquals("::1", result.host)
    }
}
