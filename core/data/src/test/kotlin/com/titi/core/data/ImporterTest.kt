package com.titi.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.parse.Credentials
import com.titi.core.parse.XtreamClient
import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import okhttp3.OkHttpClient
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import okio.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImporterTest {
    private lateinit var db: TitiDatabase
    private lateinit var importer: Importer
    private val creds = Credentials("jean", "s3cr3t")

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        importer = Importer(db)
    }

    @After fun close() = db.close()

    private suspend fun newPlaylist(id: String = "p1") =
        db.playlists().upsert(PlaylistEntity(id = id, name = "Maison", kind = "M3U", position = 0, sealedSecret = byteArrayOf(1)))

    private fun m3u(n: Int, prefix: String = "C") = Buffer().writeUtf8(buildString {
        appendLine("#EXTM3U")
        repeat(n) { i ->
            appendLine("#EXTINF:-1 tvg-id=\"t$i\" group-title=\"G${i % 10}\" catchup=\"xc\" catchup-days=\"3\",$prefix$i")
            appendLine("http://h/live/jean/s3cr3t/$i.ts")
        }
    })

    @Test fun `import de 10 000 chaînes par lots de 2 000, sans identifiants en clair`() = runTest {
        newPlaylist()
        val result = importer.importM3u("p1", m3u(10_000), creds, now = 1)
        assertEquals(10_000, result.channels)
        assertEquals(5, result.batches)
        val visible = db.channels().visible("p1")
        assertEquals(10_000, visible.size)
        assertEquals("C0", visible.first().name)
        assertEquals("http://h/live/{u}/{p}/0.ts", visible.first().urlTemplate)
        assertEquals("xc", visible.first().catchupMode)
        assertEquals(3, visible.first().catchupDays)
        assertFalse(db.channels().everything().any { "s3cr3t" in it.urlTemplate || "jean" in it.urlTemplate })
    }

    @Test fun `premier import - les premières chaînes sont visibles avant la fin`() = runTest {
        newPlaylist()
        // Nombre de chaînes visibles juste après le premier lot (sur 3 lots en tout).
        var visibleAfterFirstBatch = -1
        importer.importM3u("p1", m3u(5_000), creds, now = 1, afterBatch = {
            if (visibleAfterFirstBatch < 0) visibleAfterFirstBatch = db.channels().visible("p1").size
        })
        assertEquals(2_000, visibleAfterFirstBatch)
    }

    @Test fun `les titres de rubrique du fournisseur ne sont pas importés comme chaînes`() = runTest {
        newPlaylist()
        val m3u = "#EXTM3U\n#EXTINF:-1,##### SPORTS #####\nhttp://h/sep\n#EXTINF:-1,Sport 1\nhttp://h/s1\n"
        importer.importM3u("p1", Buffer().writeUtf8(m3u), creds, now = 1)
        assertEquals(listOf("Sport 1"), db.channels().visible("p1").map { it.name })
    }

    @Test fun `mise à jour réussie - la nouvelle version remplace l'ancienne`() = runTest {
        newPlaylist()
        importer.importM3u("p1", m3u(3, "Ancienne"), creds, now = 1)
        importer.importM3u("p1", m3u(2, "Nouvelle"), creds, now = 2)
        assertEquals(listOf("Nouvelle0", "Nouvelle1"), db.channels().visible("p1").map { it.name })
        assertEquals(2, db.channels().everything().size)
    }

    @Test fun `mise à jour en échec - l'ancienne version reste et l'erreur est notée`() = runTest {
        newPlaylist()
        importer.importM3u("p1", m3u(3, "Ancienne"), creds, now = 1)
        // Source qui se coupe aux deux tiers (au moins un lot de la nouvelle version est déjà écrit).
        val data = m3u(4_500, "Cassée")
        val limit = data.size * 2 / 3
        val broken = object : ForwardingSource(data) {
            var read = 0L
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (read >= limit) throw IOException("coupure réseau")
                return super.read(sink, minOf(byteCount, 8_192L)).also { if (it > 0) read += it }
            }
        }.buffer()
        val result = importer.importM3u("p1", broken, creds, now = 2)
        assertNotNull(result.error)
        assertEquals(listOf("Ancienne0", "Ancienne1", "Ancienne2"), db.channels().visible("p1").map { it.name })
        assertEquals(3, db.channels().everything().size)
        assertNotNull(db.playlists().byId("p1")!!.lastError)
    }

    @Test fun `import Xtream depuis le faux fournisseur, groupes et replay compris`() = runTest {
        newPlaylist()
        FakeProvider(FakeCatalog(channels = 4_500, groups = 7)).use { p ->
            p.start()
            val client = XtreamClient(p.url("/").trimEnd('/'), Credentials("user", "pass"), OkHttpClient())
            val result = importer.importXtream("p1", client, now = 1)
            assertEquals(null, result.error)
            assertEquals(4_500, result.channels)
            val visible = db.channels().visible("p1")
            assertEquals("Groupe 1", visible.first().groupName)
            assertEquals("${p.url("/").trimEnd('/')}/live/{u}/{p}/1.ts", visible.first().urlTemplate)
            assertEquals("xc", visible.first { it.name == "Chaîne 3" }.catchupMode)
            assertEquals(null, visible.first { it.name == "Chaîne 1" }.catchupMode)
        }
    }

    @Test fun `import Xtream avec mauvais identifiants - erreur notée, rien d'importé`() = runTest {
        newPlaylist()
        FakeProvider(FakeCatalog(channels = 10)).use { p ->
            p.start()
            val client = XtreamClient(p.url("/").trimEnd('/'), Credentials("user", "faux"), OkHttpClient())
            val result = importer.importXtream("p1", client, now = 1)
            assertEquals(0, db.channels().visible("p1").size)
            assertNotNull(result.error)
        }
    }
}
