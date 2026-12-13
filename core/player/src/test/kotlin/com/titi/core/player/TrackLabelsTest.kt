package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackLabelsTest {
    @Test fun `une piste audio montre sa langue et ses canaux`() {
        assertEquals("Français · 5.1", TrackLabels.audio(language = "fr", channels = 6, label = null))
    }

    @Test fun `une piste stéréo sans langue a un nom lisible`() {
        assertEquals("Piste 2 · Stéréo", TrackLabels.audio(language = null, channels = 2, label = null, index = 1))
    }

    @Test fun `le nom donné par le flux passe avant la langue`() {
        assertEquals("Commentaires · Stéréo", TrackLabels.audio(language = "en", channels = 2, label = "Commentaires"))
    }

    @Test fun `une piste vidéo montre sa hauteur`() {
        assertEquals("1080p", TrackLabels.video(height = 1080, index = 0))
    }
}
