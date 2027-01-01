package com.nuvio.tv.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.R
import com.nuvio.tv.core.profile.ProfileGuardViewModel
import com.nuvio.tv.domain.model.UserProfile

/** Asks for the main profile's ([admin]) PIN and checks it. */
@Composable
internal fun AdminPinPage(guard: ProfileGuardViewModel, admin: UserProfile, purpose: AdminPinPurpose, onCancel: () -> Unit, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val working by guard.working.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    ProfilePinOverlay(
        state = ProfilePinOverlayState.AdminUnlock(admin, purpose),
        isWorking = working,
        errorMessage = error,
        onClearError = { error = null },
        onDismiss = onCancel,
        onSubmit = { pin ->
            guard.verifyAdminPin(pin) { result ->
                result.onSuccess { verify ->
                    when {
                        verify.unlocked -> { error = null; onUnlocked() }
                        verify.retryAfterSeconds > 0 -> error = context.getString(R.string.profile_pin_locked, verify.retryAfterSeconds)
                        else -> error = context.getString(R.string.profile_pin_incorrect)
                    }
                }.onFailure { error = context.getString(R.string.profile_pin_verify_error) }
            }
        }
    )
}
