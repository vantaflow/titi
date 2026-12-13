package com.titi.tv.app

import android.content.SharedPreferences
import com.titi.core.data.ChannelCatalog
import com.titi.core.data.ChannelEntity
import com.titi.core.data.ChannelSort
import com.titi.core.data.Library
import com.titi.core.data.TitiDatabase

/**
 * Charge depuis la base ce qu'il faut pour le catalogue des chaînes (préférences, statistiques, favoris, groupes
 * personnalisés) et les tris choisis (préférences « titi-sorts » : « * » = tri général, clé de catégorie = son tri).
 * À appeler hors du fil principal.
 */
object CatalogLoader {
    suspend fun load(db: TitiDatabase, channels: List<ChannelEntity>, sorts: SharedPreferences): ChannelCatalog {
        val playlists = channels.map { it.playlistId }.distinct()
        val organize = db.organize()
        val library = Library(db)
        val byKey = channels.associateBy { it.playlistId to it.name }
        // Favoris et membres des groupes : on garde les objets de la liste affichée (mêmes chaînes, mêmes identifiants).
        val favorites = library.favorites().mapNotNull { byKey[it.playlistId to it.name] }
        val custom = library.groups().map { g -> g to library.groupChannels(g.id).mapNotNull { byKey[it.playlistId to it.name] } }
        val global = sortOf(sorts.getString("*", null)) ?: ChannelSort.PLAYLIST
        val perGroup = sorts.all.filterKeys { it != "*" && !it.startsWith("names.") && !it.startsWith("watch.") }.mapNotNull { (k, v) -> sortOf(v as? String)?.let { k to it } }.toMap()
        return ChannelCatalog(
            channels = channels,
            channelPrefs = playlists.flatMap { organize.channelPrefs(it) },
            groupPrefs = playlists.flatMap { organize.groupPrefs(it) },
            stats = playlists.flatMap { organize.stats(it) },
            favorites = favorites,
            customGroups = custom,
            sort = global,
            groupSorts = perGroup,
            cleaners = playlists.associateWith { id -> com.titi.core.data.NameCleaner(sorts.getString("names.$id.prefixes", "").orEmpty(), sorts.getString("names.$id.suffixes", "").orEmpty()) },
        )
    }

    fun sortOf(name: String?): ChannelSort? = ChannelSort.entries.firstOrNull { it.name == name }
}
