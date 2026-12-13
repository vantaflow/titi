package com.titi.core.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface LibraryDao {
    // ---------- Favoris ----------

    @Upsert suspend fun addFavorite(favorite: FavoriteEntity)

    // Sauvegarde et restauration : toutes les lignes, telles quelles.
    @Query("SELECT * FROM favorites") suspend fun allFavorites(): List<FavoriteEntity>
    @Query("SELECT * FROM custom_group_members") suspend fun allMembers(): List<CustomGroupMemberEntity>

    @Query("DELETE FROM favorites WHERE playlistId = :playlistId AND channelName = :channelName")
    suspend fun removeFavorite(playlistId: String, channelName: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE playlistId = :playlistId AND channelName = :channelName)")
    suspend fun isFavorite(playlistId: String, channelName: String): Boolean

    /** Chaînes favorites encore présentes dans leur liste (version affichée), dans l'ordre où elles ont été ajoutées. */
    @Query(
        """SELECT c.* FROM favorites f
           JOIN playlists p ON p.id = f.playlistId AND p.enabled = 1
           JOIN channels c ON c.playlistId = f.playlistId AND c.name = f.channelName AND c.generation = p.activeGeneration
           ORDER BY f.addedAt""",
    )
    suspend fun favoriteChannels(): List<ChannelEntity>

    // ---------- Groupes personnalisés ----------

    @Upsert suspend fun upsertGroup(group: CustomGroupEntity)

    @Query("SELECT * FROM custom_groups ORDER BY position") suspend fun groups(): List<CustomGroupEntity>

    @Query("SELECT * FROM custom_groups WHERE id = :id") suspend fun group(id: String): CustomGroupEntity?

    @Query("DELETE FROM custom_groups WHERE id = :id") suspend fun deleteGroupRow(id: String)

    @Query("DELETE FROM custom_group_members WHERE groupId = :groupId") suspend fun clearGroup(groupId: String)

    @Upsert suspend fun addMember(member: CustomGroupMemberEntity)

    @Query("DELETE FROM custom_group_members WHERE groupId = :groupId AND playlistId = :playlistId AND channelName = :channelName")
    suspend fun removeMember(groupId: String, playlistId: String, channelName: String)

    @Query("SELECT EXISTS(SELECT 1 FROM custom_group_members WHERE groupId = :groupId AND playlistId = :playlistId AND channelName = :channelName)")
    suspend fun isMember(groupId: String, playlistId: String, channelName: String): Boolean

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM custom_group_members WHERE groupId = :groupId")
    suspend fun nextMemberPosition(groupId: String): Int

    /** Chaînes d'un groupe personnalisé, encore présentes dans leur liste, dans l'ordre du groupe. */
    @Query(
        """SELECT c.* FROM custom_group_members m
           JOIN playlists p ON p.id = m.playlistId AND p.enabled = 1
           JOIN channels c ON c.playlistId = m.playlistId AND c.name = m.channelName AND c.generation = p.activeGeneration
           WHERE m.groupId = :groupId ORDER BY m.position""",
    )
    suspend fun groupChannels(groupId: String): List<ChannelEntity>
}
