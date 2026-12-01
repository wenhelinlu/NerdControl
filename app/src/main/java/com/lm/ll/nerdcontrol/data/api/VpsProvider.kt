package com.lm.ll.nerdcontrol.data.api

import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import com.lm.ll.nerdcontrol.data.model.VpsInfo

/**
 * The operations both control APIs share, expressed without any vendor detail.
 *
 * RackNerd's ctrl panel and BandwagonHost's KiwiVM disagree on transport (XML vs
 * JSON), auth (`key`+`hash` vs `veid`+`api_key`), and even on which operations
 * exist at all. This interface is the narrow intersection the list and detail
 * screens need; vendor-specific extras live on [KiwiVmClient] directly.
 */
interface VpsProvider {

    suspend fun info(server: Server): ApiResult<VpsInfo>

    /** Token identifying a power action; both vendors accept [PowerAction]. */
    suspend fun power(server: Server, action: PowerAction): ApiResult<String>

    suspend fun setRdns(server: Server, ip: String, value: String): ApiResult<String>
}

/** Power verbs in vendor-neutral form. */
enum class PowerAction {
    Start,
    Stop,
    Restart,
    /** Hard power-off. Only KiwiVM offers this; the ctrl panel falls back to a graceful stop. */
    Kill,
    ;

    /** The wire value for the RackNerd ctrl API. */
    val ctrlName: String
        get() = when (this) {
            Start -> "boot"
            Stop -> "shutdown"
            Restart -> "reboot"
            // SolusVM has no forced power-off; a graceful shutdown is the closest
            // safe equivalent rather than silently doing nothing.
            Kill -> "shutdown"
        }

    /** The wire value for KiwiVM. */
    val kiwiName: String
        get() = when (this) {
            Start -> "start"
            Stop -> "stop"
            Restart -> "restart"
            Kill -> "kill"
        }
}

/** Dispatches to the client matching [Server.vendor]. */
class Vendors(
    private val ctrl: CtrlApiClient = CtrlApiClient(),
    private val kiwi: KiwiVmClient = KiwiVmClient(),
) {

    fun forServer(server: Server): VpsProvider = when (server.vendor) {
        Vendor.RackNerd -> CtrlProvider(ctrl)
        Vendor.BandwagonHost -> KiwiVmProvider(kiwi)
    }

    fun ctrl(): CtrlApiClient = ctrl

    fun kiwi(): KiwiVmClient = kiwi
}

/** RackNerd ctrl panel adapter — behaviour is unchanged from before the split. */
class CtrlProvider(private val client: CtrlApiClient) : VpsProvider {

    override suspend fun info(server: Server): ApiResult<VpsInfo> = client.info(server)

    override suspend fun power(server: Server, action: PowerAction): ApiResult<String> =
        client.power(server.endpoint, server.key, server.hash, action.ctrlName)

    override suspend fun setRdns(server: Server, ip: String, value: String): ApiResult<String> =
        client.setRdns(server.endpoint, server.key, server.hash, ip, value)
}

/** KiwiVM adapter. */
class KiwiVmProvider(private val client: KiwiVmClient) : VpsProvider {

    override suspend fun info(server: Server): ApiResult<VpsInfo> = client.serviceInfo(server)

    override suspend fun power(server: Server, action: PowerAction): ApiResult<String> =
        client.power(server, action.kiwiName)

    override suspend fun setRdns(server: Server, ip: String, value: String): ApiResult<String> =
        client.setRdns(server, ip, value)
}
