package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import com.nuvio.tv.core.profile.ProfileManager
import javax.inject.Inject
import javax.inject.Singleton

/** Forgets some of a profile's settings, so they are how they came again, on its other devices too. */
@Singleton
class LookReset @Inject constructor(private val factory: ProfileDataStoreFactory, private val profiles: ProfileManager) {
    /** Forgets the settings called [names] in the store [feature]. */
    suspend fun forget(feature: String, names: Set<String>) {
        factory.get(profiles.activeProfileId.value, feature).edit { saved ->
            saved.asMap().keys.filter { it.name in names }.forEach { saved.remove(it) }
        }
    }
}
