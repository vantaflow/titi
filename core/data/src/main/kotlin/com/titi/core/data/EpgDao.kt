package com.titi.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface EpgDao {
    @Upsert suspend fun upsertSource(source: EpgSourceEntity)

    @Query("SELECT * FROM epg_sources WHERE id = :id") suspend fun source(id: String): EpgSourceEntity?

    @Insert suspend fun insertPrograms(programs: List<ProgramEntity>)

    @Query("DELETE FROM programs WHERE sourceId = :sourceId") suspend fun clearSource(sourceId: String)

    @Query("DELETE FROM programs WHERE stop < :before") suspend fun deleteEndedBefore(before: Long)

    @Query("DELETE FROM programs") suspend fun clearAll()

    /**
     * Programmes d'une chaîne du guide entre `from` et `to`, pris dans la source la plus prioritaire qui en a.
     * `playlistId` limite aux sources de cette liste.
     */
    @Query(
        """SELECT p.* FROM programs p JOIN epg_sources s ON s.id = p.sourceId
           WHERE p.epgChannelId = :epgChannelId AND s.playlistId = :playlistId AND p.stop > :from AND p.start < :to
             AND s.priority = (SELECT MIN(s2.priority) FROM programs p2 JOIN epg_sources s2 ON s2.id = p2.sourceId
                               WHERE p2.epgChannelId = :epgChannelId AND s2.playlistId = :playlistId)
           ORDER BY p.start""",
    )
    suspend fun programs(playlistId: String, epgChannelId: String, from: Long, to: Long): List<ProgramEntity>

    @Upsert suspend fun setOverride(override: EpgOverrideEntity)

    @Query("SELECT epgChannelId FROM epg_overrides WHERE playlistId = :playlistId AND channelName = :channelName")
    suspend fun overrideFor(playlistId: String, channelName: String): String?
}
