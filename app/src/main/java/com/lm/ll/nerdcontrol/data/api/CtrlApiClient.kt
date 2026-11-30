package com.lm.ll.nerdcontrol.data.api

import com.lm.ll.nerdcontrol.data.model.ResourceStat
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.VpsInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Result wrapper so the UI never has to catch transport exceptions itself. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>

    data class Err(
        val message: String,
        val invalidCredentials: Boolean = false,
    ) : ApiResult<Nothing>
}

/** Unparsed payload of one HTTP call, kept intact for the API console. */
data class RawResponse(
    val code: Int,
    val body: String,
    val contentType: String?,
)

/**
 * Thin client for the SolusVM-compatible RackNerd ctrl endpoint.
 *
 * Every call needs `key`, `hash` and `action`; `rdtype=json` asks for JSON
 * (XML is the default). Both shapes are accepted regardless, because the panel
 * has been observed answering XML even when JSON was requested.
 */
class CtrlApiClient(
    private val http: OkHttpClient = defaultClient(),
) {

    /**
     * Issues one call and returns the untouched body.
     *
     * [useGet] exists because the docs allow GET as well as POST; some hosts
     * only pass form bodies through on POST, so POST stays the default.
     */
    suspend fun execute(
        endpoint: String,
        key: String,
        hash: String,
        action: String,
        params: Map<String, String> = emptyMap(),
        preferJson: Boolean = true,
        useGet: Boolean = false,
    ): ApiResult<RawResponse> = withContext(Dispatchers.IO) {
        val base = endpoint.trim().ifBlank { return@withContext ApiResult.Err("Endpoint is empty") }
        val pairs = buildList {
            add("key" to key)
            add("hash" to hash)
            add("action" to action)
            addAll(params.map { it.key to it.value })
            if (preferJson) add("rdtype" to "json")
        }

        val request = if (useGet) {
            val url = base.toHttpUrlOrNull()
                ?: return@withContext ApiResult.Err("Malformed endpoint: $base")
            val builder = url.newBuilder()
            pairs.forEach { (name, value) -> builder.addQueryParameter(name, value) }
            Request.Builder()
                .url(builder.build())
                .header("Accept", "application/json, text/xml;q=0.9, */*;q=0.8")
                .get()
                .build()
        } else {
            val form = FormBody.Builder().apply {
                pairs.forEach { (name, value) -> add(name, value) }
            }.build()
            Request.Builder()
                .url(base)
                .header("Accept", "application/json, text/xml;q=0.9, */*;q=0.8")
                .post(form)
                .build()
        }

        try {
            http.newCall(request).execute().use { response ->
                val text = response.body.string()
                when {
                    response.code == 403 -> ApiResult.Err(
                        "HTTP 403 — the control panel refused the request. " +
                            "An empty or missing key/hash is rejected this way; check the API tab.",
                        invalidCredentials = key.isBlank() || hash.isBlank(),
                    )

                    !response.isSuccessful -> ApiResult.Err("HTTP ${response.code} from the control panel")

                    else -> ApiResult.Ok(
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

    /** One call, decoded into a flat field map. */
    suspend fun call(
        endpoint: String,
        key: String,
        hash: String,
        action: String,
        params: Map<String, String> = emptyMap(),
        preferJson: Boolean = true,
        useGet: Boolean = false,
    ): ApiResult<Map<String, String>> =
        when (val result = execute(endpoint, key, hash, action, params, preferJson, useGet)) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> when (val parsed = ApiParser.parse(result.value.body)) {
                is ApiParser.Parsed.Success -> ApiResult.Ok(parsed.fields)
                is ApiParser.Parsed.Failure -> ApiResult.Err(
                    parsed.message,
                    invalidCredentials = parsed.message.contains("key or hash", ignoreCase = true),
                )
            }
        }

    /** `action=info` with every optional detail flag turned on. */
    suspend fun info(server: Server): ApiResult<VpsInfo> =
        infoFor(server.endpoint, server.key, server.hash)

    suspend fun infoFor(endpoint: String, key: String, hash: String): ApiResult<VpsInfo> =
        when (
            val result = call(
                endpoint = endpoint,
                key = key,
                hash = hash,
                action = "info",
                params = mapOf(
                    "bw" to "true",
                    "hdd" to "true",
                    "mem" to "true",
                    "ipaddr" to "true",
                    "location" to "true",
                    "status" to "true",
                    // Without this the panel omits the current rDNS record, so the
                    // detail screen could never show what is actually configured.
                    "rdns" to "true",
                ),
            )
        ) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(result.value.toVpsInfo())
        }

    /** `action=status` — the cheapest way to refresh the power state. */
    suspend fun status(endpoint: String, key: String, hash: String): ApiResult<Boolean> =
        when (val result = call(endpoint, key, hash, "status", mapOf("status" to "true"))) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> {
                val online = result.value.onlineState()
                if (online == null) {
                    ApiResult.Err("The control panel did not report a power state")
                } else {
                    ApiResult.Ok(online)
                }
            }
        }

    /** Power actions: `boot`, `reboot`, `shutdown`. */
    suspend fun power(endpoint: String, key: String, hash: String, action: String): ApiResult<String> =
        when (val result = call(endpoint, key, hash, action)) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(result.value.pick("statusmsg") ?: action)
        }

    /** `action=rdns` with the required `ip` and `rdns` fields. */
    suspend fun setRdns(
        endpoint: String,
        key: String,
        hash: String,
        ip: String,
        rdns: String,
    ): ApiResult<String> =
        when (
            val result = call(endpoint, key, hash, "rdns", mapOf("ip" to ip, "rdns" to rdns))
        ) {
            is ApiResult.Err -> result
            is ApiResult.Ok -> ApiResult.Ok(result.value.pick("statusmsg") ?: "rDNS updated")
        }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/**
 * Resolves the power state.
 *
 * `info` answers with an **empty** `statusmsg` while the real state lives in
 * `vmstat`, so a blank value must fall through instead of stopping the lookup
 * (that bug reported every live VPS as "unknown").
 */
private fun Map<String, String>.onlineState(): Boolean? {
    val states = listOf("vmstat", "statusmsg", "state", "status")
    for (name in states) {
        val raw = this[name]?.trim()?.lowercase().orEmpty()
        when (raw) {
            "online", "running", "on", "active" -> return true
            "offline", "stopped", "off", "halted", "shutdown" -> return false
        }
    }
    return null
}

private fun Map<String, String>.pick(vararg keys: String): String? {
    for (key in keys) {
        val value = this[key]?.trim()
        if (!value.isNullOrBlank() && !value.equals("true", ignoreCase = true)) return value
    }
    return null
}

private fun Map<String, String>.toVpsInfo(): VpsInfo = VpsInfo(
    online = onlineState(),
    hostname = pick("hostname", "host", "name", "host_name"),
    ips = pick("ipaddr", "ipaddress", "ip_address", "ip")
        ?.split(',', ' ', ';')
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty(),
    os = pick("os"),
    template = pick("template"),
    // The live panel ignores every location flag it was probed with, so this
    // is normally null and the UI hides the row rather than saying "unknown".
    location = pick("location", "locationname", "nodegroup"),
    bandwidth = ResourceStat.parse(pick("bw", "bandwidth", "traffic")),
    memory = ResourceStat.parse(pick("mem", "memory", "ram")),
    disk = ResourceStat.parse(pick("hdd", "disk", "storage")),
    rdns = pick("rdns", "rdnsname", "hostname_rdns"),
    statusMessage = pick("statusmsg"),
    fields = this,
    updatedAt = System.currentTimeMillis(),
)
