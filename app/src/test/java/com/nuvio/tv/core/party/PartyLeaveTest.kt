package com.nuvio.tv.core.party

import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.ServerCapabilities
import com.nuvio.tv.domain.model.ServerConfiguration
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Leaving a watch party, and ending it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PartyLeaveTest {
    private val movie = PartyMedia("movie", "tt1", "movie", title = "The Lantern Keeper")
    private val api = mockk<PartyApi>(relaxed = true)
    private val repository = PartyRepository(
        api, mockk(relaxed = true), mockk<AuthManager> { every { authState } returns MutableStateFlow(AuthState.FullAccount("u", "sam@example.com")) }, mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true) { every { currentClientId() } returns "device" }, ServerConfiguration("https://example.com", "key", ServerCapabilities(true, true, watchParty = true), isCustom = true)
    )

    private suspend fun enter(vararg names: String) {
        coEvery { api.create(any(), any(), any()) } returns PartySnapshot(PartyInfo("p", "K7P4XD", hostMemberId = "Sam", media = movie), names.map { PartyMember(it, it) }, memberId = "Sam")
        assertNull(repository.create(movie))
    }
    private suspend fun gone() = withTimeout(5_000) { repository.state.first { it.party == null } }

    @Test fun `alone, leaving ends the party`() = runBlocking {
        enter("Sam")
        coEvery { api.end(any(), any()) } returns PartySnapshot(ok = true)
        repository.leave()
        gone()
        coVerify(timeout = 5_000) { api.end("p", any()) }
        coVerify(exactly = 0) { api.leave(any(), any()) }
    }

    @Test fun `with others, it goes on without you, and you are out before the server has answered`() = runBlocking {
        enter("Sam", "Mia")
        val answer = CompletableDeferred<PartySnapshot>()
        coEvery { api.leave(any(), any()) } coAnswers { answer.await() }
        repository.leave()
        gone()
        coVerify(timeout = 5_000) { api.leave("p", any()) }
        coVerify(exactly = 0) { api.end(any(), any()) }
        answer.complete(PartySnapshot(ok = true))
        Unit
    }

    @Test fun `without a connection the server hears it later`() = runBlocking {
        enter("Sam", "Mia")
        coEvery { api.end(any(), any()) } throws IllegalStateException("offline") andThen PartySnapshot(ok = true)
        val event = async(start = CoroutineStart.UNDISPATCHED) { repository.events.first() }
        repository.end()
        gone()
        assertEquals(PartyEvent.Left, withTimeout(5_000) { event.await() })
        coVerify(timeout = 10_000, exactly = 2) { api.end("p", any()) }
    }
}
