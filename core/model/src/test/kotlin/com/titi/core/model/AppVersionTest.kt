package com.titi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppVersionTest {
    @Test
    fun `le code de version suit majeur, mineur, correctif`() {
        assertEquals(10_203, AppVersion.codeOf("1.2.3"))
        assertEquals(100, AppVersion.codeOf("0.1.0"))
    }

    @Test
    fun `une version mal formée est refusée`() {
        assertThrows(IllegalArgumentException::class.java) { AppVersion.codeOf("1.2") }
        assertThrows(IllegalArgumentException::class.java) { AppVersion.codeOf("1.200.3") }
    }
}
