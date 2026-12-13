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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryTest {
    private lateinit var db: TitiDatabase
    private lateinit var library: Library
    private var time = 0L

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        library = Library(db, clock = { ++time })
    }

    @After fun close() = db.close()

    /** Liste « p1 » importée avec les chaînes nommées. */
    private suspend fun playlist(vararg names: String) {
        if (db.playlists().byId("p1") == null) db.playlists().upsert(PlaylistEntity("p1", "Maison", "M3U", 0, sealedSecret = byteArrayOf(1)))
        val m3u = buildString { appendLine("#EXTM3U"); names.forEach { appendLine("#EXTINF:-1,$it"); appendLine("http://h/$it.ts") } }
        Importer(db).importM3u("p1", Buffer().writeUtf8(m3u), Credentials("", ""), now = ++time)
    }

    private suspend fun channel(name: String) = db.channels().visible("p1").first { it.name == name }

    @Test fun `favoris - ajouter, retirer, dans l'ordre d'ajout`() = runTest {
        playlist("A", "B", "C")
        assertTrue(library.toggleFavorite(channel("C")))
        assertTrue(library.toggleFavorite(channel("A")))
        assertEquals(listOf("C", "A"), library.favorites().map { it.name })
        assertFalse(library.toggleFavorite(channel("C")))
        assertEquals(listOf("A"), library.favorites().map { it.name })
    }

    @Test fun `groupe personnalisé - créer, renommer, copier, déplacer, supprimer sans toucher aux chaînes`() = runTest {
        playlist("A", "B", "C")
        val sport = library.createGroup("Sport ")
        val infos = library.createGroup("Infos")
        library.renameGroup(sport, "Sports")
        assertEquals(listOf("Sports", "Infos"), db.library().groups().map { it.name })
        library.copyToGroup(sport, listOf(channel("B"), channel("A"), channel("B")))
        assertEquals(listOf("B", "A"), library.groupChannels(sport).map { it.name })
        library.moveToGroup(sport, infos, listOf(channel("A")))
        assertEquals(listOf("B"), library.groupChannels(sport).map { it.name })
        assertEquals(listOf("A"), library.groupChannels(infos).map { it.name })
        library.deleteGroup(sport)
        assertEquals(listOf("Infos"), db.library().groups().map { it.name })
        assertEquals(3, db.channels().visible("p1").size)
    }

    @Test fun `un groupe limité à certaines listes ne montre que leurs chaînes`() = runTest {
        playlist("A")
        val g = library.createGroup("Choix")
        library.copyToGroup(g, listOf(channel("A")))
        library.setGroupPlaylists(g, listOf("autre-liste"))
        assertEquals(0, library.groupChannels(g).size)
        library.setGroupPlaylists(g, emptyList())
        assertEquals(1, library.groupChannels(g).size)
    }

    @Test fun `favoris et groupes conservés après une mise à jour de la liste`() = runTest {
        playlist("A", "B")
        library.toggleFavorite(channel("B"))
        val g = library.createGroup("G")
        library.copyToGroup(g, listOf(channel("A")))
        playlist("B", "A", "Nouvelle") // mise à jour : chaînes recréées, ordre changé
        assertEquals(listOf("B"), library.favorites().map { it.name })
        assertEquals(listOf("A"), library.groupChannels(g).map { it.name })
    }
}
