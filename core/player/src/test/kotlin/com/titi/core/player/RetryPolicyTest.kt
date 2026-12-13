package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetryPolicyTest {
    @Test fun `trois essais espacés de 1, 2 puis 4 secondes, puis abandon`() {
        val p = RetryPolicy()
        assertEquals(1_000L, p.nextDelay())
        assertEquals(2_000L, p.nextDelay())
        assertEquals(4_000L, p.nextDelay())
        assertNull(p.nextDelay())
    }

    @Test fun `une lecture réussie remet le compteur à zéro`() {
        val p = RetryPolicy()
        p.nextDelay(); p.nextDelay()
        p.reset()
        assertEquals(1_000L, p.nextDelay())
    }
}
