package com.lm.ll.nerdcontrol.data.api

import com.lm.ll.nerdcontrol.data.model.KIWIVM_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.ResourceStat
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.VpsInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * One KiwiVM backup image as listed by `snapshot/list`.
 *
 * The API stores the description base64-encoded — the live response for a note
 * typed as `after use cf cdn and refactor` comes back as
 * `YWZ0ZXIgdXNlIGNmIGNkbiBhbmQgcmVmdWN0b3I=` — so [from] decodes it for display.
 */
data class Snapshot(
    val fileName: String,
    val os: String?,
    val description: String,
    val sizeBytes: Long,
    val md5: String?,
    val sticky: Boolean,
    /** Seconds until the provider purges this snapshot unless it is made sticky. */
    val purgesInSeconds: Long,
    val downloadLink: String?,
    val downloadLinkSsl: String?,
) {
    companion object {
        fun from(obj: JSONObject): Snapshot {
            val rawDescription = obj.optString("description")
            return Snapshot(
                fileName = obj.optString("fileName"),
                os = obj.optString("os").ifBlank { null },
                description = KiwiVmClient.unbase64(rawDescription),
                // `size` arrives as a STRING ("1200113721") in the live payload
                // while `uncompressed` is a number, so both paths are needed.
                sizeBytes = obj.optString("size").toLongOrNull()
                    ?: obj.optLong("size", 0L),
                md5 = obj.optString("md5").ifBlank { null },
                sticky = obj.optBoolean("sticky", false),
                purgesInSeconds = obj.optLong("purgesIn", 0L),
                downloadLink = obj.optString("downloadLink").ifBlank { null },
                downloadLinkSsl = obj.optString("downloadLinkSSL").ifBlank { null },
            )
        }
    }
}

/** The OS catalog `reinstallOS` accepts, plus what is installed right now. */
data class OsCatalog(
    val installed: String?,
    val templates: List<String>,
)

/**
 * One datacentre a VPS can be moved to, from `migrate/getLocations`.
 *
 * [multiplier] scales the monthly traffic allowance: a 550 GB plan moved to a
 * location with a multiplier of 0.5 gets 275 GB, so it has to be shown before
 * the user commits — the panel applies it silently.
 */
data class MigrationTarget(
    val id: String,
    val description: String,
    val multiplier: Double,
    val isCurrent: Boolean,
)

/** Where a VPS can move, and where it is now. */
data class MigrationOptions(
    val currentLocation: String,
    val targets: List<MigrationTarget>,
)

/**
 * Client for BandwagonHost's KiwiVM API.
 *
 * Notes that shaped this implementation, all verified against the live API:
 * - Base URL is `https://api.64clouds.com/v1/<call>`; every call takes `veid`
 *   and `api_key` and answers JSON with **HTTP 200** even on failure.
 * - Success is `"error": 0`. Failures carry a numeric `error` plus `message`.
 * - Authentication is checked BEFORE routing: a bad key returns `700005`
 *   ("Authentication failure") for any path, so an invalid key cannot be told
 *   apart from an invalid endpoint. `799999` ("API: invalid request") only ever
 *   appears with a key that authenticated.
 * - `getLiveServiceInfo` is documented to take up to 15 s, so it needs a longer
 *   read timeout than the rest.
 */
class KiwiVmClient(
    private val http: OkHttpClient = defaultClient(),
) {

    /** Issues one raw call; [call] is the path segment such as `getServiceInfo`. */
    suspend fun execute(
        veid: String,
        apiKey: String,
        call: String,
        params: Map<String, String> = emptyMap(),
        base: String = KIWIVM_ENDPOINT,
    ): ApiResult<RawResponse> = withContext(Dispatchers.IO) {
        if (veid.isBlank() || apiKey.isBlank()) {
            return@withContext ApiResult.Err(
                "KiwiVM needs both a VEID and an API key",
                invalidCredentials = true,
            )
        }
        val url = "$base/${call.trim('/')}".toHttpUrlOrNull()
            ?: return@withContext ApiResult.Err("Malformed KiwiVM base URL: $base")
        val builder = url.newBuilder()
            .addQueryParameter("veid", veid)
            .addQueryParameter("api_key", apiKey)
        params.forEach { (name, value) -> builder.addQueryParameter(name, value) }

        val request = Request.Builder()
            .url(builder.build())
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            http.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    ApiResult.Err("HTTP ${response.code} from KiwiVM")
                } else {
                    ApiResult.Ok(
                        RawResponse(
                            code = response.code,
                            body = text,
                            contentType = response.header("Content-Type"),
                        ),
                    )
                }
            }
        } catch (e: IOException) {
            ApiResult.Err(e.message ?: "Network error")
        }
    }

    /** One call, decoded into JSON with the KiwiVM `error` code translated. */
    suspend fun call(
        server: Server,
        call: String,
        params: Map<String, String> = emptyMap(),
    ): ApiResult<JSONObject> = when (val raw = execute(server.veid, server.key, call, params)) {
        is ApiResult.Err -> raw
        is ApiResult.Ok -> decode(raw.value.body)
    }

    /** Same as [call] but for endpoint paths only reachable through the console. */
    suspend fun callRaw(
        veid: String,
        apiKey: String,
        call: String,
        params: Map<String, String> = emptyMap(),
    ): ApiResult<JSONObject> = when (val raw = execute(veid, apiKey, call, params)) {
        is ApiResult.Err -> raw
        is ApiResult.Ok -> decode(raw.value.body)
    }

    /** `getServiceInfo` (cheap, cached) or `getLiveServiceInfo` (live, slow). */
    suspend fun serviceInfo(server: Server, live: Boolean = true): ApiResult<VpsInfo> {
        val call = if (live) "getLiveServiceInfo" else "getServiceInfo"
        return when (val result = call(server, call)) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(result.value.toVpsInfo())
        }
    }

    /** Power actions: `start`, `stop`, `restart`, `kill`. */
    suspend fun power(server: Server, action: String): ApiResult<String> =
        when (val result = call(server, action)) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(
                result.value.optString("message").ifBlank { actionWord(action) },
            )
        }

    /** `ve_status` from the live endpoint, coerced to a boolean. */
    suspend fun status(server: Server): ApiResult<Boolean> =
        when (val result = call(server, "getLiveServiceInfo")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val status = result.value.optString("ve_status").trim().lowercase()
                when (status) {
                    "running" -> ApiResult.Ok(true)
                    "stopped" -> ApiResult.Ok(false)
                    else -> ApiResult.Err("KiwiVM did not report a power state")
                }
            }
        }

    /** `setPTR` — requires `rdns_api_available: true` on the VPS. */
    suspend fun setRdns(server: Server, ip: String, ptr: String): ApiResult<String> =
        when (val result = call(server, "setPTR", mapOf("ip" to ip, "ptr" to ptr))) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok("rDNS updated")
        }

    /** `setHostname` — takes effect after a reboot. */
    suspend fun setHostname(server: Server, hostname: String): ApiResult<String> =
        when (
            val result = call(server, "setHostname", mapOf("newHostname" to hostname))
        ) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(
                result.value.optString("hostname").ifBlank { "Hostname updated" },
            )
        }

    /** `getAvailableOS` — the templates `reinstallOS` will accept. */
    suspend fun availableOs(server: Server): ApiResult<OsCatalog> =
        when (val result = call(server, "getAvailableOS")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val json = result.value
                val templates = json.optJSONArray("templates")?.toStringList().orEmpty()
                ApiResult.Ok(
                    OsCatalog(
                        installed = json.optString("installed").ifBlank { null },
                        templates = templates,
                    ),
                )
            }
        }

    /** `reinstallOS` — **destroys all data on the VPS**. The UI must confirm first. */
    suspend fun reinstallOs(server: Server, os: String): ApiResult<String> =
        when (val result = call(server, "reinstallOS", mapOf("os" to os))) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                // KiwiVM answers {"error":0,"message":"Operation started"} plus an
                // optional "os" echo; the reinstall itself finishes out of band.
                val started = result.value.optString("message").ifBlank { "Reinstall started" }
                ApiResult.Ok(started)
            }
        }

    /** `resetRootPassword` — returns the NEW plaintext password. Never log it. */
    suspend fun resetRootPassword(server: Server): ApiResult<String> =
        when (val result = call(server, "resetRootPassword")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val password = result.value.optString("password").ifBlank { "" }
                if (password.isBlank()) {
                    ApiResult.Err("KiwiVM did not return a new password")
                } else {
                    ApiResult.Ok(password)
                }
            }
        }

    /** `snapshot/list`. */
    suspend fun snapshots(server: Server): ApiResult<List<Snapshot>> =
        when (val result = call(server, "snapshot/list")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val array = result.value.optJSONArray("snapshots")
                val list = buildList {
                    for (i in 0 until (array?.length() ?: 0)) {
                        array?.optJSONObject(i)?.let { add(Snapshot.from(it)) }
                    }
                }
                ApiResult.Ok(list)
            }
        }

    /**
     * `snapshot/create`.
     *
     * The description is stored base64-encoded — the list endpoint returns
     * `"description": "YWZ0ZXIg…"` — so it is encoded here to match.
     */
    suspend fun createSnapshot(server: Server, description: String): ApiResult<String> =
        when (
            val result = call(
                server,
                "snapshot/create",
                mapOf("description" to base64(description)),
            )
        ) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(
                result.value.optString("message").ifBlank { "Snapshot started" },
            )
        }

    suspend fun deleteSnapshot(server: Server, fileName: String): ApiResult<String> =
        snapshotOp(server, "snapshot/delete", fileName)

    suspend fun restoreSnapshot(server: Server, fileName: String): ApiResult<String> =
        snapshotOp(server, "snapshot/restore", fileName)

    suspend fun toggleSnapshotSticky(server: Server, fileName: String): ApiResult<String> =
        snapshotOp(server, "snapshot/toggleSticky", fileName)

    private suspend fun snapshotOp(
        server: Server,
        call: String,
        fileName: String,
    ): ApiResult<String> = when (
        val result = call(server, call, mapOf("snapshot" to fileName))
    ) {
        is ApiResult.Err -> result
        is ApiResult.Ok -> ApiResult.Ok(
            result.value.optString("message").ifBlank { "Done" },
        )
    }

    /**
     * `migrate/getLocations` — the datacentres this VPS is allowed to move to.
     *
     * `currentLocation` comes back EMPTY on some plans even though the list
     * itself is populated, so the UI treats a blank current location as "not
     * stated" rather than as an error. `descriptions` is a plain map, and
     * `dataTransferMultipliers` may omit entries; both are defaulted.
     */
    suspend fun migrationOptions(server: Server): ApiResult<MigrationOptions> =
        when (val result = call(server, "migrate/getLocations")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val json = result.value
                val current = json.optString("currentLocation")
                val descriptions = json.optJSONObject("descriptions")
                val multipliers = json.optJSONObject("dataTransferMultipliers")
                val ids = json.optJSONArray("locations")?.toStringList().orEmpty()
                ApiResult.Ok(
                    MigrationOptions(
                        currentLocation = current,
                        targets = ids.map { id ->
                            MigrationTarget(
                                id = id,
                                description = descriptions?.optString(id).orEmpty()
                                    .ifBlank { id },
                                multiplier = multipliers?.optDouble(id, 1.0) ?: 1.0,
                                isCurrent = current.isNotBlank() && current == id,
                            )
                        },
                    ),
                )
            }
        }

    /**
     * `migrate/start` — **moves the VPS to another datacentre**.
     *
     * Irreversible and disruptive: the machine is stopped, its IPv4 address is
     * REPLACED, and the provider reports progress out of band. The UI must
     * confirm first and then re-fetch, because every IP-dependent value
     * (addresses, rDNS, the latency target) is stale the moment this returns.
     */
    suspend fun migrate(server: Server, location: String): ApiResult<String> =
        when (val result = call(server, "migrate/start", mapOf("location" to location))) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(
                result.value.optString("message").ifBlank { "Migration started" },
            )
        }

    /** `getRateLimitStatus` — useful to show how much API budget is left. */    suspend fun rateLimit(server: Server): ApiResult<Pair<Int, Int>> =
        when (val result = call(server, "getRateLimitStatus")) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(
                result.value.optInt("remaining_points_15min", 0) to
                    result.value.optInt("remaining_points_24h", 0),
            )
        }

    companion object {
        /** `getLiveServiceInfo` blocks for up to 15 s, so the read timeout is generous. */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(35, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(35, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        internal fun decode(body: String): ApiResult<JSONObject> {
            val json = try {
                JSONObject(body)
            } catch (e: Exception) {
                return ApiResult.Err("Unreadable JSON response: ${e.message}")
            }
            val code = json.optInt("error", 0)
            if (code == 0) return ApiResult.Ok(json)
            val message = json.optString("message").ifBlank { "KiwiVM error $code" }
            return ApiResult.Err(
                message = message,
                // 700005 is "Authentication failure"; 700001/700002 mean the
                // call was made without credentials at all.
                invalidCredentials = code == 700005 || code == 700001 || code == 700002,
            )
        }

        private fun actionWord(action: String): String = when (action) {
            "start" -> "Started"
            "stop" -> "Stopped"
            "restart" -> "Restarted"
            "kill" -> "Force-stopped"
            else -> action
        }

        internal fun base64(text: String): String =
            java.util.Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

        internal fun unbase64(text: String): String = try {
            String(java.util.Base64.getDecoder().decode(text), Charsets.UTF_8)
        } catch (e: Exception) {
            text
        }

        /** Escapes a value for a query string without pulling in another dependency. */
        internal fun enc(value: String): String =
            URLEncoder.encode(value, "UTF-8")
    }
}

private fun JSONArray.toStringList(): List<String> = buildList {
    for (i in 0 until length()) {
        val value = optString(i)
        if (value.isNotBlank()) add(value)
    }
}

/**
 * Maps a KiwiVM payload onto [VpsInfo].
 *
 * KiwiVM is generous with data compared to the ctrl panel: live memory comes
 * from `mem_available_kb`, disk from `ve_used_disk_space_b`, and traffic from
 * `data_counter` scaled by `monthly_data_multiplier`. Missing keys are common on
 * older plans, so every read is optional.
 */
private fun JSONObject.toVpsInfo(): VpsInfo {
    // `ve_status` is "running" / "stopped"; `getServiceInfo` omits it entirely,
    // so a non-live payload legitimately reports an unknown power state.
    val online = when (optString("ve_status").trim().lowercase()) {
        "running" -> true
        "stopped" -> false
        else -> null
    }

    val ipsArray = optJSONArray("ip_addresses")
    val ips = ipsArray?.toStringList().orEmpty()
    val ipv6 = ips.filter { it.contains(':') }
    val ipv4 = ips.filterNot { it.contains(':') }

    // KiwiVM reports RAM in kB and disk in bytes, unlike the ctrl panel's
    // uniform "total,used,free,pct" byte quadruple.
    val ramTotalKb = optLong("plan_ram", 0L) / 1024L
    val ramAvailableKb = optLong("mem_available_kb", -1L)
    val memory = if (ramTotalKb > 0L && ramAvailableKb >= 0L) {
        val usedKb = (ramTotalKb - ramAvailableKb).coerceAtLeast(0L)
        ResourceStat(
            total = ramTotalKb * 1024L,
            used = usedKb * 1024L,
            free = ramAvailableKb * 1024L,
            percent = if (ramTotalKb > 0) usedKb.toFloat() / ramTotalKb * 100f else 0f,
        )
    } else {
        null
    }

    val diskTotal = optLong("plan_disk", 0L)
    val diskUsed = optLong("ve_used_disk_space_b", -1L)
    val disk = if (diskTotal > 0L && diskUsed >= 0L) {
        ResourceStat(
            total = diskTotal,
            used = diskUsed,
            free = (diskTotal - diskUsed).coerceAtLeast(0L),
            percent = if (diskTotal > 0) diskUsed.toFloat() / diskTotal * 100f else 0f,
        )
    } else {
        null
    }

    val trafficTotal = optLong("plan_monthly_data", 0L) * optLong("monthly_data_multiplier", 1L)
    val trafficUsed = optLong("data_counter", -1L)
    val bandwidth = if (trafficTotal > 0L && trafficUsed >= 0L) {
        ResourceStat(
            total = trafficTotal,
            used = trafficUsed,
            free = (trafficTotal - trafficUsed).coerceAtLeast(0L),
            percent = if (trafficTotal > 0) trafficUsed.toFloat() / trafficTotal * 100f else 0f,
        )
    } else {
        null
    }

    val ptrObject = optJSONObject("ptr")
    val firstRdns = ipv4.firstOrNull()
        ?.let { ip -> ptrObject?.optString(ip) }
        ?.ifBlank { null }

    return VpsInfo(
        online = online,
        hostname = optString("hostname").ifBlank { optString("live_hostname").ifBlank { null } },
        ips = ipv4.ifEmpty { ips },
        os = optString("os").ifBlank { null },
        template = optString("os").ifBlank { null },
        location = optString("node_location").ifBlank { null },
        bandwidth = bandwidth,
        memory = memory,
        disk = disk,
        rdns = firstRdns,
        statusMessage = optString("ve_status").ifBlank { null },
        fields = flatten(),
        updatedAt = System.currentTimeMillis(),
        node = optString("node_alias").ifBlank { null },
        sshPort = optInt("ssh_port", 0).takeIf { it > 0 },
        suspended = optBoolean("suspended", false),
        rdnsAvailable = if (has("rdns_api_available")) optBoolean("rdns_api_available") else null,
        bandwidthResetAt = optLong("data_next_reset", 0L).takeIf { it > 0L },
        loadAverage = optString("load_average").ifBlank { null },
        plan = optString("plan").ifBlank { null },
        ipv6 = ipv6,
    )
}

/**
 * Flattens a KiwiVM payload for the "raw fields" panel. Long values are
 * truncated rather than skipped: `getLiveServiceInfo` ships a full
 * `screendump_png_base64` screenshot (tens of kilobytes) and a screenful of
 * base64 is useless in a field list, while `available_isos` alone is hundreds
 * of entries.
 */
private fun JSONObject.flatten(): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    val names = keys()
    while (names.hasNext()) {
        val name = names.next()
        when (val value = opt(name)) {
            null -> Unit
            is JSONObject -> out[name] = value.toString().take(200)
            is JSONArray -> out[name] = "${value.length()} item(s)"
            else -> {
                val text = value.toString()
                if (text.isNotBlank() && text != "null") {
                    out[name] = if (text.length > MAX_FIELD_CHARS) {
                        "${text.take(MAX_FIELD_CHARS)}… (${text.length} chars)"
                    } else {
                        text
                    }
                }
            }
        }
    }
    return out
}

/** Anything longer is noise in a label/value row — notably the base64 screendump. */
private const val MAX_FIELD_CHARS = 120
