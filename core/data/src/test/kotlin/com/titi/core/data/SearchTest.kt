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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchTest {
    private lateinit var db: TitiDatabase
    private lateinit var search: Search
    private val now = 1_797_120_000_000L
    private val hour = 3_600_000L

    @Before fun open() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        search = Search(db)
        db.playlists().upsert(PlaylistEntity("p1", "Maison", "M3U", 0, sealedSecret = byteArrayOf(1)))
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="f2",France 2
            http://h/f2
            #EXTINF:-1 tvg-id="tele" catchup="xc",Télé Bonjour
            http://h/tele
            #EXTINF:-1 tvg-id="f3",France 3
            http://h/f3
        """.trimIndent()
        Importer(db).importM3u("p1", Buffer().writeUtf8(m3u), Credentials("", ""), now = 1)
        db.epg().upsertSource(EpgSourceEntity("s1", "p1", 0))
        db.epg().insertPrograms(listOf(
            ProgramEntity(sourceId = "s1", epgChannelId = "f2", start = now - 3 * hour, stop = now - 2 * hour, title = "Journal passé", description = null),
            ProgramEntity(sourceId = "s1", epgChannelId = "tele", start = now - 3 * hour, stop = now - 2 * hour, title = "Journal du matin", description = null),
            ProgramEntity(sourceId = "s1", epgChannelId = "f3", start = now + hour, stop = now + 2 * hour, title = "Journal à venir", description = null),
        ))
    }

    @After fun close() = db.close()

    @Test fun `sans accents ni majuscules, en début de mot`() = runTest {
        assertEquals(listOf("France 2"), search.search("france 2", SearchOptions(), now).channels.map { it.name })
        assertEquals(listOf("Télé Bonjour"), search.search("TELE", SearchOptions(), now).channels.map { it.name })
        assertEquals(listOf("France 2", "France 3"), search.search("fran", SearchOptions(), now).channels.map { it.name })
    }

    @Test fun `favoris d'abord`() = runTest {
        Library(db).toggleFavorite(db.channels().visible("p1").first { it.name == "France 3" })
        assertEquals(listOf("France 3", "France 2"), search.search("france", SearchOptions(favoritesFirst = true), now).channels.map { it.name })
        assertEquals(listOf("France 2", "France 3"), search.search("france", SearchOptions(favoritesFirst = false), now).channels.map { it.name })
    }

    @Test fun `programmes passés seulement avec replay, sauf option`() = runTest {
        val titles = search.search("journal", SearchOptions(), now).programs.map { it.title }
        assertEquals(listOf("Journal du matin", "Journal à venir"), titles)
        assertEquals(3, search.search("journal", SearchOptions(showPastWithoutReplay = true), now).programs.size)
    }

    @Test fun `historique des recherches, et signes FTS sans danger`() = runTest {
        search.search("france", SearchOptions(), now)
        search.search("télé", SearchOptions(), now + 1)
        assertEquals(listOf("télé", "france"), search.history())
        assertEquals(0, search.search("\"*-(", SearchOptions(), now).channels.size)
        assertNull(Search.toMatch("  \" * "))
        assertEquals("fran* 2*", Search.toMatch("fran 2"))
    }
}
