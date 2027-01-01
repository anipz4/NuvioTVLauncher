package com.nuvio.tv.core.party

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyGuestServerTest {
    private val said = mutableListOf<Pair<String, String>>()
    private val reacted = mutableListOf<Pair<String, String>>()
    private var here = emptyList<String>()
    private var chat = listOf(PartyChatMessage("id:1", 1, "mia", "Mia", "hi", 1, mine = false))
    private val server = PartyGuestServer({ "<html>" }, { "The Lantern Keeper" }, "Living Room TV", { chat }, { words, who -> said += who to words }, { emoji, who -> reacted += who to emoji }, { here = it }).apply { start() }

    @After fun close() = server.stop()

    private fun ask(what: String, body: String? = null, guest: String = "guest-one", path: String = server.path): Pair<Int, String> {
        val link = URL("http://127.0.0.1:${server.listeningPort}$path$what").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        link.setRequestProperty("X-Guest", guest)
        if (body != null) { link.requestMethod = "POST"; link.doOutput = true; link.outputStream.use { it.write(body.toByteArray()) } }
        val code = link.responseCode
        return code to (if (code == 200) link.inputStream else link.errorStream)?.bufferedReader()?.readText().orEmpty()
    }
    private fun state(what: String = "state", body: String? = null, guest: String = "guest-one") = PartyApi.json.decodeFromString(PartyGuestPage.serializer(), ask(what, body, guest).second)

    @Test fun `a guest gives a name, reads and writes`() {
        assertEquals(200 to "<html>", ask(""))
        val before = state()
        assertNull(before.name)
        assertTrue(before.messages.isEmpty())
        assertEquals(403, ask("say", "hello").first)
        assertEquals("Zoë", state("name", " Zoë ").name)
        chat = chat + PartyChatMessage("k", null, "me", "Sam", "hello 😭", 2, mine = true, guest = "Zoë")
        assertEquals(listOf("Mia" to false, "Zoë" to true), state("say", "hello 😭").messages.map { it.name to it.mine })
        ask("react", "🔥")
        assertEquals(listOf("Zoë" to "hello 😭"), said)
        assertEquals(listOf("Zoë" to "🔥"), reacted)
    }

    @Test fun `a guest is here until their page has been silent for a while`() {
        var now = 0L
        val guests = PartyGuests { now }
        guests.enter("guest-one", "Alex")
        guests.enter("guest-two", "Robin")
        now = 6 * 60_000L
        guests.name("guest-two")
        assertEquals(listOf("Alex", "Robin"), guests.here())
        now = 11 * 60_000L
        assertEquals(listOf("Robin"), guests.here())
        assertEquals("Alex", guests.name("guest-one")) // Back with the name they had
        assertEquals(listOf("Alex", "Robin"), guests.here())
    }

    @Test fun `the party hears of its own guests at once, and of another TV's by what they write`() {
        val media = PartyMedia("movie", "tt1", "movie", title = "The Lantern Keeper")
        val party = ActiveParty("p", "K7P4XD", "me", "me", listOf(PartyMember("me", "Sam"), PartyMember("m", "Mia")), emptyMap(), media, 3, connected = true)
        fun wrote(from: String, guest: String?) = PartyChatMessage("$from$guest", null, from, "?", "hi", 1, mine = from == "me", guest = guest)
        val all = listOf(wrote("m", "Robin"), wrote("m", "Robin"), wrote("m", null), wrote("me", "Left Long Ago"), wrote("gone", "Kim"))
        assertEquals(listOf(PartyChatGuest("Alex", "me"), PartyChatGuest("Robin", "m")), party.guests(listOf("Alex"), all))
        state("name", "Alex")
        assertEquals(listOf("Alex"), here)
    }

    @Test fun `only the address in the code works`() {
        assertEquals(404, ask("", path = "/chat/wrong/").first)
        assertEquals(404, ask("", path = "/").first)
        assertEquals(400, ask("name", "a".repeat(5_000)).first)
        assertEquals(400, ask("name", "  ").first)
    }

    @Test fun `two guests with one name are told apart, and a flood is stopped`() {
        var now = 0L
        val guests = PartyGuests { now }
        assertEquals("Alex", guests.enter("guest-one", "Alex"))
        assertEquals("alex 2", guests.enter("guest-two", "alex"))
        assertEquals("Alex", guests.enter("guest-one", "Alex"))
        repeat(10) { assertTrue(guests.maySend("guest-one")) }
        assertFalse(guests.maySend("guest-one"))
        assertTrue(guests.maySend("guest-two"))
        now = 11_000L
        assertTrue(guests.maySend("guest-one"))
        assertFalse(guests.maySend("a stranger"))
    }
}
