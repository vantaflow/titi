package com.titi.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * Index plein texte des noms de chaînes, tenu à jour par Room à partir de la table `channels`.
 * unicode61 + remove_diacritics : « tele » trouve « Télé », sans tenir compte des majuscules.
 */
@Fts4(contentEntity = ChannelEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])
@Entity(tableName = "channels_fts")
data class ChannelFts(val name: String)

/** Index plein texte des titres de programmes du guide. */
@Fts4(contentEntity = ProgramEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])
@Entity(tableName = "programs_fts")
data class ProgramFts(val title: String)

/** Une recherche déjà faite (historique des recherches). */
@Entity(tableName = "search_history")
data class SearchHistoryEntity(@PrimaryKey val query: String, val searchedAt: Long)

@Dao
interface SearchDao {
    /** Chaînes affichées dont le nom correspond à `match` (syntaxe FTS). */
    @Query(
        """SELECT c.* FROM channels c
           JOIN channels_fts ON channels_fts.rowid = c.rowId
           JOIN playlists p ON p.id = c.playlistId AND p.enabled = 1 AND c.generation = p.activeGeneration
           WHERE channels_fts MATCH :match ORDER BY c.name LIMIT :limit""",
    )
    suspend fun channels(match: String, limit: Int): List<ChannelEntity>

    /** Programmes dont le titre correspond, terminés après `from`, les plus proches d'abord. */
    @Query(
        """SELECT p.* FROM programs p JOIN programs_fts ON programs_fts.rowid = p.rowId
           WHERE programs_fts MATCH :match AND p.stop > :from ORDER BY p.start LIMIT :limit""",
    )
    suspend fun programs(match: String, from: Long, limit: Int): List<ProgramEntity>

    /** Recherche de secours par comparaison de texte (sans index), si l'index plein texte ne trouve rien. */
    @Query(
        """SELECT c.* FROM channels c JOIN playlists p ON p.id = c.playlistId AND p.enabled = 1 AND c.generation = p.activeGeneration
           WHERE c.name LIKE :pattern ORDER BY c.position LIMIT :limit""",
    )
    suspend fun channelsLike(pattern: String, limit: Int): List<ChannelEntity>

    @Query("SELECT * FROM programs WHERE title LIKE :pattern AND stop > :from ORDER BY start LIMIT :limit")
    suspend fun programsLike(pattern: String, from: Long, limit: Int): List<ProgramEntity>

    @Upsert suspend fun remember(entry: SearchHistoryEntity)

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit") suspend fun history(limit: Int): List<SearchHistoryEntity>
}
