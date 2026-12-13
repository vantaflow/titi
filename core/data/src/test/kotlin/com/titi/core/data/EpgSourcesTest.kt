package com.titi.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpgSourcesTest {
    private lateinit var db: TitiDatabase

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    @Test fun `le guide Xtream est ajouté une fois, derrière les sources saisies à la main, sans identifiants`() = runTest {
        EpgSources(db).ensureXtreamSource("p1", "http://h:8080")
        EpgSources(db).ensureXtreamSource("p1", "http://h:8080")
        val source = db.epg().source(EpgSources.xtreamSourceId("p1"))!!
        assertEquals(EpgSources.XTREAM_PRIORITY, source.priority)
        assertEquals("http://h:8080/xmltv.php?username={u}&password={p}", source.urlTemplate)
    }

    @Test fun `mise à jour planifiée - due si jamais chargé ou intervalle dépassé`() {
        val h = 3_600_000L
        assertTrue(EpgSources.isDue(lastUpdate = 0, intervalHours = 12, now = 5 * h))
        assertFalse(EpgSources.isDue(lastUpdate = 10 * h, intervalHours = 12, now = 21 * h))
        assertTrue(EpgSources.isDue(lastUpdate = 10 * h, intervalHours = 12, now = 22 * h))
    }
}
