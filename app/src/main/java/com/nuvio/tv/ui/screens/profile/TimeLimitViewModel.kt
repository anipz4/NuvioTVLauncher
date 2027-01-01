package com.nuvio.tv.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.timelimit.TimeLimitStore
import com.nuvio.tv.core.timelimit.TimeLimits
import com.nuvio.tv.core.timelimit.TimeRules
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The profiles' time limits for the screens. Every change goes to the other devices at once. */
@HiltViewModel
class TimeLimitViewModel @Inject constructor(private val store: TimeLimitStore) : ViewModel() {
    val limits: StateFlow<TimeLimits> = store.limits
    private var sending: Job? = null

    fun setRules(profile: Int, rules: TimeRules) { store.setRules(profile, rules); send() }

    /** [minutes] null: the rest of the day. */
    fun addTime(profile: Int, minutes: Int?) { store.give(profile, minutes); send() }

    fun forget(profile: Int) { store.forget(profile); send() }

    fun watched(profile: Int, seconds: Long) = store.watched(profile, seconds)

    suspend fun sync() = store.sync()

    private fun send() {
        sending?.cancel()
        sending = viewModelScope.launch {
            delay(SETTLE_MS) // Several choices in a row go together
            for (wait in RETRIES_MS) {
                if (store.sync()) return@launch
                delay(wait)
            }
        }
    }

    private companion object {
        const val SETTLE_MS = 800L
        val RETRIES_MS = listOf(3_000L, 10_000L, 30_000L)
    }
}
