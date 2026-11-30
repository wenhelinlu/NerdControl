package com.lm.ll.nerdcontrol.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Covers the defensive parsing of the panel's `total,used,free,percent` fields. */
class ResourceStatTest {

    @Test
    fun `parses a full quadruple`() {
        val stat = ResourceStat.parse("2000,845,1155,42.25")!!
        assertEquals(2000L, stat.total)
        assertEquals(845L, stat.used)
        assertEquals(1155L, stat.free)
        assertEquals(42.25f, stat.percent, 0.001f)
        assertEquals(0.4225f, stat.ratio, 0.001f)
    }

    @Test
    fun `derives the percentage when the panel omits it`() {
        val stat = ResourceStat.parse("61440,12288,49152")!!
        assertEquals(20f, stat.percent, 0.001f)
    }

    @Test
    fun `treats a decimal below one as a fraction`() {
        val stat = ResourceStat.parse("2000,500,1500,0.25")!!
        assertEquals(25f, stat.percent, 0.001f)
    }

    @Test
    fun `treats a bare integer as percent not fraction`() {
        // Regression: "1" used to be multiplied to 100 %.
        val stat = ResourceStat.parse("1000,250,750,1")!!
        assertEquals(1f, stat.percent, 0.001f)
    }

    @Test
    fun `parses a bare percentage`() {
        val stat = ResourceStat.parse("42%")!!
        assertEquals(42f, stat.percent, 0.001f)
        assertEquals(0.42f, stat.ratio, 0.001f)
    }

    @Test
    fun `rejects unusable payloads`() {
        assertNull(ResourceStat.parse(null))
        assertNull(ResourceStat.parse(""))
        assertNull(ResourceStat.parse("   "))
        assertNull(ResourceStat.parse("0,0,0,0"))
        assertNull(ResourceStat.parse("bulk"))
    }

    @Test
    fun `parses the values the live panel actually returns`() {
        // Captured verbatim from ctrl.racknerd.com: every field is in bytes.
        val bw = ResourceStat.parse("2147483648000,18454937600,2129028710400,1")!!
        assertEquals("17.2 GB", formatBytes(bw.used))
        assertEquals("2.0 TB", formatBytes(bw.total))

        val hdd = ResourceStat.parse("26843545600,4993318912,21850226688,19")!!
        assertEquals("4.7 GB", formatBytes(hdd.used))
        assertEquals("25.0 GB", formatBytes(hdd.total))

        val mem = ResourceStat.parse("1073741824,0,1073741824,0")!!
        assertEquals("0 B", formatBytes(mem.used))
        assertEquals("1.0 GB", formatBytes(mem.total))
    }

    @Test
    fun `flags the fabricated zero-usage stub the panel sometimes returns`() {
        // ctrl.racknerd.com occasionally answers `mem` with the used/free split
        // flattened to zero. Verified live: one VPS always does, a second VPS on
        // the same panel reports a real reading — so this is a per-machine
        // sampling gap, not a virtualisation rule.
        val stub = ResourceStat.parse("1073741824,0,1073741824,0")!!
        assertEquals(false, stub.usageKnown)

        // A real measurement from the same panel stays flagged as known.
        val real = ResourceStat.parse("1073741824,288358400,785383424,27")!!
        assertEquals(true, real.usageKnown)
        assertEquals("275 MB", formatBytes(real.used))

        // bw/hdd are always real measurements.
        assertEquals(true, ResourceStat.parse("2147483648000,18454937600,2129028710400,1")!!.usageKnown)
        assertEquals(true, ResourceStat.parse("26843545600,4993318912,21850226688,19")!!.usageKnown)
    }

    @Test
    fun `formats byte counts`() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.0 GB", formatBytes(1073741824))
        assertEquals("2.0 TB", formatBytes(2147483648000))
    }
}
