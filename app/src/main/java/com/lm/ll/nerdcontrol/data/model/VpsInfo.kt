package com.lm.ll.nerdcontrol.data.model

import java.util.Locale

/** A "total,used,free,percentage" quadruple as returned by the SolusVM style API. */
data class ResourceStat(
    val total: Long,
    val used: Long,
    val free: Long,
    val percent: Float,
) {
    val ratio: Float
        get() = when {
            total > 0L -> (used.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            percent > 0f -> (percent / 100f).coerceIn(0f, 1f)
            else -> 0f
        }

    val percentValue: Float
        get() = (ratio * 100f).coerceIn(0f, 100f)

    /**
     * Whether the panel actually measured a "used" figure.
     *
     * The ctrl panel sometimes answers `mem` as `<total>,0,<total>,0` — a
     * capacity with the used/free split flattened to zero. Verified live on one
     * VPS (three consecutive `info` calls returned the identical
     * `1073741824,0,1073741824,0`) while a second VPS on the same panel reported
     * a real `1073741824,288358400,785383424,27`. So this is a per-VPS sampling
     * gap, not a plan or virtualisation rule; the app just must not render the
     * empty sample as "0 % in use".
     */
    val usageKnown: Boolean
        get() = !(total > 0L && used == 0L && free == total)

    companion object {
        /** Parses `total,used,free,percentage` defensively; returns null when unusable. */
        fun parse(raw: String?): ResourceStat? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            // Some panels answer with a bare percentage ("42" / "42%").
            if (!trimmed.contains(',')) {
                val only = number(trimmed) ?: return null
                if (only <= 0.0) return null
                return ResourceStat(total = 0L, used = 0L, free = 0L, percent = only.toFloat())
            }
            val parts = trimmed.split(',').map { it.trim() }
            val total = number(parts.getOrNull(0) ?: "") ?: 0.0
            val used = number(parts.getOrNull(1) ?: "") ?: 0.0
            val free = number(parts.getOrNull(2) ?: "") ?: 0.0
            val rawPct = parts.getOrNull(3) ?: ""
            val pct = number(rawPct)
            val percent = when {
                pct == null -> if (total > 0.0) (used / total * 100.0) else 0.0
                // A fraction such as "0.25" only makes sense when it was written
                // with a decimal point; a bare "1" means one percent, not 100%.
                pct <= 1.0 && pct > 0.0 && total > 0.0 && rawPct.contains('.') -> pct * 100.0
                else -> pct
            }
            if (total <= 0.0 && used <= 0.0 && percent <= 0.0) return null
            return ResourceStat(
                total = total.toLong(),
                used = used.toLong(),
                free = free.toLong(),
                percent = percent.toFloat(),
            )
        }

        private fun number(text: String): Double? =
            text.filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
    }
}

/** Everything the app knows about one VPS after an `info` / `status` call. */
data class VpsInfo(
    val online: Boolean?,
    val hostname: String?,
    val ips: List<String>,
    val os: String?,
    val template: String?,
    val location: String?,
    val bandwidth: ResourceStat?,
    val memory: ResourceStat?,
    val disk: ResourceStat?,
    val rdns: String?,
    val statusMessage: String?,
    val fields: Map<String, String>,
    val updatedAt: Long,
    /** Node/rack identifier, e.g. BandwagonHost's `v2812`. Never a friendly city name. */
    val node: String? = null,
    /** Non-standard SSH port reported by KiwiVM. */
    val sshPort: Int? = null,
    /** `true` when the provider has suspended this VPS for abuse or non-payment. */
    val suspended: Boolean? = null,
    /** KiwiVM's `rdns_api_available`. `null` when the API does not say. */
    val rdnsAvailable: Boolean? = null,
    /**
     * Epoch seconds when the monthly traffic counter resets.
     *
     * KiwiVM reports this as `data_next_reset`; the ctrl panel has no equivalent,
     * which is why traffic there is only ever a running total.
     */
    val bandwidthResetAt: Long? = null,
    /** Raw KiwiVM `load_average` string such as `0.00 0.01 0.00 1/155 85219`. */
    val loadAverage: String? = null,
    /** Plan code, e.g. `kvmv2-10g` (KiwiVM) or the ctrl `template` id. */
    val plan: String? = null,
    /** Extra IPs the provider reports separately from [ips] (KiwiVM IPv6). */
    val ipv6: List<String> = emptyList(),
)

/**
 * The ctrl panel answers `total,used,free,percentage` in **raw bytes** for
 * bandwidth, memory and disk alike. Verified against the live panel:
 * `bw=2147483648000,…` is exactly 2000 GB and `mem=1073741824,…` exactly 1 GB,
 * so the numbers can be rendered directly with [formatBytes] and must not be
 * scaled by a guessed unit.
 */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    val pattern = if (value >= 100 || unit == 0) "%.0f %s" else "%.1f %s"
    return String.format(Locale.US, pattern, value, units[unit])
}
