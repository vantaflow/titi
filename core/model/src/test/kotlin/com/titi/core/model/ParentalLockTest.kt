package com.titi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalLockTest {
    private var now = 0L
    private val minute = 60_000L

    private fun lock(pin: String = "1234") = ParentalLock(clock = { now }).apply { setPin(null, pin) }

    @Test fun `PIN créé, vérifié, jamais gardé en clair`() {
        val l = lock()
        assertTrue(l.check("1234"))
        assertFalse(l.check("0000"))
        assertFalse(l.storedPin().contains("1234"))
    }

    @Test fun `changer le PIN demande l'ancien ; un PIN doit avoir 4 chiffres`() {
        val l = lock()
        assertFalse(l.setPin("0000", "5678"))
        assertTrue(l.setPin("1234", "5678"))
        assertTrue(l.check("5678"))
        assertFalse(l.setPin("5678", "12a4"))
        assertFalse(l.setPin("5678", "123"))
    }

    @Test fun `deux PIN identiques ne donnent pas la même empreinte (sel)`() {
        assertNotEquals(lock().storedPin(), lock().storedPin())
    }

    @Test fun `chaîne bloquée directement ou par son groupe`() {
        val l = lock()
        l.blockedChannels += "p1|Film X"
        l.blockedGroups += "p1|Adultes"
        assertTrue(l.isBlocked("p1", "Film X", "Cinéma"))
        assertTrue(l.isBlocked("p1", "Autre", "Adultes"))
        assertFalse(l.isBlocked("p1", "Autre", "Cinéma"))
    }

    @Test fun `déblocage pour une durée`() {
        val l = lock()
        l.blockedChannels += "p1|X"
        assertTrue(l.unlock("1234", UnlockFor.MINUTES_10))
        assertFalse(l.needsPin("p1", "X", "G"))
        now += 10 * minute
        assertTrue(l.needsPin("p1", "X", "G"))
    }

    @Test fun `déblocage jusqu'à une chaîne non bloquée`() {
        val l = lock()
        l.blockedChannels += "p1|X"
        l.unlock("1234", UnlockFor.UNTIL_UNBLOCKED_CHANNEL)
        assertFalse(l.needsPin("p1", "X", "G"))
        l.onChannelWatched("p1", "Libre", "G")
        assertTrue(l.needsPin("p1", "X", "G"))
    }

    @Test fun `déblocage jusqu'au redémarrage - un nouveau verrou (appli relancée) redemande le PIN`() {
        val l = lock()
        l.blockedChannels += "p1|X"
        l.unlock("1234", UnlockFor.UNTIL_RESTART)
        now += 24 * 60 * minute
        assertFalse(l.needsPin("p1", "X", "G"))
        val relaunched = ParentalLock(clock = { now }, storedPin = l.storedPin()).apply { blockedChannels += "p1|X" }
        assertTrue(relaunched.needsPin("p1", "X", "G"))
    }

    @Test fun `PIN requis pour les réglages, selon l'option`() {
        val l = lock()
        assertFalse(l.needsPinForSettings())
        l.pinForSettings = true
        assertTrue(l.needsPinForSettings())
        l.unlock("1234", UnlockFor.MINUTES_30)
        assertFalse(l.needsPinForSettings())
        assertEquals(false, l.unlock("9999", UnlockFor.HOURS_1))
    }
}
