package com.titi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogoResolverTest {
    private val folder = listOf("/logos/france-2.png", "/logos/TF1_HD.png", "/logos/Canal+.png", "/logos/eurosport1.svg")

    @Test fun `la priorité choisie décide entre liste, guide et dossier`() {
        val r = LogoResolver(listOf(LogoSource.EPG, LogoSource.PLAYLIST, LogoSource.FOLDER), folder)
        assertEquals("http://guide/1.png", r.logoFor("France 2", playlistLogo = "http://liste/1.png", epgLogo = "http://guide/1.png"))
        assertEquals("http://liste/1.png", r.logoFor("France 2", playlistLogo = "http://liste/1.png", epgLogo = null))
        assertEquals("/logos/france-2.png", r.logoFor("France 2", playlistLogo = null, epgLogo = null))
    }

    @Test fun `correspondance approchée - casse, accents, espaces, suffixes de qualité`() {
        val r = LogoResolver(listOf(LogoSource.FOLDER), folder)
        assertEquals("/logos/TF1_HD.png", r.logoFor("tf1", null, null))
        assertEquals("/logos/TF1_HD.png", r.logoFor("TF 1 FHD", null, null))
        assertEquals("/logos/france-2.png", r.logoFor("FRANCE 2 4K", null, null))
        assertEquals("/logos/eurosport1.svg", r.logoFor("Eurosport 1", null, null))
        assertNull(r.logoFor("Inconnue", null, null))
    }
}
