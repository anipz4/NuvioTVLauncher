package com.nuvio.tv.core.timelimit

import android.content.Context
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.sync.AccountNote
import com.nuvio.tv.core.sync.SyncClientIdentity
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Two devices of one account, sharing its limits through what is kept in the Nuvio account. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TimeLimitStoreTest {
    private val app = RuntimeEnvironment.getApplication()
    private val account = mutableMapOf<String, JsonObject>()
    private var writes = 0

    private inner class Device(val name: String, var owner: String? = "me") {
        private val context = mockk<Context> {
            every { getSharedPreferences(any(), any()) } answers { app.getSharedPreferences("$name ${firstArg<String>()}", Context.MODE_PRIVATE) }
        }
        fun open() = TimeLimitStore(
            context,
            mockk<AuthManager> { every { currentUserId } answers { owner } },
            mockk<AccountNote> {
                coEvery { read(any(), any()) } answers { account[firstArg()] ?: JsonObject(emptyMap()) }
                coEvery { write(any(), any(), any()) } answers { account[firstArg()] = thirdArg(); writes++ }
            },
            mockk<SyncClientIdentity> { every { currentClientId() } returns name }
        )
    }

    @Test fun `extra time given on the phone opens the TV`() = runTest {
        val tv = Device("tv").open()
        val phone = Device("phone").open()
        phone.setRules(2, TimeRules(30))
        assertTrue(phone.sync()); assertTrue(tv.sync())
        tv.watched(2, 1800)
        assertTrue(tv.limits.value.stateOf(2, ZonedDateTime.now()) is TimeState.UsedUp)
        tv.sync(); phone.sync()
        assertEquals(1800L, phone.limits.value.watchedSeconds(2, LocalDate.now()))
        phone.give(2, 15); phone.sync(); tv.sync()
        assertTrue(tv.limits.value.stateOf(2, ZonedDateTime.now()) is TimeState.Open)
    }

    @Test fun `what one device saved over comes back with the other's next turn`() = runTest {
        val tv = Device("tv").open(); val phone = Device("phone").open()
        tv.setRules(2, TimeRules(60)); tv.sync(); phone.sync()
        val before = account.getValue("me")
        tv.watched(2, 100); tv.sync()
        account["me"] = before // The phone had read before the TV saved, and saved after it
        phone.watched(2, 50); phone.sync(); tv.sync(); phone.sync()
        assertEquals(150L, phone.limits.value.watchedSeconds(2, LocalDate.now()))
        writes = 0
        tv.sync(); phone.sync()
        assertEquals("nothing new, nothing sent", 0, writes)
    }

    @Test fun `limits last a restart, and don't go along to another account`() = runTest {
        val device = Device("tv")
        device.open().run { setRules(2, TimeRules(60)); sync() }
        assertEquals(60, device.open().limits.value.rulesOf(2).dailyMinutes)
        device.owner = "someone else"
        val store = device.open()
        store.sync()
        assertFalse(store.limits.value.rulesOf(2).on)
        assertEquals(null, account["someone else"])
        device.owner = null
        assertFalse(store.sync())
    }

    @Test fun `what can't be read isn't written over, and a deleted profile leaves no limits`() = runTest {
        account["me"] = JsonObject(mapOf("rules" to JsonPrimitive("newer")))
        val store = Device("tv").open()
        store.setRules(2, TimeRules(60))
        assertFalse(store.sync())
        assertEquals(0, writes)
        store.forget(2)
        assertFalse(store.limits.value.rulesOf(2).on)
    }
}
