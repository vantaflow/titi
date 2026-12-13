package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class MultiviewTest {
    @Test fun `sans information on autorise deux vignettes`() {
        assertEquals(2, Multiview.maxTiles(decoders = null, connections = null))
    }

    @Test fun `quatre décodeurs et quatre connexions donnent quatre vignettes`() {
        assertEquals(4, Multiview.maxTiles(decoders = 16, connections = 4))
    }

    @Test fun `le fournisseur limite le nombre de vignettes`() {
        assertEquals(1, Multiview.maxTiles(decoders = 8, connections = 1))
    }

    @Test fun `jamais plus de quatre vignettes`() {
        assertEquals(4, Multiview.maxTiles(decoders = 32, connections = null))
    }

    @Test fun `disposition selon le nombre de vignettes`() {
        assertEquals(1 to 1, Multiview.grid(1))
        assertEquals(2 to 1, Multiview.grid(2))
        assertEquals(2 to 2, Multiview.grid(3))
        assertEquals(2 to 2, Multiview.grid(4))
    }
}
