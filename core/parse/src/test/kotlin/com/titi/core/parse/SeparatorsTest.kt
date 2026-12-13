package com.titi.core.parse

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeparatorsTest {
    @Test fun `les titres de rubrique sont reconnus`() {
        assertTrue(Separators.isSeparator("##### 4K UHD 3840P #####"))
        assertTrue(Separators.isSeparator("===== FRANCE ====="))
        assertTrue(Separators.isSeparator("  ***** SPORTS *****  "))
        assertTrue(Separators.isSeparator("----------"))
    }

    @Test fun `les vraies chaînes ne sont pas touchées`() {
        assertFalse(Separators.isSeparator("4K: V SPORT+ UHD 3840P"))
        assertFalse(Separators.isSeparator("FR - TF1 HD"))
        assertFalse(Separators.isSeparator("#1 Music"))
        assertFalse(Separators.isSeparator("Canal+ ##"))
    }
}
