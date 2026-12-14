package com.titi.tv.ui.common

import com.titi.core.data.ChannelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelsTest {
    private fun channel(rowId: Long) = ChannelEntity(
        rowId = rowId, playlistId = "p", generation = 1, position = rowId.toInt(), name = "C$rowId", groupName = "G",
        number = null, urlTemplate = "", tvgId = null, logo = null, catchupMode = null, catchupDays = 0,
    )
    private val channels = listOf(channel(10), channel(20), channel(30))

    @Test fun trouveLaChaineParSonIdentifiant() = assertEquals(20L, channels.byRowId("20")?.rowId)

    @Test fun positionDeLaChaine() = assertEquals(2, channels.indexOfRowId("30"))

    @Test fun identifiantInconnuOuInvalide() {
        assertNull(channels.byRowId("99"))
        assertNull(channels.byRowId(null))
        assertNull(channels.byRowId("abc"))
        assertEquals(-1, channels.indexOfRowId("abc"))
    }
}
