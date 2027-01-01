package com.nuvio.tv.music

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.youtube.AccountScope
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.core.profile.ProtectedProfilePreferences
import fi.iki.elonen.NanoHTTPD
import io.mockk.every
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** What is typed on the phone's page is linked on the TV: Emby and Jellyfin, a music source and a Gemini key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicPhoneSetupTest {
    private val app get() = ApplicationProvider.getApplicationContext<Context>()

    /** The home's Emby server and a music source, in one. */
    private val home = object : NanoHTTPD("127.0.0.1", 0) {
        val asked = mutableListOf<String>()
        override fun serve(session: IHTTPSession): Response {
            asked += session.uri
            val files = HashMap<String, String>()
            if (session.method == Method.POST) session.parseBody(files)
            return when {
                session.uri.endsWith("/Users/AuthenticateByName") ->
                    if (JSONObject(files["postData"].orEmpty()).optString("Pw") == "right") json("""{"User":{"Id":"u1"},"AccessToken":"t1"}""")
                    else newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "Invalid username or password")
                session.uri.endsWith("/manifest.json") -> json("""{"id":"home.songs","name":"Home Songs","version":"1.0.0","resources":["search","stream"]}""")
                else -> json("{}")
            }
        }
        private fun json(body: String) = newFixedLengthResponse(Response.Status.OK, "application/json", body)
    }

    @Before fun open() {
        val opening = CoroutineScope(Dispatchers.Main).launch { MusicRuntime.attach(1, AccountScope.MUSIC) {} }
        repeat(100) { if (opening.isActive) { Thread.sleep(20); ShadowLooper.idleMainLooper() } }
        assertTrue(opening.isCompleted)
        // Their own files need Android's key store, which there is none of here.
        mockkObject(MusicSecurePreferencesStore.Companion, DeviceIpAddress)
        every { MusicSecurePreferencesStore.create(any(), any()) } answers { app.getSharedPreferences(secondArg(), Context.MODE_PRIVATE) }
        every { DeviceIpAddress.get(any()) } returns "127.0.0.1"
        mockkConstructor(ProtectedProfilePreferences::class)
        every { anyConstructed<ProtectedProfilePreferences>().read(any()) } returns null
        every { anyConstructed<ProtectedProfilePreferences>().write(any(), any()) } returns Unit
        home.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
    }

    @After fun close() {
        MusicPhoneSetup.stop()
        home.stop()
        MusicRuntime.current?.close(app)
        unmockkAll()
    }

    private fun page(target: MusicPhoneTarget) = MusicPhoneSetup.start(app, target).url!!

    /** What the page's Connect button does. */
    private fun send(page: String, vararg typed: Pair<String, String>): JSONObject {
        val to = URL(page.substringBefore('?') + "connect").openConnection() as HttpURLConnection
        to.requestMethod = "POST"
        to.doOutput = true
        to.setRequestProperty("Content-Type", "application/json")
        to.outputStream.use { it.write(JSONObject(typed.toMap()).toString().toByteArray()) }
        return JSONObject(to.inputStream.bufferedReader().readText())
    }

    @Test fun `the page has a form for every integration that asks for one`() {
        val html = URL(page(MusicPhoneTarget.EMBY)).readText()
        MusicPhoneTarget.entries.forEach { assertTrue(it.path, "id=\"${it.path}\"" in html && "'${it.path}'" in html) }
    }

    @Test fun `a Jellyfin login is linked, and a wrong password says so`() {
        val page = page(MusicPhoneTarget.EMBY)
        val server = "127.0.0.1:${home.listeningPort}"
        assertFalse(send(page, "embyKind" to "jellyfin", "embyServer" to server, "embyUsername" to "me", "embyPassword" to "wrong").getBoolean("ok"))
        assertFalse(MusicEmby.config.value.configured)
        val answer = send(page, "embyKind" to "jellyfin", "embyServer" to server, "embyUsername" to "me", "embyPassword" to "right")
        assertTrue(answer.toString(), answer.getBoolean("ok"))
        assertEquals(EmbyMusicConfig("http://$server", true, "u1", "t1"), MusicEmby.config.value)
        assertTrue(MusicPhoneSetup.state.value.connected)
        assertTrue(home.asked.all { it == "/Users/AuthenticateByName" })
    }

    @Test fun `a music source is tested and added`() {
        val page = page(MusicPhoneTarget.SOURCE)
        assertFalse(send(page, "sourceUrl" to "").getBoolean("ok"))
        val answer = send(page, "sourceUrl" to "http://127.0.0.1:${home.listeningPort}/manifest.json")
        assertTrue(answer.toString(), answer.getBoolean("ok"))
        assertEquals(listOf("Home Songs"), MusicAddonRegistry.configs.value.map { it.name })
    }

    @Test fun `a Gemini key is saved`() {
        val page = page(MusicPhoneTarget.GEMINI)
        assertFalse(send(page, "geminiKey" to " ").getBoolean("ok"))
        assertFalse(MusicGemini.state.value.configured)
        assertTrue(send(page, "geminiKey" to "my-key").getBoolean("ok"))
        assertTrue(MusicGemini.state.value.configured)
        verify { anyConstructed<ProtectedProfilePreferences>().write(1, "my-key") }
    }
}
