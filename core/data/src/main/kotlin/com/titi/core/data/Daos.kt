package com.titi.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface PlaylistDao {
    @Upsert suspend fun upsert(playlist: PlaylistEntity)

    @Query("SELECT * FROM playlists WHERE id = :id") suspend fun byId(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlists ORDER BY position") suspend fun all(): List<PlaylistEntity>

    /** Active ou désactive une liste (ses chaînes restent en base, simplement cachées). */
    @Query("UPDATE playlists SET enabled = :enabled WHERE id = :id") suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE playlists SET activeGeneration = :generation, lastUpdate = :now, lastError = NULL WHERE id = :id")
    suspend fun activate(id: String, generation: Int, now: Long)

    @Query("UPDATE playlists SET lastError = :error WHERE id = :id") suspend fun setError(id: String, error: String)

    @Query("UPDATE playlists SET activeVodGeneration = :generation WHERE id = :id") suspend fun activateVod(id: String, generation: Int)
}

@Dao
interface ChannelDao {
    @Insert suspend fun insertAll(channels: List<ChannelEntity>)

    /** Chaînes affichées d'une liste (version active), dans l'ordre du fournisseur. */
    @Query(
        """SELECT c.* FROM channels c JOIN playlists p ON p.id = c.playlistId AND c.generation = p.activeGeneration
           WHERE c.playlistId = :playlistId ORDER BY c.position""",
    )
    suspend fun visible(playlistId: String): List<ChannelEntity>

    @Query("DELETE FROM channels WHERE playlistId = :playlistId AND generation <> :keep")
    suspend fun deleteOtherGenerations(playlistId: String, keep: Int)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId AND generation = :generation")
    suspend fun deleteGeneration(playlistId: String, generation: Int)

    @Query("SELECT * FROM channels") suspend fun everything(): List<ChannelEntity>

    /** Identifiants de guide des chaînes affichées qui ont du replay. */
    @Query(
        """SELECT DISTINCT c.tvgId FROM channels c JOIN playlists p ON p.id = c.playlistId AND c.generation = p.activeGeneration
           WHERE c.catchupMode IS NOT NULL AND c.tvgId IS NOT NULL""",
    )
    suspend fun withReplayEpgIds(): List<String>
}
