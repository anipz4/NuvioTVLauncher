package com.nuvio.tv.core.launcher

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.nuvio.tv.R
import com.nuvio.tv.core.apps.InstalledApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Force-stops an installed app from the launcher's app-actions menu using the TV's on-device loopback ADB
 * connection ([LocalAdbSetup.forceStop]). Falls back to opening the system App Details screen when ADB is not
 * paired or cannot connect.
 */
internal object AppForceStop {
    private const val TAG = "AppForceStop"
    internal const val TIMEOUT_MS = 15_000L

    /** Outlives the app-actions dialog, which closes immediately when the user clicks Force Stop. */
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    /** True on builds that ship loopback ADB (`full` flavor) and for apps other than this launcher itself. */
    fun canShow(context: Context, packageName: String): Boolean =
        packageName != context.packageName &&
            DeviceCommands.isValidPackageName(packageName) &&
            runCatching { LocalAdbSetupFactory.create(context) }.getOrNull() != null

    /**
     * Runs `am force-stop` in the background and shows a brief confirmation Toast; if loopback ADB isn't set up
     * or fails, notifies the user and opens the system App Details page via [onFallbackAppInfo].
     */
    fun launch(context: Context, app: InstalledApp, onFallbackAppInfo: () -> Unit) {
        val appContext = context.applicationContext
        val setup = runCatching { LocalAdbSetupFactory.create(appContext) }.getOrNull()
        if (setup == null) {
            onFallbackAppInfo()
            return
        }
        scope.launch {
            val stopped = execute(
                packageName = app.packageName,
                ownPackageName = appContext.packageName,
                runForceStop = { pkg ->
                    withContext(Dispatchers.IO) {
                        HomeKeeper.withWirelessDebugging(appContext) { setup.forceStop(pkg) }
                    }
                }
            )
            if (stopped) {
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.app_force_stop_done, app.label),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Log.w(TAG, "Direct force-stop failed for ${app.packageName}; falling back to App Details")
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.app_force_stop_fallback, app.label),
                    Toast.LENGTH_SHORT
                ).show()
                onFallbackAppInfo()
            }
        }
    }

    /** Pure, testable core: validates the target and bounds [runForceStop] by [timeoutMs]. */
    internal suspend fun execute(
        packageName: String,
        ownPackageName: String,
        runForceStop: suspend (String) -> Result<Unit>,
        timeoutMs: Long = TIMEOUT_MS
    ): Boolean {
        if (packageName == ownPackageName || !DeviceCommands.isValidPackageName(packageName)) return false
        val result = withTimeoutOrNull(timeoutMs) {
            runCatching { runForceStop(packageName) }.getOrElse { Result.failure(it) }
        }
        return result?.isSuccess == true
    }
}
