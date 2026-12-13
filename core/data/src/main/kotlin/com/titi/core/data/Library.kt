package com.titi.core.data

import androidx.room.withTransaction
import java.util.UUID

/**
 * Favoris et groupes personnalisés de la personne. Une chaîne est désignée par sa liste et son nom (voir
 * LibraryEntities) : ces choix survivent aux mises à jour des listes.
 */
class Library(private val db: TitiDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao get() = db.library()

    suspend fun toggleFavorite(channel: ChannelEntity): Boolean {
        val isFavorite = dao.isFavorite(channel.playlistId, channel.name)
        if (isFavorite) dao.removeFavorite(channel.playlistId, channel.name)
        else dao.addFavorite(FavoriteEntity(channel.playlistId, channel.name, clock()))
        return !isFavorite
    }

    suspend fun favorites(): List<ChannelEntity> = dao.favoriteChannels()

    /** Crée un groupe vide à la fin et rend son identifiant. */
    suspend fun createGroup(name: String, playlistIds: List<String> = emptyList()): String {
        val id = UUID.randomUUID().toString()
        dao.upsertGroup(CustomGroupEntity(id, name.trim(), position = dao.groups().size, playlistIds = playlistIds.joinToString(",")))
        return id
    }

    suspend fun renameGroup(id: String, name: String) {
        dao.group(id)?.let { dao.upsertGroup(it.copy(name = name.trim())) }
    }

    /** Choisit les listes dont le groupe montre les chaînes (vide = toutes). */
    suspend fun setGroupPlaylists(id: String, playlistIds: List<String>) {
        dao.group(id)?.let { dao.upsertGroup(it.copy(playlistIds = playlistIds.joinToString(","))) }
    }

    /** Supprime le groupe et son contenu ; les chaînes elles-mêmes restent dans leurs listes. */
    suspend fun deleteGroup(id: String) = db.withTransaction {
        dao.clearGroup(id)
        dao.deleteGroupRow(id)
    }

    /** Copie des chaînes à la fin d'un groupe. Une chaîne déjà dans le groupe garde sa place. */
    suspend fun copyToGroup(groupId: String, channels: List<ChannelEntity>) = db.withTransaction {
        var position = dao.nextMemberPosition(groupId)
        for (c in channels) {
            if (!dao.isMember(groupId, c.playlistId, c.name)) dao.addMember(CustomGroupMemberEntity(groupId, c.playlistId, c.name, position++))
        }
    }

    /** Déplace des chaînes d'un groupe personnalisé vers un autre. */
    suspend fun moveToGroup(fromGroupId: String, toGroupId: String, channels: List<ChannelEntity>) = db.withTransaction {
        copyToGroup(toGroupId, channels)
        for (c in channels) dao.removeMember(fromGroupId, c.playlistId, c.name)
    }

    /** Retire une chaîne d'un groupe personnalisé (elle reste dans sa liste). */
    suspend fun removeFromGroup(groupId: String, channel: ChannelEntity) = dao.removeMember(groupId, channel.playlistId, channel.name)

    suspend fun groups(): List<CustomGroupEntity> = dao.groups()

    /** Chaînes du groupe, limitées aux listes choisies pour lui. */
    suspend fun groupChannels(groupId: String): List<ChannelEntity> {
        val allowed = dao.group(groupId)?.playlistIds?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        return dao.groupChannels(groupId).filter { allowed.isEmpty() || it.playlistId in allowed }
    }
}
