package com.nuvio.tv.core.launcher

import android.content.Context

/**
 * "Volume Buttons" (Settings → Launcher → Advanced Launcher Options): what holding volume does while the Home button
 * override runs. One choice over the two things that decide it, [LauncherVolumeKeys] and [LauncherKeyFilter], which
 * were a switch each; they are still stored apart, so a choice made with the old switches carries over.
 */
enum class VolumeButtons {
    /** The override changes the volume itself while the button is held. */
    SMOOTH,

    /** The keys pass through the override and lose their held-down repeats. */
    ONE_STEP,

    /** The override asks for no keys at all. */
    LEFT_TO_TV;

    companion object {
        fun get(context: Context): VolumeButtons = when {
            LauncherKeyFilter.leavesKeysToTv(context) -> LEFT_TO_TV
            LauncherVolumeKeys.isEnabled(context) -> SMOOTH
            else -> ONE_STEP
        }

        fun set(context: Context, choice: VolumeButtons) {
            if (choice != LEFT_TO_TV) LauncherVolumeKeys.setEnabled(context, choice == SMOOTH)
            LauncherKeyFilter.setLeavesKeysToTv(context, choice == LEFT_TO_TV)
        }
    }
}
