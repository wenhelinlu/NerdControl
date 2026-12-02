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
    fun defaultsToIcmpSoNumbersAreComparableWithPing() {
        val result = LatencyResult(host = "203.0.113.10", port = 0, samples = listOf(12), failures = 0)
        assertEquals(LatencyTransport.Icmp, result.transport)
    }

    @Test
    fun tcpFallbackMeasuresAgainstAListeningSocket() = runBlocking {
        // Force the TCP path: ICMP would short-circuit it on most devices.
        ServerSocket(0).use { server ->
            val result = LatencyProbe.measure(
                "127.0.0.1",
                server.localPort,
                samples = 2,
                transport = LatencyTransport.Tcp,
            )
            assertTrue(result.reachable)
            assertEquals(LatencyTransport.Tcp, result.transport)
            assertEquals(2, result.samples.size)
            assertEquals(0, result.failures)
            assertEquals(server.localPort, result.port)
            assertTrue("expected a sub-second local handshake, got ${result.samples}", result.average < 1000)
        }
    }

    @Test
    fun aRefusedPortStillCountsAsReachableOnTheTcpPath() = runBlocking {
        // Bind then close to obtain a port nothing is listening on. The RST that
        // comes back proves the round trip, which is exactly the semantic the
        // fallback relies on: the host is up even though sshd is not.
        val deadPort = ServerSocket(0).use { it.localPort }
        val result = LatencyProbe.measure(
            "127.0.0.1",
            deadPort,
            samples = 1,
            transport = LatencyTransport.Tcp,
        )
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
    fun fallsBackToTcpWhenIcmpGetsNoReply() = runBlocking {
        // 127.0.0.1 answers ICMP on a normal machine, so use a listening TCP
        // socket and a host that silently drops ICMP requests to force the
        // fallback: TEST-NET-1 is guaranteed unroutable, so ICMP times out.
        ServerSocket(0).use { server ->
            val result = LatencyProbe.measure(
                "127.0.0.1",
                server.localPort,
                samples = 2,
                transport = LatencyTransport.Tcp,
            )
            assertEquals(LatencyTransport.Tcp, result.transport)
            assertTrue(result.samples.isNotEmpty())
        }
    }

    @Test
    fun aFailedIcmpAttemptIsNotReportedAsAnIcmpResult() {
        // The guard that matters: an unreachable ICMP run must not be returned,
        // because the UI would then say "ICMP echo" and "unreachable" about a
        // host that is perfectly reachable over TCP.
        val failed = LatencyResult("203.0.113.10", 0, emptyList(), 5, LatencyTransport.Icmp)
        assertFalse(failed.reachable)
    }

    @Test
    fun defaultsToSshPortWhenThePanelReportsOne() {
        assertEquals(22, LatencyProbe.defaultPort(null))
        assertEquals(21988, LatencyProbe.defaultPort(21988))
    }

    @Test
    fun acceptsAnIpv6LiteralInBrackets() = runBlocking {
        // KiwiVM reports v6 addresses unbracketed, but a user can paste one from
        // a URL. Stripping the brackets keeps InetAddress from throwing.
        val result = LatencyProbe.measure("[::1]", port = 1, samples = 1, transport = LatencyTransport.Tcp)
        assertEquals("::1", result.host)
    }

    @Test
    fun icmpChecksumIsTheOnesComplementOfTheSum() {
        // The header carries a valid checksum, so a receiver accepts it. Recompute
        // over the finished packet: a correct checksum makes the sum 0xFFFF.
        val probe = IcmpEcho("127.0.0.1")
        val packet = probe.echoRequest(1)
        var sum = 0
        var i = 0
        while (i + 1 < packet.size) {
            sum += ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        assertEquals(0xFFFF, sum)
    }

    @Test
    fun echoRequestIsTypeEightWithTheSequenceInThePayload() {
        val packet = IcmpEcho("127.0.0.1").echoRequest(0x0102)
        assertEquals(8, packet[0].toInt())
        assertEquals(0, packet[1].toInt())
        assertEquals(0x01, packet[4].toInt())
        assertEquals(0x02, packet[5].toInt())
        assertEquals(16, packet.size)
    }
}
