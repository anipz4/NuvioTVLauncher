package com.nuvio.tv.core.launcher

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Compose does no accessibility work while only harmless services run, and all of it as soon as another one does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class AccessibilityTreeGateTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val manager by lazy { compose.activity.getSystemService(AccessibilityManager::class.java) }
    private lateinit var view: View

    private fun running(vararg packages: String) {
        shadowOf(manager).setEnabledAccessibilityServiceList(packages.map { name ->
            AccessibilityServiceInfo().also {
                ReflectionHelpers.setField(it, "mResolveInfo", ResolveInfo().apply { serviceInfo = ServiceInfo().apply { packageName = name } })
            }
        })
        shadowOf(manager).setEnabled(packages.isNotEmpty())
    }

    private fun open() {
        compose.runOnUiThread {
            setLauncherContent(compose.activity) {
                view = LocalView.current
                BasicText("Home")
            }
        }
        compose.waitForIdle()
    }

    private fun comeBack() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    private fun composesList(): Any? {
        val delegate = checkNotNull(ViewCompat.getAccessibilityDelegate(view))
        return delegate.javaClass.getDeclaredField(ComposeServiceList.FIELD).apply { isAccessible = true }.get(delegate)
    }

    @Test fun `the Home button service alone gives Compose nothing to do`() {
        running(compose.activity.packageName)
        open()
        assertEquals(emptyList<Any>(), composesList())
    }

    @Test fun `a screen reader next to it gets everything`() {
        running(compose.activity.packageName, "com.google.android.marvin.talkback")
        open()
        assertNotEquals(emptyList<Any>(), composesList())
    }

    @Test fun `a screen reader switched on later gets everything, and the work stops again without it`() {
        running(compose.activity.packageName)
        open()
        running(compose.activity.packageName, "com.google.android.marvin.talkback")
        comeBack()
        assertNotEquals(emptyList<Any>(), composesList())
        running(compose.activity.packageName)
        comeBack()
        assertEquals(emptyList<Any>(), composesList())
    }
}
