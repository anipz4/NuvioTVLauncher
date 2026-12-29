package com.nuvio.tv.islamic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KidsTimerEngineTest {
    @Test
    fun tickCountsDownAndFiresSingleShotWarningsAndExpiry() {
        val paused = KidsTimerCore.tick(
            remainingMs = 301_000L,
            elapsedMs = 2_000L,
            shouldCountDown = false,
            warned5m = false,
            warned1m = false
        )
        assertEquals(301_000L, paused.remainingMs)
        assertEquals(KidsTimerCore.WarningEvent.NONE, paused.event)
        assertFalse(paused.warned5m)

        val warn5 = KidsTimerCore.tick(301_000L, 1_000L, true, warned5m = false, warned1m = false)
        assertEquals(300_000L, warn5.remainingMs)
        assertEquals(KidsTimerCore.WarningEvent.WARN_5M, warn5.event)
        assertTrue(warn5.warned5m)
        assertFalse(warn5.warned1m)

        val noRepeat5 = KidsTimerCore.tick(warn5.remainingMs, 1_000L, true, warn5.warned5m, warn5.warned1m)
        assertEquals(KidsTimerCore.WarningEvent.NONE, noRepeat5.event)

        val warn1 = KidsTimerCore.tick(61_000L, 1_000L, true, warned5m = true, warned1m = false)
        assertEquals(60_000L, warn1.remainingMs)
        assertEquals(KidsTimerCore.WarningEvent.WARN_1M, warn1.event)
        assertTrue(warn1.warned1m)

        val noRepeat1 = KidsTimerCore.tick(warn1.remainingMs, 1_000L, true, warn1.warned5m, warn1.warned1m)
        assertEquals(KidsTimerCore.WarningEvent.NONE, noRepeat1.event)

        val expired = KidsTimerCore.tick(1_000L, 5_000L, true, warned5m = true, warned1m = true)
        assertEquals(0L, expired.remainingMs)
        assertEquals(KidsTimerCore.WarningEvent.EXPIRED, expired.event)
    }

    @Test
    fun isKidsLockedHonorsPinForceLockPauseAndRemainingTime() {
        assertFalse(KidsTimerCore.isKidsLocked(hasPin = false, isKidsProfile = true, forceLocked = true, pausedNow = false, remainingMs = 0L))
        assertFalse(KidsTimerCore.isKidsLocked(hasPin = true, isKidsProfile = false, forceLocked = true, pausedNow = false, remainingMs = 0L))
        assertTrue(KidsTimerCore.isKidsLocked(hasPin = true, isKidsProfile = true, forceLocked = true, pausedNow = true, remainingMs = 60_000L))
        assertFalse(KidsTimerCore.isKidsLocked(hasPin = true, isKidsProfile = true, forceLocked = false, pausedNow = true, remainingMs = 0L))
        assertFalse(KidsTimerCore.isKidsLocked(hasPin = true, isKidsProfile = true, forceLocked = false, pausedNow = false, remainingMs = 1_000L))
        assertTrue(KidsTimerCore.isKidsLocked(hasPin = true, isKidsProfile = true, forceLocked = false, pausedNow = false, remainingMs = 0L))
    }

    @Test
    fun shouldRequirePinForAdultProfileWhenActiveIsKidsOrAnyKidsProfileExists() {
        assertTrue(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = true, currentIsKids = true, targetIsKids = false))
        assertTrue(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = true, currentIsKids = false, targetIsKids = false, hasAnyKidsProfile = true))
        assertFalse(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = true, currentIsKids = false, targetIsKids = false, hasAnyKidsProfile = false))
        assertFalse(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = false, currentIsKids = true, targetIsKids = false, hasAnyKidsProfile = true))
        assertFalse(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = true, currentIsKids = true, targetIsKids = true, hasAnyKidsProfile = true))
        assertFalse(KidsTimerCore.shouldRequirePinToSwitchProfile(hasPin = true, currentIsKids = false, targetIsKids = true, hasAnyKidsProfile = true))
    }

    @Test
    fun shouldBlockForegroundGuardsSettingsAndLockedAppsWhileExemptingSystemUiAndButtonMapper() {
        val selfPkg = "com.nuvio.tv.launcher.islamic"
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, selfPkg, hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.android.systemui", hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.xiaomi.mitv.systemui", hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "flar2.homebutton", hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.google.android.inputmethod.latin", hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.SETTINGS_GUARD,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.xiaomi.mitv.settings", hasPin = true, activeIsKids = true, kidLocked = false, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.xiaomi.mitv.settings", hasPin = true, activeIsKids = true, kidLocked = false, settingsBypassActive = true)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.LOCKED_APP,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.google.android.youtube.tv", hasPin = true, activeIsKids = true, kidLocked = true, settingsBypassActive = false)
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(selfPkg, "com.google.android.youtube.tv", hasPin = true, activeIsKids = true, kidLocked = false, settingsBypassActive = false)
        )
    }

    @Test
    fun formatTimerShortFormatsHoursMinutesAndSeconds() {
        assertEquals("0s", KidsTimerCore.formatTimerShort(0L))
        assertEquals("45s", KidsTimerCore.formatTimerShort(45_000L))
        assertEquals("5m 01s", KidsTimerCore.formatTimerShort(300_500L))
        assertEquals("1h 30m", KidsTimerCore.formatTimerShort(90 * 60_000L))
    }

    @Test
    fun shouldBlockForegroundAllowsTvInputPopupsWhenUnlockedButKeepsSettingsAndLockGuards() {
        val selfPkg = "com.nuvio.tv.launcher.islamic"
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(
                selfPkg,
                "com.xiaomi.mitv.settings",
                hasPin = true,
                activeIsKids = true,
                kidLocked = false,
                settingsBypassActive = false,
                targetClassName = "com.xiaomi.mitv.settings.InputSourceActivity"
            )
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.NONE,
            KidsTimerCore.shouldBlockForeground(
                selfPkg,
                "com.android.tv.settings",
                hasPin = true,
                activeIsKids = true,
                kidLocked = false,
                settingsBypassActive = false,
                targetClassName = "com.android.tv.settings.TvInputActivity"
            )
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.SETTINGS_GUARD,
            KidsTimerCore.shouldBlockForeground(
                selfPkg,
                "com.xiaomi.mitv.settings",
                hasPin = true,
                activeIsKids = true,
                kidLocked = false,
                settingsBypassActive = false,
                targetClassName = "com.xiaomi.mitv.settings.MainSettingsActivity"
            )
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.SETTINGS_GUARD,
            KidsTimerCore.shouldBlockForeground(
                selfPkg,
                "com.xiaomi.mitv.settings",
                hasPin = true,
                activeIsKids = true,
                kidLocked = true,
                settingsBypassActive = false,
                targetClassName = "com.xiaomi.mitv.settings.InputSourceActivity"
            )
        )
        assertEquals(
            KidsTimerCore.ForegroundBlock.LOCKED_APP,
            KidsTimerCore.shouldBlockForeground(
                selfPkg,
                "com.google.android.tvlauncher",
                hasPin = true,
                activeIsKids = true,
                kidLocked = true,
                settingsBypassActive = false,
                targetClassName = "com.google.android.tvlauncher.inputs.InputsPanelActivity"
            )
        )
    }
}

