package com.titi.tv.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.data.ChannelPrefEntity
import com.titi.core.data.FavoriteEntity
import com.titi.core.data.TitiDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: TitiDatabase

    @Before fun open() { db = Room.inMemoryDatabaseBuilder(context, TitiDatabase::class.java).allowMainThreadQueries().build() }
    @After fun close() = db.close()

    @Test fun `une sauvegarde restaurée redonne favoris, noms et réglages`() = runBlocking {
        db.library().addFavorite(FavoriteEntity("p", "Canal 1", 5))
        db.organize().upsertChannelPref(ChannelPrefEntity("p", "Canal 2", hidden = true, customName = "Mon canal"))
        context.getSharedPreferences("titi-look", Context.MODE_PRIVATE).edit().putString("accent", "Vert").putFloat("textScale", 1.1f).commit()
        context.getSharedPreferences("titi-planner", Context.MODE_PRIVATE).edit().putString("smbPassword", "secret").commit()
        val backups = BackupManager(context, db)
        val file = backups.backup()
        // Le mot de passe du partage réseau ne part jamais dans la sauvegarde.
        assertEquals(false, file.readText().contains("secret"))

        // Tout est effacé, puis restauré.
        db.clearAllTables()
        context.getSharedPreferences("titi-look", Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals(1, backups.restore(file.name))
        assertEquals(listOf("Canal 1"), db.library().allFavorites().map { it.channelName })
        assertEquals("Mon canal", db.organize().allChannelPrefs().single().customName)
        assertEquals("Vert", context.getSharedPreferences("titi-look", Context.MODE_PRIVATE).getString("accent", null))
        assertEquals(1.1f, context.getSharedPreferences("titi-look", Context.MODE_PRIVATE).getFloat("textScale", 0f))
    }
}
