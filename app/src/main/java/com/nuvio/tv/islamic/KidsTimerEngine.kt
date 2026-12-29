package com.nuvio.tv.islamic

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure JVM-testable core logic for the Unified Kids Profile Active Watch Timer
 * and anti-bypass checks.
 */
object KidsTimerCore {
    enum class WarningEvent { NONE, WARN_5M, WARN_1M, EXPIRED }

    enum class ForegroundBlock { NONE, LOCKED_APP, SETTINGS_GUARD }

    val SETTINGS_AND_INSTALLER_PACKAGES = setOf(
        "com.android.tv.settings",
        "com.android.settings",
        "com.xiaomi.mitv.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller"
    )

    val EXEMPT_SYSTEM_PACKAGES = setOf(
        "com.android.systemui",
        "com.xiaomi.mitv.systemui",
        "flar2.homebutton",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin",
        "android"
    )

    private val TV_INPUT_PICKER_CLASS_TOKENS = listOf(
        "inputspanel",
        "inputsource",
        "tvinput",
        "tvsource",
        "sourcepopup",
        "sourcepanel"
    )

    fun isTvInputPickerClass(className: String): Boolean {
        if (className.isBlank()) return false
        val lower = className.lowercase()
        return TV_INPUT_PICKER_CLASS_TOKENS.any { it in lower }
    }

    /**
     * Advances the active watch timer by [elapsedMs] when [shouldCountDown] is true.
     * Returns updated remaining ms and any single-shot threshold crossing warning.
     */
    fun tick(
        remainingMs: Long,
        elapsedMs: Long,
        shouldCountDown: Boolean,
        warned5m: Boolean,
        warned1m: Boolean
    ): TickResult {
        if (!shouldCountDown || elapsedMs <= 0L) {
            return TickResult(remainingMs.coerceAtLeast(0L), WarningEvent.NONE, warned5m, warned1m)
        }
        val prev = remainingMs.coerceAtLeast(0L)
        if (prev == 0L) {
            return TickResult(0L, WarningEvent.EXPIRED, warned5m, warned1m)
        }
        val next = (prev - elapsedMs).coerceAtLeast(0L)
        var next5m = warned5m
        var next1m = warned1m
        val event = when {
            next == 0L -> WarningEvent.EXPIRED
            next <= 60_000L && !warned1m -> {
                next1m = true
                next5m = true
                WarningEvent.WARN_1M
            }
            next <= 300_000L && !warned5m -> {
                next5m = true
                WarningEvent.WARN_5M
            }
            else -> WarningEvent.NONE
        }
        return TickResult(next, event, next5m, next1m)
    }

    data class TickResult(
        val remainingMs: Long,
        val event: WarningEvent,
        val warned5m: Boolean,
        val warned1m: Boolean
    )

    fun isKidsLocked(
        hasPin: Boolean,
        isKidsProfile: Boolean,
        forceLocked: Boolean,
        pausedNow: Boolean,
        remainingMs: Long
    ): Boolean {
        if (!hasPin || !isKidsProfile) return false
        if (forceLocked) return true
        if (pausedNow) return false
        return remainingMs <= 0L
    }

    fun shouldRequirePinToSwitchProfile(
        hasPin: Boolean,
        currentIsKids: Boolean,
        targetIsKids: Boolean,
        hasAnyKidsProfile: Boolean = false
    ): Boolean = hasPin && !targetIsKids && (currentIsKids || hasAnyKidsProfile)

    fun shouldBlockForeground(
        selfPackage: String,
        targetPackage: String,
        hasPin: Boolean,
        activeIsKids: Boolean,
        kidLocked: Boolean,
        settingsBypassActive: Boolean,
        targetClassName: String = ""
    ): ForegroundBlock {
        if (!hasPin || !activeIsKids) return ForegroundBlock.NONE
        if (targetPackage == selfPackage) return ForegroundBlock.NONE
        if (targetPackage in EXEMPT_SYSTEM_PACKAGES) return ForegroundBlock.NONE
        if (!kidLocked && isTvInputPickerClass(targetClassName)) return ForegroundBlock.NONE
        if (targetPackage in SETTINGS_AND_INSTALLER_PACKAGES) {
            return if (settingsBypassActive) ForegroundBlock.NONE else ForegroundBlock.SETTINGS_GUARD
        }
        if (kidLocked) return ForegroundBlock.LOCKED_APP
        return ForegroundBlock.NONE
    }

    fun formatTimerShort(remainingMs: Long): String {
        val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min >= 60L) {
            "${min / 60L}h ${min % 60L}m"
        } else if (min > 0L) {
            "${min}m ${sec.toString().padStart(2, '0')}s"
        } else {
            "${sec}s"
        }
    }
}

/**
 * Shared UI overlay requests so HomeQuickSettings, InstalledApps, and AccessibilityService
 * can trigger English modal screens hosted in MainActivity without touching Nuvio nav graphs.
 */
object IslamicOverlayRequests {
    enum class Request { NONE, ADMIN, QR_CONTROL, WEATHER_DISTRICT, BLOAT_CLEAN, PIN_FOR_SETTINGS, AUTO_SLEEP_NOW }

    private val _pending = MutableStateFlow(Request.NONE)
    val pending: StateFlow<Request> = _pending.asStateFlow()

    var pendingSettingsAction: (() -> Unit)? = null

    fun request(req: Request) {
        _pending.value = req
    }

    fun requestSettingsWithPin(action: () -> Unit) {
        pendingSettingsAction = action
        _pending.value = Request.PIN_FOR_SETTINGS
    }

    fun consume() {
        _pending.value = Request.NONE
    }
}

/**
 * Process-wide Unified Kids Profile timer & enforcement coordinator.
 * Active ONLY when the selected Nuvio profile is marked as Kids, screen is on,
 * not sleeping, not paused by parent, and not locked.
 */
object KidsTimerEngine {
    const val EXTRA_KIDS_LOCK = "com.nuvio.tv.islamic.EXTRA_KIDS_LOCK"
    const val EXTRA_PARENT_PIN_FOR_SETTINGS = "com.nuvio.tv.islamic.EXTRA_PARENT_PIN_FOR_SETTINGS"

    private const val TICK_MS = 1_000L
    private const val PERSIST_EVERY_TICKS = 10

    private val mainHandler = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var currentProfileId: Int = 1
    private var inAutoSleep = false
    private var inLockOrQuizUi = false
    private var inProfileSelection = false
    private var tickCount = 0
    private var warned5m = false
    private var warned1m = false
    private var onExternalExpired: (() -> Unit)? = null
    private var onInternalExpired: (() -> Unit)? = null

    private val _remainingMs = MutableStateFlow(0L)
    val remainingMs: StateFlow<Long> = _remainingMs.asStateFlow()

    private val _activeIsKids = MutableStateFlow(false)
    val activeIsKids: StateFlow<Boolean> = _activeIsKids.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _returnToProfileSelection = MutableStateFlow(false)
    val returnToProfileSelection: StateFlow<Boolean> = _returnToProfileSelection.asStateFlow()

    private val ticker = object : Runnable {
        override fun run() {
            stepOneSecond()
            mainHandler.postDelayed(this, TICK_MS)
        }
    }

    private var started = false

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
        if (!started) {
            started = true
            mainHandler.postDelayed(ticker, TICK_MS)
        }
        syncFromPrefs(ctx)
    }

    fun setActiveProfile(ctx: Context, profileId: Int) {
        appCtx = ctx.applicationContext
        if (currentProfileId != profileId) {
            persistCurrentRemaining()
            currentProfileId = profileId
            warned5m = false
            warned1m = false
        }
        syncFromPrefs(ctx)
    }

    fun setInAutoSleep(sleeping: Boolean) {
        if (inAutoSleep != sleeping) {
            persistCurrentRemaining()
            inAutoSleep = sleeping
        }
    }

    fun setInLockOrQuizUi(showing: Boolean) {
        inLockOrQuizUi = showing
    }

    fun setInProfileSelection(showing: Boolean) {
        if (showing && !inProfileSelection) {
            persistCurrentRemaining()
        }
        inProfileSelection = showing
    }

    fun setExternalExpiryCallback(cb: (() -> Unit)?) {
        onExternalExpired = cb
    }

    fun setInternalExpiryCallback(cb: (() -> Unit)?) {
        onInternalExpired = cb
    }

    fun requestReturnToProfileSelection() {
        _returnToProfileSelection.value = true
    }

    fun consumeReturnToProfileSelection() {
        _returnToProfileSelection.value = false
    }

    fun syncFromPrefs(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        val kid = IslamicFamilyPrefs.getKidConfig(app, currentProfileId)
        val hasPin = IslamicFamilyPrefs.hasPin(app)
        val isKids = kid != null
        val rem = kid?.remainingWatchMs ?: 0L
        val locked = KidsTimerCore.isKidsLocked(
            hasPin = hasPin,
            isKidsProfile = isKids,
            forceLocked = IslamicFamilyPrefs.isForceLocked(app),
            pausedNow = IslamicFamilyPrefs.isPausedNow(app),
            remainingMs = rem
        )
        _activeIsKids.value = isKids
        _remainingMs.value = rem
        _isLocked.value = locked
        if (rem > 300_000L) warned5m = false
        if (rem > 60_000L) warned1m = false
        if (locked) {
            if (!inProfileSelection) _returnToProfileSelection.value = true
        } else {
            _returnToProfileSelection.value = false
        }
    }

    fun isCurrentKidLocked(ctx: Context): Boolean {
        val kid = IslamicFamilyPrefs.getKidConfig(ctx, currentProfileId)
        return KidsTimerCore.isKidsLocked(
            hasPin = IslamicFamilyPrefs.hasPin(ctx),
            isKidsProfile = kid != null,
            forceLocked = IslamicFamilyPrefs.isForceLocked(ctx),
            pausedNow = IslamicFamilyPrefs.isPausedNow(ctx),
            remainingMs = _remainingMs.value.takeIf { kid != null } ?: 0L
        )
    }

    fun isProfileLocked(ctx: Context, profileId: Int): Boolean {
        val kid = IslamicFamilyPrefs.getKidConfig(ctx, profileId) ?: return false
        return KidsTimerCore.isKidsLocked(
            hasPin = IslamicFamilyPrefs.hasPin(ctx),
            isKidsProfile = true,
            forceLocked = IslamicFamilyPrefs.isForceLocked(ctx),
            pausedNow = IslamicFamilyPrefs.isPausedNow(ctx),
            remainingMs = kid.remainingWatchMs
        )
    }

    fun activeProfileId(): Int = currentProfileId

    fun shouldBlockForegroundPackage(
        ctx: Context,
        targetPkg: String,
        targetClassName: String = ""
    ): KidsTimerCore.ForegroundBlock {
        val app = ctx.applicationContext
        val kid = IslamicFamilyPrefs.getKidConfig(app, currentProfileId)
        val locked = KidsTimerCore.isKidsLocked(
            hasPin = IslamicFamilyPrefs.hasPin(app),
            isKidsProfile = kid != null,
            forceLocked = IslamicFamilyPrefs.isForceLocked(app),
            pausedNow = IslamicFamilyPrefs.isPausedNow(app),
            remainingMs = if (_activeIsKids.value) _remainingMs.value else (kid?.remainingWatchMs ?: 0L)
        )
        return KidsTimerCore.shouldBlockForeground(
            selfPackage = app.packageName,
            targetPackage = targetPkg,
            hasPin = IslamicFamilyPrefs.hasPin(app),
            activeIsKids = kid != null,
            kidLocked = locked,
            settingsBypassActive = IslamicFamilyPrefs.isSettingsBypassActive(app),
            targetClassName = targetClassName
        )
    }

    fun persistCurrentRemaining() {
        val app = appCtx ?: return
        if (!_activeIsKids.value) return
        IslamicFamilyPrefs.setKidRemainingMs(app, currentProfileId, _remainingMs.value)
    }

    private fun stepOneSecond() {
        val app = appCtx ?: return
        if (!_activeIsKids.value) return
        val hasPin = IslamicFamilyPrefs.hasPin(app)
        val paused = IslamicFamilyPrefs.isPausedNow(app)
        val forceLocked = IslamicFamilyPrefs.isForceLocked(app)
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val screenInteractive = pm?.isInteractive ?: true

        val shouldCount = hasPin && !paused && !forceLocked && screenInteractive && !inAutoSleep && !inLockOrQuizUi && !inProfileSelection && !_isLocked.value
        val result = KidsTimerCore.tick(
            remainingMs = _remainingMs.value,
            elapsedMs = TICK_MS,
            shouldCountDown = shouldCount,
            warned5m = warned5m,
            warned1m = warned1m
        )
        warned5m = result.warned5m
        warned1m = result.warned1m
        _remainingMs.value = result.remainingMs

        if (shouldCount) {
            tickCount++
            if (tickCount >= PERSIST_EVERY_TICKS || result.event == KidsTimerCore.WarningEvent.EXPIRED) {
                tickCount = 0
                IslamicFamilyPrefs.setKidRemainingMs(app, currentProfileId, result.remainingMs)
            }
        }

        when (result.event) {
            KidsTimerCore.WarningEvent.WARN_5M -> {
                runCatching { Toast.makeText(app, "5 minutes left on Kids timer", Toast.LENGTH_LONG).show() }
            }
            KidsTimerCore.WarningEvent.WARN_1M -> {
                runCatching { Toast.makeText(app, "1 minute left on Kids timer", Toast.LENGTH_LONG).show() }
            }
            KidsTimerCore.WarningEvent.EXPIRED -> {
                if (!_isLocked.value) {
                    _isLocked.value = true
                    _returnToProfileSelection.value = true
                    runCatching {
                        Toast.makeText(app, "Time's up! Returning to profile selection.", Toast.LENGTH_LONG).show()
                    }
                    runCatching { onInternalExpired?.invoke() }
                    runCatching { onExternalExpired?.invoke() }
                }
            }
            KidsTimerCore.WarningEvent.NONE -> Unit
        }
    }
}
