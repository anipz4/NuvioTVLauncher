package com.nuvio.tv.core.timelimit

import android.content.Context
import android.util.Log
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.sync.AccountNote
import com.nuvio.tv.core.sync.SyncClientIdentity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * The time limits of the account's profiles, kept here and in the Nuvio account ([AccountNote]), so every device
 * signed in to it has the same limits, the same time watched and the same extra time.
 */
@Singleton
class TimeLimitStore @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: AuthManager,
    private val note: AccountNote,
    identity: SyncClientIdentity
) {
    private val prefs = context.getSharedPreferences("profile_time_limits", Context.MODE_PRIVATE) // sync-check: ok: synced through the Nuvio account, on its own
    private val device by lazy { identity.currentClientId() }
    private val syncing = Mutex()
    private val _limits = MutableStateFlow(decode(prefs.getString(KEY_LIMITS, null)))
    val limits: StateFlow<TimeLimits> = _limits.asStateFlow()

    fun setRules(profile: Int, rules: TimeRules) = change { limits ->
        // Later than the last change even when this device's clock is behind the one that made it.
        val at = maxOf(System.currentTimeMillis(), limits.rulesOf(profile).changedAt + 1)
        limits.copy(rules = limits.rules + (profile to rules.copy(changedAt = at)))
    }

    /** A deleted profile's number goes to the next new one, which must not get its limits. */
    fun forget(profile: Int) {
        if (_limits.value.rulesOf(profile).on) setRules(profile, TimeRules())
    }

    fun give(profile: Int, minutes: Int?) = change { it.give(profile, minutes, ZonedDateTime.now(), UUID.randomUUID().toString()) }

    fun watched(profile: Int, seconds: Long) = change { it.watch(profile, device, seconds, LocalDate.now()) }

    /** Brings this device and the account to the same limits. False when the account couldn't be reached. */
    suspend fun sync(): Boolean = syncing.withLock {
        val owner = auth.currentUserId ?: return@withLock false
        try {
            // Not [decode]: what can't be read (a newer version's) must not be written over with nothing.
            val saved = JSON.decodeFromJsonElement(TimeLimits.serializer(), note.read(owner, PLATFORM))
            // Another account's limits were here: they don't go along to this one.
            if (prefs.getString(KEY_OWNER, owner) != owner) change { TimeLimits() }
            prefs.edit().putString(KEY_OWNER, owner).apply()
            change { it.merge(saved, LocalDate.now()) }
            val now = _limits.value
            if (now != saved && now != TimeLimits()) note.write(owner, PLATFORM, JSON.encodeToJsonElement(TimeLimits.serializer(), now).jsonObject)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Time limits not synced: ${e.javaClass.simpleName}")
            false
        }
    }

    @Synchronized
    private fun change(edit: (TimeLimits) -> TimeLimits) {
        val next = edit(_limits.value)
        if (next == _limits.value) return
        _limits.value = next
        prefs.edit().putString(KEY_LIMITS, JSON.encodeToString(TimeLimits.serializer(), next)).apply()
    }

    private fun decode(text: String?): TimeLimits =
        text?.let { runCatching { JSON.decodeFromString(TimeLimits.serializer(), it) }.getOrNull() } ?: TimeLimits()

    private companion object {
        const val TAG = "TimeLimits"
        const val PLATFORM = "nuvio_launcher_time_limits"
        const val KEY_LIMITS = "limits"
        const val KEY_OWNER = "owner"
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
