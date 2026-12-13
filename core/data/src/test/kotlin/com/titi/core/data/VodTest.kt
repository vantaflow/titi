package com.titi.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.parse.Credentials
import com.titi.core.parse.XtreamClient
import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VodTest {
    private lateinit var db: TitiDatabase
    private var time = 0L

    @Before fun open() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        db.playlists().upsert(PlaylistEntity("p1", "Maison", "XTREAM", 0, sealedSecret = byteArrayOf(1)))
    }

    @After fun close() = db.close()

    @Test fun `films et séries importés après le direct, catégories et adresses sans identifiants`() = runTest {
        FakeProvider(FakeCatalog(channels = 5, movies = 9, series = 4)).use { p ->
            p.start()
            val client = XtreamClient(p.url("/").trimEnd('/'), Credentials("user", "pass"), OkHttpClient())
            Importer(db).importXtream("p1", client, now = 1)
            Importer(db).importXtreamVod("p1", client)
            val movies = db.vod().items("p1", "MOVIE")
            assertEquals(9, movies.size)
            assertEquals(3, movies.count { it.category == "Films 1" })
            assertTrue(movies.all { "{u}/{p}" in it.urlTemplate })
            assertEquals(4, db.vod().items("p1", "SERIES").size)
            // Nouvelle mise à jour : l'ancienne VOD est remplacée, pas doublée.
            Importer(db).importXtreamVod("p1", client)
            assertEquals(9, db.vod().items("p1", "MOVIE").size)
        }
    }

    @Test fun `Reprendre proposé seulement entre 30 secondes et 95 pour cent`() = runTest {
        val vod = Vod(db) { ++time }
        assertEquals(ResumeChoice.START, vod.resumeChoice("p1", "m1").first)
        vod.savePosition("p1", "m1", positionMs = 10_000, durationMs = 6_000_000)
        assertEquals(ResumeChoice.START, vod.resumeChoice("p1", "m1").first)
        vod.savePosition("p1", "m1", positionMs = 1_200_000, durationMs = 6_000_000)
        assertEquals(ResumeChoice.RESUME_OR_START to 1_200_000L, vod.resumeChoice("p1", "m1"))
        vod.savePosition("p1", "m1", positionMs = 5_900_000, durationMs = 6_000_000)
        assertEquals(ResumeChoice.START, vod.resumeChoice("p1", "m1").first)
    }

    @Test fun `Ma liste - films, séries et programmes, rangés par type`() = runTest {
        val vod = Vod(db) { ++time }
        assertTrue(vod.toggleMyList("MOVIE", "p1", "m1", "Film 1"))
        assertTrue(vod.toggleMyList("SERIES", "p1", "s1", "Série 1"))
        assertTrue(vod.toggleMyList("PROGRAM", "p1", "f2|1797120000000", "Journal"))
        assertEquals(listOf("Film 1"), db.vod().myList("MOVIE").map { it.title })
        assertFalse(vod.toggleMyList("MOVIE", "p1", "m1", "Film 1"))
        assertEquals(0, db.vod().myList("MOVIE").size)
        assertEquals(1, db.vod().myList("PROGRAM").size)
    }
}
