package com.nuvio.tv.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nuvio.tv.youtube.AccountScope
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The saved copy of the account's library stays for the same account only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MusicSavedAccountTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun opened(saved: String): MusicAccountRepositoryStore {
        File(context.filesDir, "music_account_library.json_p1").writeText(saved)
        return MusicRuntime(1, AccountScope.MUSIC).musicAccountRepository.apply { openLikes(context) }
    }

    @Test fun `the same account keeps its library, another one doesn't`() {
        val saved = """{"liked":[{"videoId":"v1","title":"All Star","artist":"Smash Mouth"}],"playlists":[],"account":7}"""
        val same = opened(saved)
        assertTrue(same.opensWith(7))
        assertEquals("All Star", same.savedLibrary()?.liked?.single()?.title)
        assertFalse(opened(saved).opensWith(8))
        assertFalse("signed in, but the account isn't known", opened(saved).opensWith(null))
    }

    @Test fun `a copy from before it said whose it is is read anew`() = assertFalse(opened("""{"liked":[],"playlists":[]}""").opensWith(7))

    @Test fun `playlists are told before the likes are all in`() {
        val told = mutableListOf<String>()
        val list = java.util.concurrent.CountDownLatch(1)
        readAccountLibrary(
            playlists = { told += "playlists"; list.countDown(); emptyList() },
            playlist = { list.await(5, java.util.concurrent.TimeUnit.SECONDS); told += "likes"; emptyList() },
            card = { null }, shelf = { null }, recover = { false }
        )
        assertEquals(listOf("playlists", "likes"), told)
    }
}
