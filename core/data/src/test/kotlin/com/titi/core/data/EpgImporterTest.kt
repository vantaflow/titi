package com.titi.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream

@RunWith(AndroidJUnit4::class)
class EpgImporterTest {
    private lateinit var db: TitiDatabase
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val now = 1_797_120_000_000L // 2026-12-13 00:00 UTC

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    /** Guide XMLTV : `channels` chaînes, un programme par heure sur `hours` heures à partir de `from`. */
    private fun guide(channels: Int, hours: Int, from: Long = now, title: String = "P") = ByteArrayInputStream(buildString {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(java.time.ZoneOffset.UTC)
        append("<tv>")
        for (c in 0 until channels) for (h in 0 until hours) {
            val s = from + h * hour
            append("<programme start=\"${fmt.format(java.time.Instant.ofEpochMilli(s))} +0000\" stop=\"${fmt.format(java.time.Instant.ofEpochMilli(s + hour))} +0000\" channel=\"c$c\"><title>$title$h</title></programme>")
        }
        append("</tv>")
    }.toByteArray())

    private suspend fun source(id: String, priority: Int, shiftMinutes: Int = 0) =
        db.epg().upsertSource(EpgSourceEntity(id = id, playlistId = "p1", priority = priority, shiftMinutes = shiftMinutes))

    @Test fun `7 jours pour 500 chaînes importés par lots`() = runTest {
        source("s1", 0)
        val count = EpgImporter(db).import("s1", guide(channels = 500, hours = 7 * 24), now)
        assertEquals(500 * 7 * 24, count)
        assertEquals(24, db.epg().programs("p1", "c42", now, now + day).size)
    }

    @Test fun `la source prioritaire gagne pour une chaîne présente dans deux sources`() = runTest {
        source("secours", 1); source("principale", 0)
        EpgImporter(db).import("secours", guide(2, 3, title = "Secours"), now)
        EpgImporter(db).import("principale", guide(1, 3, title = "Principale"), now)
        assertEquals("Principale0", db.epg().programs("p1", "c0", now, now + day).first().title)
        assertEquals("Secours0", db.epg().programs("p1", "c1", now, now + day).first().title) // absente de la principale
    }

    @Test fun `décalage horaire et jours passés non gardés`() = runTest {
        source("s1", 0, shiftMinutes = 60)
        EpgImporter(db).import("s1", guide(1, 2), now)
        assertEquals(now + hour, db.epg().programs("p1", "c0", now, now + day).first().start)
        source("s2", 0)
        val old = EpgImporter(db).import("s2", guide(1, 1, from = now - 5 * day), now)
        assertEquals(0, old)
    }

    @Test fun `une nouvelle importation remplace le guide de la source, et effacer vide tout`() = runTest {
        source("s1", 0)
        EpgImporter(db).import("s1", guide(1, 5, title = "Ancien"), now)
        EpgImporter(db).import("s1", guide(1, 2, title = "Nouveau"), now)
        assertEquals(listOf("Nouveau0", "Nouveau1"), db.epg().programs("p1", "c0", now, now + day).map { it.title })
        db.epg().clearAll()
        assertEquals(0, db.epg().programs("p1", "c0", now, now + day).size)
    }

    @Test fun `le guide attribué à la main survit à une mise à jour de la liste`() = runTest {
        db.epg().setOverride(EpgOverrideEntity("p1", "Chaîne Un", "c7"))
        // Une mise à jour de la liste recrée les chaînes, mais l'attribution est rangée par nom : elle est toujours là.
        db.channels().deleteOtherGenerations("p1", keep = 99)
        assertEquals("c7", db.epg().overrideFor("p1", "Chaîne Un"))
    }
}
