package com.titi.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NameCleanerTest {
    @Test fun `les préfixes et suffixes réglés sont retirés du nom`() {
        val clean = NameCleaner("US:, UK:", "| HD, | FHD")
        assertEquals("CNN", clean("US: CNN | HD"))
        assertEquals("BBC One", clean("UK: BBC One | FHD"))
    }

    @Test fun `sans réglage le nom ne change pas`() {
        assertEquals("FR: TF1", NameCleaner("", "")("FR: TF1"))
    }

    @Test fun `un nom qui deviendrait vide garde son nom d'origine`() {
        assertEquals("US:", NameCleaner("US:", "")("US:"))
    }

    @Test fun `la casse des préfixes est ignorée`() {
        assertEquals("CNN", NameCleaner("us:", "")("US: CNN"))
    }
}
