package com.lm.ll.nerdcontrol.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lm.ll.nerdcontrol.data.model.DEFAULT_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.KIWIVM_ENDPOINT
import com.lm.ll.nerdcontrol.data.model.Server
import com.lm.ll.nerdcontrol.data.model.Vendor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nerd_control")

/** Persists the server list plus the app settings as JSON inside DataStore. */
class ServerStore(
    private val context: Context,
    private val cipher: CredentialCipher = CredentialCipher.create(context),
) {

    val servers: Flow<List<Server>> = context.dataStore.data.map { prefs ->
        ServerCodec.decode(prefs[KEY_SERVERS], cipher)
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = prefs[KEY_LANGUAGE] ?: "system",
            theme = prefs[KEY_THEME] ?: "system",
            palette = prefs[KEY_PALETTE] ?: "monet",
            refreshSeconds = prefs[KEY_REFRESH]?.toIntOrNull() ?: 0,
        )
    }

    suspend fun upsert(server: Server) {
        context.dataStore.edit { prefs ->
            val current = ServerCodec.decode(prefs[KEY_SERVERS], cipher).toMutableList()
            val index = current.indexOfFirst { it.id == server.id }
            if (index >= 0) current[index] = server else current.add(server)
            prefs[KEY_SERVERS] = ServerCodec.encode(current, cipher)
        }
    }

    suspend fun delete(id: String) {
        context.dataStore.edit { prefs ->
            val current = ServerCodec.decode(prefs[KEY_SERVERS], cipher).filterNot { it.id == id }
            prefs[KEY_SERVERS] = ServerCodec.encode(current, cipher)
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                language = prefs[KEY_LANGUAGE] ?: "system",
                theme = prefs[KEY_THEME] ?: "system",
                palette = prefs[KEY_PALETTE] ?: "monet",
                refreshSeconds = prefs[KEY_REFRESH]?.toIntOrNull() ?: 0,
            )
            val next = transform(current)
            prefs[KEY_LANGUAGE] = next.language
            prefs[KEY_THEME] = next.theme
            prefs[KEY_PALETTE] = next.palette
            prefs[KEY_REFRESH] = next.refreshSeconds.toString()
        }
    }

    companion object {
        private val KEY_SERVERS = stringPreferencesKey("servers_json")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_PALETTE = stringPreferencesKey("palette")
        private val KEY_REFRESH = stringPreferencesKey("refresh_seconds")
    }
}

/** JSON round-trip for the server list; the secret field is encrypted at rest. */
object ServerCodec {

    fun encode(servers: List<Server>, cipher: CredentialCipher): String {
        val array = JSONArray()
        servers.forEach { server ->
            // Whichever field holds the secret gets encrypted: RackNerd keeps it
            // in `hash` and still needs `key` in the clear for the request, while
            // KiwiVM's `api_key` *is* the key, so that one must be encrypted and
            // `hash` stays blank.
            val keyIsSecret = server.vendor == Vendor.BandwagonHost
            array.put(
                JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("key", if (keyIsSecret) cipher.encrypt(server.key) else server.key)
                    .put("hash", cipher.encrypt(server.hash))
                    .put("endpoint", server.endpoint)
                    .put("createdAt", server.createdAt)
                    .put("vendor", server.vendor.tag)
                    .put("veid", server.veid),
            )
        }
        return array.toString()
    }

    fun decode(raw: String?, cipher: CredentialCipher): List<Server> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    // Entries written before multi-vendor support have no
                    // `vendor` key at all; `Vendor.fromTag` maps the blank value
                    // to RackNerd so those rows keep working unchanged.
                    val vendor = Vendor.fromTag(obj.optString("vendor"))
                    val storedKey = obj.optString("key")
                    add(
                        Server(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            name = obj.optString("name"),
                            key = if (vendor == Vendor.BandwagonHost) cipher.decrypt(storedKey) else storedKey,
                            hash = cipher.decrypt(obj.optString("hash")),
                            endpoint = obj.optString("endpoint").ifBlank {
                                if (vendor == Vendor.BandwagonHost) KIWIVM_ENDPOINT else DEFAULT_ENDPOINT
                            },
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            vendor = vendor,
                            veid = obj.optString("veid"),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

data class AppSettings(
    val language: String = "system",
    val theme: String = "system",
    val palette: String = "monet",
    val refreshSeconds: Int = 0,
)
