package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSettingsTest {
    @Test fun `chaque taille de tampon attend plus de vidéo que la précédente`() {
        val starts = BufferSize.entries.map { it.startMs }
        assertEquals(starts.sorted(), starts)
        assertTrue(BufferSize.entries.all { it.maxMs >= 15_000 && it.startMs < it.maxMs })
    }

    @Test fun `les réglages se relisent tels qu'ils ont été écrits`() {
        val s = PlayerSettings(buffer = BufferSize.LARGE, softwareVideo = true, tunneling = true, rwStepSec = 15, leftRewinds = true, autoNextEpisode = false)
        assertEquals(s, PlayerSettings.decode(s.encode()))
    }

    @Test fun `un texte illisible rend les réglages par défaut`() {
        assertEquals(PlayerSettings(), PlayerSettings.decode("n'importe quoi"))
    }
}
