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
class WatchTrackerTest {
    private lateinit var db: TitiDatabase
    private var settings = WatchSettings(recentDelayMs = 10_000, recentCount = 2, historyDelayMs = 30_000, historyDays = 1)
    private lateinit var tracker: WatchTracker
    private val day = 86_400_000L

    @Before fun open() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TitiDatabase::class.java)
            .allowMainThreadQueries().build()
        tracker = WatchTracker(db) { settings }
        db.playlists().upsert(PlaylistEntity("p1", "Maison", "M3U", 0, sealedSecret = byteArrayOf(1)))
        val m3u = buildString { appendLine("#EXTM3U"); listOf("A", "B", "C").forEach { appendLine("#EXTINF:-1,$it"); appendLine("http://h/$it") } }
        Importer(db).importM3u("p1", Buffer().writeUtf8(m3u), Credentials("", ""), now = 1)
    }

    @After fun close() = db.close()

    private suspend fun ch(name: String) = db.channels().visible("p1").first { it.name == name }

    @Test fun `une chaîne regardée moins longtemps que le délai n'entre pas dans les récents`() = runTest {
        tracker.onWatched(ch("A"), watchedMs = 9_000, now = 100)
        assertEquals(0, db.history().recents().size)
        assertEquals(9_000L, db.organize().stats("p1").first { it.channelName == "A" }.watchMs)
    }

    @Test fun `récents - les plus récents d'abord, nombre limité, sans doublon`() = runTest {
        tracker.onWatched(ch("A"), 20_000, now = 100)
        tracker.onWatched(ch("B"), 20_000, now = 200)
        tracker.onWatched(ch("A"), 20_000, now = 300)
        tracker.onWatched(ch("C"), 20_000, now = 400)
        assertEquals(listOf("C", "A"), db.history().recents().map { it.channelName })
    }

    @Test fun `historique - au-delà de son délai, et les jours trop anciens sont oubliés`() = runTest {
        tracker.onWatched(ch("A"), 40_000, now = 1_000)
        tracker.onWatched(ch("B"), 20_000, now = 2_000) // sous le délai de l'historique
        assertEquals(listOf("A"), db.history().history().map { it.channelName })
        tracker.onWatched(ch("C"), 40_000, now = 1_000 + 2 * day)
        assertEquals(listOf("C"), db.history().history().map { it.channelName })
    }
}
