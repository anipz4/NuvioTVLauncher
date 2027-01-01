package com.nuvio.tv.livetv.data

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nuvio.tv.livetv.data.LiveTvPreferences.Keys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Own Recording Folder for This Profile: where each profile that has it on saves its recordings on
 * this TV (profile id → place, see RecordingStorage). Profiles not in it use Save Recordings To.
 */
val LiveTvPreferences.recordingPlaces: Flow<Map<Int, String>>
    get() = store.data.map { byProfile(it[Keys.recordingPlaces]) }.distinctUntilChanged()

/** Where the profile in use saves its recordings: its own place, else the one all profiles share. */
val LiveTvPreferences.recordingPlace: Flow<String>
    get() = combine(settings, recordingPlaces, activeProfileId) { s, own, id -> own[id] ?: s.recordingStorage }.distinctUntilChanged()

/** Gives [profile] its own place for recordings, or with null lets it use the shared one again. */
suspend fun LiveTvPreferences.setRecordingPlace(profile: Int, place: String?) = editByProfile(Keys.recordingPlaces) { it.with(profile, place) }

/** [place] was removed from the app: profiles saving there save on this device from now on. */
suspend fun LiveTvPreferences.leaveRecordingPlace(place: String) =
    editByProfile(Keys.recordingPlaces) { all -> all.mapValues { if (it.value == place) "" else it.value } }

/** The profiles' own network folders (profile id → its JSON), synced like the shared one. */
val LiveTvPreferences.profileNetworkFolders: Flow<Map<Int, String>>
    get() = store.data.map { byProfile(it[Keys.profileNetworkFolders]) }.distinctUntilChanged()

suspend fun LiveTvPreferences.setProfileNetworkFolder(profile: Int, json: String?) =
    editByProfile(Keys.profileNetworkFolders) { it.with(profile, json) }

/** A deleted profile's place and network folder go with it. */
internal suspend fun LiveTvPreferences.forgetRecordingPlace(profile: Int) {
    setRecordingPlace(profile, null)
    setProfileNetworkFolder(profile, null)
    com.nuvio.tv.livetv.record.NetworkFolderStore.forget(context, profile)
}

private fun Map<Int, String>.with(profile: Int, value: String?) = if (value == null) this - profile else this + (profile to value)

private fun LiveTvPreferences.byProfile(raw: String?): Map<Int, String> =
    decodeStringMap(raw).mapNotNull { (id, value) -> id.toIntOrNull()?.let { it to value } }.toMap()

private suspend fun LiveTvPreferences.editByProfile(key: Preferences.Key<String>, change: (Map<Int, String>) -> Map<Int, String>) {
    store.edit { p ->
        val now = byProfile(p[key])
        val next = change(now)
        if (next != now) p[key] = encodeStringMap(next.mapKeys { it.key.toString() })
    }
}
