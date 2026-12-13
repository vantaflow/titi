package com.titi.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Une chaîne récente : dernière fois regardée. Une seule ligne par chaîne. */
@Entity(tableName = "recents", primaryKeys = ["playlistId", "channelName"])
data class RecentEntity(val playlistId: String, val channelName: String, val lastWatched: Long)

/** Un passage dans l'historique : chaîne et moment où elle a été regardée. */
@Entity(tableName = "history", indices = [Index("watchedAt")])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val playlistId: String,
    val channelName: String,
    val watchedAt: Long,
)

@Dao
interface HistoryDao {
    @Upsert suspend fun touchRecent(recent: RecentEntity)

    /** Ne garde que les `keep` chaînes récentes les plus récentes. */
    @Query("DELETE FROM recents WHERE rowid NOT IN (SELECT rowid FROM recents ORDER BY lastWatched DESC LIMIT :keep)")
    suspend fun trimRecents(keep: Int)

    @Query("SELECT * FROM recents ORDER BY lastWatched DESC") suspend fun recents(): List<RecentEntity>

    @Upsert suspend fun addHistory(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE watchedAt < :before") suspend fun deleteHistoryBefore(before: Long)

    @Query("DELETE FROM history") suspend fun clearHistory()

    @Query("SELECT * FROM history ORDER BY watchedAt DESC") suspend fun history(): List<HistoryEntity>
}
