package com.titi.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Film ou série d'une liste. `generation` : version de la VOD de la liste (voir PlaylistEntity.activeVodGeneration). */
@Entity(tableName = "vod", indices = [Index("playlistId", "generation", "kind", "category")])
data class VodEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val playlistId: String,
    val generation: Int,
    /** MOVIE ou SERIES. */
    val kind: String,
    /** Identifiant chez le fournisseur (stream_id d'un film, series_id d'une série). */
    val itemId: String,
    val name: String,
    val category: String,
    val year: Int?,
    val poster: String?,
    val rating: Double?,
    /** Adresse de lecture d'un film ({u}/{p}) ; vide pour une série (ses épisodes sont lus dans sa fiche). */
    val urlTemplate: String,
    /** Date d'ajout chez le fournisseur, millisecondes (tri « par date d'ajout »). */
    val addedAt: Long?,
)

/** Où la lecture d'un film ou d'un épisode s'est arrêtée. `itemKey` : identifiant du film ou de l'épisode. */
@Entity(tableName = "playback_positions", primaryKeys = ["playlistId", "itemKey"])
data class PlaybackPositionEntity(val playlistId: String, val itemKey: String, val positionMs: Long, val durationMs: Long, val updatedAt: Long)

/** « Ma liste » : film, série ou programme TV mis de côté pour plus tard. */
@Entity(tableName = "my_list", primaryKeys = ["kind", "playlistId", "itemKey"])
data class MyListEntity(
    /** MOVIE, SERIES ou PROGRAM. */
    val kind: String,
    val playlistId: String,
    val itemKey: String,
    val title: String,
    val addedAt: Long,
)

@Dao
interface VodDao {
    @Insert suspend fun insertAll(items: List<VodEntity>)

    /** Films ou séries affichés d'une liste (version active), dans une catégorie ou toutes (catégorie null). */
    @Query(
        """SELECT v.* FROM vod v JOIN playlists p ON p.id = v.playlistId AND v.generation = p.activeVodGeneration
           WHERE v.playlistId = :playlistId AND v.kind = :kind AND (:category IS NULL OR v.category = :category)
           ORDER BY v.name""",
    )
    suspend fun items(playlistId: String, kind: String, category: String? = null): List<VodEntity>

    /** Catégories des films ou des séries d'une liste, dans l'ordre du fournisseur. */
    @Query(
        """SELECT v.category FROM vod v JOIN playlists p ON p.id = v.playlistId AND v.generation = p.activeVodGeneration
           WHERE v.playlistId = :playlistId AND v.kind = :kind GROUP BY v.category ORDER BY MIN(v.rowId)""",
    )
    suspend fun categories(playlistId: String, kind: String): List<String>

    /** Une page des titres d'une catégorie (les catalogues comptent des centaines de milliers de titres). */
    @Query(
        """SELECT v.* FROM vod v JOIN playlists p ON p.id = v.playlistId AND v.generation = p.activeVodGeneration
           WHERE v.playlistId = :playlistId AND v.kind = :kind AND v.category = :category
           ORDER BY v.rowId LIMIT :limit OFFSET :offset""",
    )
    suspend fun page(playlistId: String, kind: String, category: String, limit: Int, offset: Int): List<VodEntity>

    @Query("DELETE FROM vod WHERE playlistId = :playlistId AND generation <> :keep") suspend fun deleteOtherGenerations(playlistId: String, keep: Int)

    @Query("DELETE FROM vod WHERE playlistId = :playlistId AND generation = :generation") suspend fun deleteGeneration(playlistId: String, generation: Int)

    @Upsert suspend fun savePosition(position: PlaybackPositionEntity)

    @Query("SELECT * FROM playback_positions WHERE playlistId = :playlistId AND itemKey = :itemKey")
    suspend fun position(playlistId: String, itemKey: String): PlaybackPositionEntity?

    @Upsert suspend fun addToMyList(item: MyListEntity)

    @Query("DELETE FROM my_list WHERE kind = :kind AND playlistId = :playlistId AND itemKey = :itemKey")
    suspend fun removeFromMyList(kind: String, playlistId: String, itemKey: String)

    @Query("SELECT * FROM my_list WHERE kind = :kind ORDER BY addedAt DESC") suspend fun myList(kind: String): List<MyListEntity>

    /** Les films ou séries de « Ma liste » qui existent dans la VOD active de leur liste, dans l'ordre d'ajout. */
    @Query(
        """SELECT v.* FROM my_list m JOIN vod v ON v.playlistId = m.playlistId AND v.itemId = m.itemKey AND v.kind = m.kind
           JOIN playlists p ON p.id = v.playlistId AND v.generation = p.activeVodGeneration
           WHERE m.kind = :kind ORDER BY m.addedAt DESC""",
    )
    suspend fun myListItems(kind: String): List<VodEntity>
}
