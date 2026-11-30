package com.lm.ll.nerdcontrol.data.model

import java.util.UUID

const val DEFAULT_ENDPOINT = "https://ctrl.racknerd.com/api/client/command.php"
const val ALT_ENDPOINT = "https://nerdvm.racknerd.com/api/client/command.php"

/**
 * One RackNerd virtual server together with its per-server API credentials.
 *
 * The ctrl panel issues one key/hash pair per VPS, so credentials live on the
 * server entry instead of being global.
 */
data class Server(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val key: String = "",
    val hash: String = "",
    val endpoint: String = DEFAULT_ENDPOINT,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val displayName: String
        get() = name.ifBlank { key.take(8).ifBlank { "VPS" } }
}
