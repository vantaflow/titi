package com.titi.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalLockTest {
    private val min = 60_000L

    @Test fun `une chaîne bloquée demande le PIN`() {
        assertTrue(ParentalLock(UnlockDuration.MIN_10).needsPin(blocked = true, now = 0))
    }

    @Test fun `une chaîne libre ne demande rien`() {
        assertFalse(ParentalLock(UnlockDuration.MIN_10).needsPin(blocked = false, now = 0))
    }

    @Test fun `après le PIN la chaîne reste ouverte pendant la durée choisie`() {
        val lock = ParentalLock(UnlockDuration.MIN_10)
        lock.unlocked(now = 0)
        assertFalse(lock.needsPin(blocked = true, now = 9 * min))
        assertTrue(lock.needsPin(blocked = true, now = 11 * min))
    }

    @Test fun `jusqu'à une chaîne non bloquée le blocage revient en passant sur une chaîne libre`() {
        val lock = ParentalLock(UnlockDuration.UNTIL_UNBLOCKED_CHANNEL)
        lock.unlocked(now = 0)
        assertFalse(lock.needsPin(blocked = true, now = 1))
        lock.watched(blocked = false)
        assertTrue(lock.needsPin(blocked = true, now = 2))
    }

    @Test fun `jusqu'au redémarrage le déblocage dure toute la session`() {
        val lock = ParentalLock(UnlockDuration.UNTIL_RESTART)
        lock.unlocked(now = 0)
        assertFalse(lock.needsPin(blocked = true, now = 100 * 60 * min))
    }

    @Test fun `le PIN est vérifié par son empreinte`() {
        val stored = Pin.hash("1234", salt = "sel")
        assertTrue(Pin.matches("1234", stored))
        assertFalse(Pin.matches("0000", stored))
    }
}
