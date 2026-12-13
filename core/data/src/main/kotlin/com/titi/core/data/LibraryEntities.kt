package com.titi.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Les choix de la personne sur ses chaînes (favoris, groupes) désignent une chaîne par sa liste et son nom :
 * les chaînes sont recréées à chaque mise à jour de la liste, mais leur nom reste, et les choix avec.
 */

/** Une chaîne favorite. `addedAt` donne l'ordre de la catégorie Favoris. */
@Entity(tableName = "favorites", primaryKeys = ["playlistId", "channelName"])
data class FavoriteEntity(val playlistId: String, val channelName: String, val addedAt: Long)

/** Un groupe créé par la personne. `playlistIds` : listes dont il peut montrer les chaînes (vide = toutes). */
@Entity(tableName = "custom_groups")
data class CustomGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val position: Int,
    val playlistIds: String = "",
)

/** Une chaîne rangée dans un groupe personnalisé. */
@Entity(tableName = "custom_group_members", primaryKeys = ["groupId", "playlistId", "channelName"])
data class CustomGroupMemberEntity(val groupId: String, val playlistId: String, val channelName: String, val position: Int)
