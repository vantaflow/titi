package com.titi.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.parse.Credentials
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChannelOrganizerTest {
    private lateinit var db: TitiDatabase
    private lateinit var org: ChannelOrganizer

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        org = ChannelOrganizer(db)
    }

    @After fun close() = db.close()

    /** Importe la liste « p1 » : chaque entrée = nom, groupe, adresse. */
    private suspend fun import(now: Long, vararg entries: Triple<String, String, String>) {
        if (db.playlists().byId("p1") == null) db.playlists().upsert(PlaylistEntity("p1", "Maison", "M3U", 0, sealedSecret = byteArrayOf(1)))
        val m3u = buildString { appendLine("#EXTM3U"); entries.forEach { (n, g, u) -> appendLine("#EXTINF:-1 group-title=\"$g\",$n"); appendLine(u) } }
        Importer(db).importM3u("p1", Buffer().writeUtf8(m3u), Credentials("", ""), now)
    }

    private suspend fun names(sort: ChannelSort, group: String = "G", hidden: Boolean = false) =
        org.channelsOf("p1", group, sort, hidden).map { it.displayName }

    private suspend fun ch(name: String) = db.channels().visible("p1").first { it.name == name }

    @Test fun `masquer une chaîne, la revoir dans Gérer la visibilité, puis l'afficher`() = runTest {
        import(1, Triple("A", "G", "http://h/a"), Triple("B", "G", "http://h/b"))
        org.setChannelHidden(ch("A"), true)
        assertEquals(listOf("B"), names(ChannelSort.PLAYLIST))
        assertEquals(listOf("A", "B"), names(ChannelSort.PLAYLIST, hidden = true))
        org.setChannelHidden(ch("A"), false)
        assertEquals(listOf("A", "B"), names(ChannelSort.PLAYLIST))
    }

    @Test fun `renommer puis restaurer une chaîne et un groupe`() = runTest {
        import(1, Triple("A", "G", "http://h/a"))
        org.renameChannel(ch("A"), "Ma chaîne")
        org.renameGroup("p1", "G", "Mon groupe")
        assertEquals(listOf("Ma chaîne"), names(ChannelSort.PLAYLIST))
        assertEquals(listOf("G" to "Mon groupe"), org.groupsOf("p1"))
        org.renameChannel(ch("A"), null)
        org.renameGroup("p1", "G", "  ")
        assertEquals(listOf("A"), names(ChannelSort.PLAYLIST))
        assertEquals(listOf("G" to "G"), org.groupsOf("p1"))
    }

    @Test fun `masquer un groupe`() = runTest {
        import(1, Triple("A", "G", "http://h/a"), Triple("B", "H", "http://h/b"))
        org.setGroupHidden("p1", "H", true)
        assertEquals(listOf("G"), org.groupsOf("p1").map { it.first })
        assertEquals(listOf("G", "H"), org.groupsOf("p1", includeHidden = true).map { it.first })
    }

    @Test fun `tris - liste, nom, ajout, modification, temps de visionnage`() = runTest {
        import(1, Triple("b", "G", "http://h/b"), Triple("A", "G", "http://h/a"))
        import(2, Triple("b", "G", "http://h/b2"), Triple("A", "G", "http://h/a"), Triple("C", "G", "http://h/c"))
        assertEquals(listOf("b", "A", "C"), names(ChannelSort.PLAYLIST))
        assertEquals(listOf("A", "b", "C"), names(ChannelSort.NAME))
        assertEquals("C", names(ChannelSort.ADDED).first())        // apparue au 2e import
        assertEquals(listOf("b", "C"), names(ChannelSort.MODIFIED).take(2).sorted().let { listOf("b", "C").filter { n -> n in it } })
        assertEquals(2L, db.organize().stats("p1").first { it.channelName == "b" }.lastChanged) // adresse changée au 2e import
        assertEquals(1L, db.organize().stats("p1").first { it.channelName == "A" }.lastChanged)
        db.organize().addWatchTime("p1", "A", 60_000)
        assertEquals("A", names(ChannelSort.WATCH_TIME).first())
        org.resetWatchTime()
        assertEquals(0L, db.organize().stats("p1").first { it.channelName == "A" }.watchMs)
    }

    @Test fun `ordre manuel puis réinitialisation des positions`() = runTest {
        import(1, Triple("A", "G", "http://h/a"), Triple("B", "G", "http://h/b"), Triple("C", "G", "http://h/c"))
        org.setManualOrder(listOf(ch("C"), ch("A")))
        assertEquals(listOf("C", "A", "B"), names(ChannelSort.MANUAL))
        org.resetPositions("p1", "G")
        assertEquals(listOf("A", "B", "C"), names(ChannelSort.MANUAL))
    }
}
