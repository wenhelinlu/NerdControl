package com.lm.ll.nerdcontrol.data.store

import com.lm.ll.nerdcontrol.data.model.KIWIVM_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trips the server list through the JSON codec.
 *
 * The important assertions are about which field the credentials land in: an
 * older build wrote the KiwiVM `api_key` to disk unencrypted because only `hash`
 * was passed through the cipher, so the regression matters beyond formatting.
 */
class ServerCodecTest {

    /** Reversible stand-in for the keystore so the codec can run on the JVM. */
    private val cipher = object : CredentialCipher {
        override fun encrypt(plain: String): String = if (plain.isEmpty()) plain else "enc:$plain"
        override fun decrypt(stored: String): String = stored.removePrefix("enc:")
    }

    private val racknerd = Server(
        id = "r1",
        name = "Rack",
        key = "rack-key",
        hash = "rack-hash",
        vendor = Vendor.RackNerd,
    )

    private val bandwagon = Server(
        id = "b1",
        name = "BWG",
        key = "bwg-api-key",
        hash = "",
        endpoint = KIWIVM_ENDPOINT,
        vendor = Vendor.BandwagonHost,
        veid = "600752",
    )

    @Test
    fun `keeps the racknerd hash encrypted and the key readable`() {
        val raw = ServerCodec.encode(listOf(racknerd), cipher)
        assertTrue(raw.contains("\"hash\":\"enc:rack-hash\""))
        // The ctrl panel sends `key` as a request parameter, so it has to stay
        // recoverable; only the hash is treated as the secret there.
        assertTrue(raw.contains("\"key\":\"rack-key\""))
    }

    @Test
    fun `encrypts the kiwivm key because it is the secret`() {
        val raw = ServerCodec.encode(listOf(bandwagon), cipher)
        // The bare value must not appear; only the cipher's output may.
        assertFalse(raw.contains("\"key\":\"bwg-api-key\""))
        assertTrue(raw.contains("\"key\":\"enc:bwg-api-key\""))
    }

    @Test
    fun `round-trips both vendors`() {
        val decoded = ServerCodec.decode(ServerCodec.encode(listOf(racknerd, bandwagon), cipher), cipher)
        assertEquals(2, decoded.size)

        val rack = decoded.first { it.id == "r1" }
        assertEquals("rack-key", rack.key)
        assertEquals("rack-hash", rack.hash)
        assertEquals(Vendor.RackNerd, rack.vendor)

        val bwg = decoded.first { it.id == "b1" }
        assertEquals("bwg-api-key", bwg.key)
        assertEquals(Vendor.BandwagonHost, bwg.vendor)
        assertEquals("600752", bwg.veid)
        // `secret` must resolve to the field that actually holds the credential.
        assertEquals("bwg-api-key", bwg.secret)
        assertEquals("rack-hash", rack.secret)
    }

    @Test
    fun `defaults a missing vendor to racknerd so old data still loads`() {
        val legacy = """[{"id":"old","name":"Legacy","key":"k","hash":"enc:h",
            "endpoint":"https://ctrl.racknerd.com/api/client/command.php","createdAt":1}]"""
        val decoded = ServerCodec.decode(legacy, cipher)
        assertEquals(1, decoded.size)
        assertEquals(Vendor.RackNerd, decoded.single().vendor)
        assertEquals("h", decoded.single().hash)
    }

    @Test
    fun `gives a kiwivm entry the kiwivm endpoint when none was stored`() {
        val raw = """[{"id":"b2","name":"BWG2","key":"enc:x","hash":"","createdAt":1,
            "vendor":"bandwagonhost","veid":"42"}]"""
        assertEquals(KIWIVM_ENDPOINT, ServerCodec.decode(raw, cipher).single().endpoint)
    }

    @Test
    fun `falls back to the kiwivm veid rather than the secret key as a display name`() {
        val unnamed = bandwagon.copy(name = "")
        assertEquals("600752", unnamed.displayName)
        assertEquals("VEID 600752", unnamed.subtitle)
        // Even a blank VEID must not leak the api_key.
        val bare = bandwagon.copy(name = "", veid = "")
        assertEquals("VPS", bare.displayName)
        assertEquals("", bare.subtitle)
    }

    @Test
    fun `blank input decodes to an empty list instead of throwing`() {
        assertEquals(emptyList<Server>(), ServerCodec.decode(null, cipher))
        assertEquals(emptyList<Server>(), ServerCodec.decode("", cipher))
        assertEquals(emptyList<Server>(), ServerCodec.decode("not json", cipher))
    }
}
