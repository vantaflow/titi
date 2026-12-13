package com.titi.core.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface OrganizeDao {
    @Query("SELECT * FROM channel_prefs WHERE playlistId = :playlistId") suspend fun channelPrefs(playlistId: String): List<ChannelPrefEntity>

    @Query("SELECT * FROM channel_prefs WHERE playlistId = :playlistId AND channelName = :name")
    suspend fun channelPref(playlistId: String, name: String): ChannelPrefEntity?

    @Upsert suspend fun upsertChannelPref(pref: ChannelPrefEntity)

    // Sauvegarde et restauration : toutes les lignes, telles quelles.
    @Query("SELECT * FROM channel_prefs") suspend fun allChannelPrefs(): List<ChannelPrefEntity>
    @Query("SELECT * FROM group_prefs") suspend fun allGroupPrefs(): List<GroupPrefEntity>

    @Query("SELECT * FROM group_prefs WHERE playlistId = :playlistId") suspend fun groupPrefs(playlistId: String): List<GroupPrefEntity>

    @Query("SELECT * FROM group_prefs WHERE playlistId = :playlistId AND groupName = :name")
    suspend fun groupPref(playlistId: String, name: String): GroupPrefEntity?

    @Upsert suspend fun upsertGroupPref(pref: GroupPrefEntity)

    /** Oublie l'ordre manuel des chaînes d'un groupe (le tri revient à l'ordre de la liste). */
    @Query(
        """UPDATE channel_prefs SET manualPosition = NULL WHERE playlistId = :playlistId AND channelName IN
           (SELECT c.name FROM channels c JOIN playlists p ON p.id = c.playlistId AND c.generation = p.activeGeneration
            WHERE c.playlistId = :playlistId AND c.groupName = :groupName)""",
    )
    suspend fun resetPositions(playlistId: String, groupName: String)

    @Query("SELECT * FROM channel_stats WHERE playlistId = :playlistId") suspend fun stats(playlistId: String): List<ChannelStatsEntity>

    @Query("UPDATE channel_stats SET watchMs = 0") suspend fun resetWatchTime()

    @Query("UPDATE channel_stats SET watchMs = watchMs + :ms WHERE playlistId = :playlistId AND channelName = :name")
    suspend fun addWatchTime(playlistId: String, name: String, ms: Long)

    /** Note la première apparition des chaînes d'une génération (celles déjà connues ne changent pas). */
    @Query(
        """INSERT OR IGNORE INTO channel_stats (playlistId, channelName, firstSeen, lastChanged, watchMs, rating)
           SELECT playlistId, name, :now, :now, 0, 0 FROM channels WHERE playlistId = :playlistId AND generation = :generation""",
    )
    suspend fun recordFirstSeen(playlistId: String, generation: Int, now: Long)

    /** Note un changement pour les chaînes dont l'adresse diffère entre l'ancienne et la nouvelle génération. */
    @Query(
        """UPDATE channel_stats SET lastChanged = :now WHERE playlistId = :playlistId AND channelName IN
           (SELECT n.name FROM channels n JOIN channels o ON o.playlistId = n.playlistId AND o.name = n.name
            WHERE n.playlistId = :playlistId AND n.generation = :newGeneration AND o.generation = :oldGeneration
              AND o.urlTemplate <> n.urlTemplate)""",
    )
    suspend fun recordChanges(playlistId: String, oldGeneration: Int, newGeneration: Int, now: Long)
}
