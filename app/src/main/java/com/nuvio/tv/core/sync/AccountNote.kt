package com.nuvio.tv.core.sync

import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.data.remote.supabase.SupabaseProfileSettingsBlob
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.rpc
import javax.inject.Inject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Something of ours kept in the person's own Nuvio account, beside their profile settings and under a name of our own
 * (`platform`): Nuvio's apps replace the settings saved as "tv" and never look at these. Both throw when the account
 * can't be reached, or when someone else has signed in since.
 */
class AccountNote @Inject constructor(
    private val auth: AuthManager,
    private val postgrest: Postgrest,
    private val identity: SyncClientIdentity
) {
    /** Empty when nothing was saved. */
    suspend fun read(owner: String, platform: String): JsonObject = ask(owner) {
        postgrest.rpc("sync_pull_profile_settings_blob", buildJsonObject {
            put("p_profile_id", PROFILE)
            put("p_platform", platform)
        })
    }.decodeList<SupabaseProfileSettingsBlob>().firstOrNull()?.settingsJson ?: JsonObject(emptyMap())

    suspend fun write(owner: String, platform: String, note: JsonObject) {
        ask(owner) {
            postgrest.rpc("sync_push_profile_settings_blob", buildJsonObject {
                put("p_profile_id", PROFILE)
                put("p_settings_json", note)
                put("p_platform", platform)
                putSyncOriginClientId(identity)
            })
        }
    }

    /** One request as [owner], with the login renewed once when it ran out. */
    private suspend fun <T> ask(owner: String, request: suspend () -> T): T {
        fun check() = check(auth.currentUserId == owner) { "Someone else signed in" }
        check()
        val answer = try {
            request()
        } catch (e: Exception) {
            if (!auth.refreshSessionIfJwtExpired(e)) throw e
            request()
        }
        check()
        return answer
    }

    private companion object { const val PROFILE = 1 }
}
