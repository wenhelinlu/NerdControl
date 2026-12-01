package com.lm.ll.nerdcontrol.data.model

import java.util.UUID

const val DEFAULT_ENDPOINT = "https://ctrl.racknerd.com/api/client/command.php"
const val ALT_ENDPOINT = "https://nerdvm.racknerd.com/api/client/command.php"

/** KiwiVM (BandwagonHost) API base. Every call is `$BASE/<call>?veid=…&api_key=…`. */
const val KIWIVM_ENDPOINT = "https://api.64clouds.com/v1"

/**
 * Which control API a server speaks.
 *
 * RackNerd uses the SolusVM-style ctrl panel (XML or JSON, `key`/`hash`/`action`);
 * BandwagonHost uses KiwiVM (always JSON, `veid`/`api_key`, one path per call).
 * The two disagree on almost everything, so the vendor is stored per server and
 * every call site dispatches on it.
 */
enum class Vendor(val tag: String) {
    RackNerd("racknerd"),
    BandwagonHost("bandwagonhost"),
    ;

    companion object {
        /** Unknown or missing tags fall back to RackNerd so pre-existing data migrates silently. */
        fun fromTag(tag: String?): Vendor = entries.firstOrNull { it.tag == tag } ?: RackNerd
    }
}

/**
 * One virtual server together with its per-server API credentials.
 *
 * Both vendors issue credentials per VPS rather than per account, so the secret
 * lives on the server entry instead of being global.
 *
 * @param key the RackNerd API key, or the KiwiVM `api_key` for BandwagonHost.
 * @param hash the RackNerd API hash; unused (and blank) for BandwagonHost.
 * @param veid the KiwiVM `veid`; unused (and blank) for RackNerd.
 */
data class Server(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val key: String = "",
    val hash: String = "",
    val endpoint: String = DEFAULT_ENDPOINT,
    val createdAt: Long = System.currentTimeMillis(),
    val vendor: Vendor = Vendor.RackNerd,
    val veid: String = "",
) {
    val displayName: String
        get() = name.ifBlank {
            when (vendor) {
                // The KiwiVM key is the secret, so falling back to its prefix
                // would print part of a credential; the VEID identifies the VPS
                // just as well and is not sensitive.
                Vendor.BandwagonHost -> veid.ifBlank { "VPS" }
                Vendor.RackNerd -> key.take(8).ifBlank { "VPS" }
            }
        }

    /** Non-secret text shown under the name when no live info has arrived yet. */
    val subtitle: String
        get() = when (vendor) {
            Vendor.BandwagonHost -> if (veid.isBlank()) "" else "VEID $veid"
            Vendor.RackNerd -> key.take(12) + if (key.length > 12) "…" else ""
        }

    /** Secret the app must never print: hash for RackNerd, key for KiwiVM. */
    val secret: String
        get() = if (vendor == Vendor.BandwagonHost) key else hash
}
