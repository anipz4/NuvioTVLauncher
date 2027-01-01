package com.nuvio.tv.music

import org.junit.Assert.assertEquals
import org.junit.Test

class PlainSoundSelectorTest {
    @Test
    fun `the evened and the voice versions are left out`() {
        assertEquals(listOf(0, 2, 4), changedSounds(listOf("251-drc", "251", "251-vb", "250", "250-drc")))
    }

    @Test
    fun `with nothing else to play they stay`() {
        assertEquals(emptyList<Int>(), changedSounds(listOf("251-drc", "250-drc")))
    }

    @Test
    fun `other sounds are left alone`() {
        assertEquals(emptyList<Int>(), changedSounds(listOf("140", null, "emby-stream")))
    }
}
