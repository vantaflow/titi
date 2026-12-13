package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayModesTest {
    private val modes = listOf(
        ScreenMode(1, 1920, 1080, 60f), ScreenMode(2, 1920, 1080, 50f), ScreenMode(3, 1920, 1080, 24f),
        ScreenMode(4, 3840, 2160, 60f), ScreenMode(5, 3840, 2160, 50f),
    )
    private val current = modes.first()

    @Test fun `une vidéo à 25 images par seconde passe l'écran en 50 Hz`() {
        assertEquals(2, DisplayModes.best(modes, current, videoFps = 25f, videoHeight = 1080, switchResolution = false, only5060 = false)?.id)
    }

    @Test fun `une vidéo à 24 images par seconde passe l'écran en 24 Hz`() {
        assertEquals(3, DisplayModes.best(modes, current, videoFps = 23.976f, videoHeight = 1080, switchResolution = false, only5060 = false)?.id)
    }

    @Test fun `en 50-60 seulement une vidéo à 24 images ne change rien`() {
        assertNull(DisplayModes.best(modes, current, videoFps = 24f, videoHeight = 1080, switchResolution = false, only5060 = true))
    }

    @Test fun `avec le changement de résolution une vidéo 4K à 50 images passe en 2160p 50 Hz`() {
        assertEquals(5, DisplayModes.best(modes, current, videoFps = 50f, videoHeight = 2160, switchResolution = true, only5060 = false)?.id)
    }

    @Test fun `sans fréquence connue rien ne change`() {
        assertNull(DisplayModes.best(modes, current, videoFps = 0f, videoHeight = 1080, switchResolution = false, only5060 = false))
    }
}
