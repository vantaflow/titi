package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    @Test fun `un programme passé dans la fenêtre du replay peut se revoir`() {
        assertTrue(Replay.canReplay("xc", days = 3, start = now - 2 * hour, now = now))
    }

    @Test fun `une chaîne sans replay ne propose rien`() {
        assertFalse(Replay.canReplay(null, days = 3, start = now - hour, now = now))
    }

    @Test fun `un programme plus vieux que la fenêtre ne peut pas se revoir`() {
        assertFalse(Replay.canReplay("xc", days = 1, start = now - 30 * hour, now = now))
    }

    @Test fun `un programme à venir ne peut pas se revoir`() {
        assertFalse(Replay.canReplay("xc", days = 1, start = now + hour, now = now))
    }

    @Test fun `sans nombre de jours annoncé la fenêtre est d'un jour`() {
        assertTrue(Replay.canReplay("default", days = 0, start = now - 20 * hour, now = now))
    }

    @Test fun `reculer de 30 secondes depuis le direct passe en replay`() {
        assertEquals(now - 30_000, Replay.seek(watched = now, delta = -30_000, now = now, days = 1))
    }

    @Test fun `avancer jusqu'au direct rend null (retour au direct)`() {
        assertNull(Replay.seek(watched = now - 20_000, delta = 30_000, now = now, days = 1))
    }

    @Test fun `on ne recule pas avant le début de la fenêtre du replay`() {
        assertEquals(now - 24 * hour, Replay.seek(watched = now - 23 * hour, delta = -2 * hour, now = now, days = 1))
    }
}
