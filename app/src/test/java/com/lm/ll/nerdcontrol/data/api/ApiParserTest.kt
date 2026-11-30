package com.lm.ll.nerdcontrol.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locks down the response shapes the ctrl panel is known to produce. */
class ApiParserTest {

    @Test
    fun `parses the invalid credentials xml`() {
        val body = """<?xml version="1.0" encoding="UTF-8"?>
            |<ctrl><status>error</status><statusmsg>Invalid key or hash</statusmsg></ctrl>
        """.trimMargin()
        val parsed = ApiParser.parse(body)
        assertTrue(parsed is ApiParser.Parsed.Failure)
        assertEquals("Invalid key or hash", (parsed as ApiParser.Parsed.Failure).message)
    }

    @Test
    fun `parses a successful info xml`() {
        val body = """<?xml version="1.0" encoding="UTF-8"?>
            |<ctrl>
            |  <status>success</status>
            |  <statusmsg>online</statusmsg>
            |  <hostname>nerd.example.com</hostname>
            |  <bw>1000,250,750,25</bw>
            |  <mem>2048,512,1536,25</mem>
            |  <hdd>51200,10240,40960,20</hdd>
            |  <ipaddr>203.0.113.10,203.0.113.11</ipaddr>
            |  <location>Las Vegas, Nevada, USA</location>
            |</ctrl>
        """.trimMargin()
        val parsed = ApiParser.parse(body)
        assertTrue(parsed is ApiParser.Parsed.Success)
        val fields = (parsed as ApiParser.Parsed.Success).fields
        assertEquals("success", fields["status"])
        assertEquals("online", fields["statusmsg"])
        assertEquals("nerd.example.com", fields["hostname"])
        assertEquals("1000,250,750,25", fields["bw"])
        assertEquals("Las Vegas, Nevada, USA", fields["location"])
        assertEquals("203.0.113.10,203.0.113.11", fields["ipaddr"])
    }

    @Test
    fun `parses a power action reply`() {
        val body = "<ctrl><status>success</status><statusmsg>rebooted</statusmsg></ctrl>"
        val parsed = ApiParser.parse(body) as ApiParser.Parsed.Success
        assertEquals("rebooted", parsed.fields["statusmsg"])
    }

    @Test
    fun `treats failed status as a failure`() {
        val body = "<ctrl><status>failed</status><statusmsg>vps not found</statusmsg></ctrl>"
        val parsed = ApiParser.parse(body) as ApiParser.Parsed.Failure
        assertEquals("vps not found", parsed.message)
    }

    @Test
    fun `parses json responses`() {
        val body = """{"status":"success","hostname":"nerd.example.com","bw":"1000,250,750,25"}"""
        val parsed = ApiParser.parse(body) as ApiParser.Parsed.Success
        assertEquals("success", parsed.fields["status"])
        assertEquals("1000,250,750,25", parsed.fields["bw"])
    }

    @Test
    fun `parses json errors`() {
        val body = """{"status":"error","statusmsg":"Invalid key or hash"}"""
        val parsed = ApiParser.parse(body) as ApiParser.Parsed.Failure
        assertEquals("Invalid key or hash", parsed.message)
    }

    @Test
    fun `keeps the first value of a repeated tag`() {
        val body = "<ctrl><ipaddr>1.1.1.1</ipaddr><ipaddr>2.2.2.2</ipaddr></ctrl>"
        val parsed = ApiParser.parse(body) as ApiParser.Parsed.Success
        assertEquals("1.1.1.1", parsed.fields["ipaddr"])
    }

    @Test
    fun `fails on empty bodies`() {
        assertTrue(ApiParser.parse("") is ApiParser.Parsed.Failure)
        assertTrue(ApiParser.parse(null) is ApiParser.Parsed.Failure)
        assertTrue(ApiParser.parse("   \n ") is ApiParser.Parsed.Failure)
    }

    @Test
    fun `fails on a document with no children`() {
        assertTrue(ApiParser.parse("<ctrl></ctrl>") is ApiParser.Parsed.Failure)
    }

    @Test
    fun `fails on malformed xml rather than throwing`() {
        assertTrue(ApiParser.parse("<ctrl><status>success") is ApiParser.Parsed.Failure)
    }
}
