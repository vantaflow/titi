package com.titi.core.data

/** Sorte de catégorie dans la colonne des groupes. */
enum class CatalogKind { ALL, FAVORITES, CUSTOM, PROVIDER }

/**
 * Une catégorie de la colonne des groupes. `key` l'identifie de façon stable ; `name` est le nom d'origine
 * (groupe du fournisseur) ou l'identifiant du groupe personnalisé ; `label` est le nom affiché.
 */
data class CatalogGroup(val key: String, val label: String, val kind: CatalogKind, val playlistId: String?, val name: String, val hidden: Boolean = false)

/**
 * Vue des chaînes telle que la personne l'a organisée, calculée en mémoire à partir des tables (sans base de données,
 * donc testable directement) :
 * - catégories : « Toutes les chaînes », « Favoris » (s'il y en a), groupes personnalisés, puis groupes du fournisseur
 *   (sans les masqués, renommés, dans l'ordre choisi) ;
 * - chaînes d'une catégorie : sans les masquées, avec le nom choisi, dans le tri demandé.
 * Tout est rangé par (liste, nom d'origine) : l'organisation survit aux mises à jour des listes.
 */
class ChannelCatalog(
    private val channels: List<ChannelEntity>,
    channelPrefs: List<ChannelPrefEntity>,
    groupPrefs: List<GroupPrefEntity>,
    stats: List<ChannelStatsEntity>,
    private val favorites: List<ChannelEntity>,
    private val customGroups: List<Pair<CustomGroupEntity, List<ChannelEntity>>>,
    private val sort: ChannelSort,
    /** Tri choisi pour un groupe précis (clé de catégorie → tri), à la place du tri global. */
    private val groupSorts: Map<String, ChannelSort> = emptyMap(),
    /** Nettoyage des noms par liste (préfixes et suffixes à retirer), appliqué quand aucun nom n'a été choisi. */
    private val cleaners: Map<String, (String) -> String> = emptyMap(),
) {
    private val prefs = channelPrefs.associateBy { it.playlistId to it.channelName }
    private val gPrefs = groupPrefs.associateBy { it.playlistId to it.groupName }
    private val stat = stats.associateBy { it.playlistId to it.channelName }
    private val favoriteKeys = favorites.map { it.playlistId to it.name }.toSet()

    fun nameOf(c: ChannelEntity): String = prefs[c.playlistId to c.name]?.customName ?: cleaners[c.playlistId]?.invoke(c.name) ?: c.name
    fun isHidden(c: ChannelEntity): Boolean = prefs[c.playlistId to c.name]?.hidden == true
    fun isFavorite(c: ChannelEntity): Boolean = (c.playlistId to c.name) in favoriteKeys
    fun isGroupHidden(playlistId: String, group: String): Boolean = gPrefs[playlistId to group]?.hidden == true

    fun groups(includeHidden: Boolean = false): List<CatalogGroup> = buildList {
        add(CatalogGroup("all", "Toutes les chaînes", CatalogKind.ALL, null, ""))
        if (favorites.isNotEmpty()) add(CatalogGroup("fav", "Favoris", CatalogKind.FAVORITES, null, ""))
        customGroups.sortedBy { it.first.position }.forEach { (g, _) -> add(CatalogGroup("custom:${g.id}", g.name, CatalogKind.CUSTOM, null, g.id)) }
        channels.map { it.playlistId to it.groupName }.distinct()
            .withIndex()
            .sortedWith(compareBy({ gPrefs[it.value]?.manualPosition ?: Int.MAX_VALUE }, { it.index }))
            .map { it.value }
            .filter { includeHidden || gPrefs[it]?.hidden != true }
            .forEach { (pid, name) ->
                add(CatalogGroup("group:$pid|$name", gPrefs[pid to name]?.customName ?: name, CatalogKind.PROVIDER, pid, name, hidden = gPrefs[pid to name]?.hidden == true))
            }
    }

    fun channelsIn(group: CatalogGroup, includeHidden: Boolean = false): List<ChannelEntity> {
        val list = when (group.kind) {
            CatalogKind.ALL -> channels.filter { gPrefs[it.playlistId to it.groupName]?.hidden != true }
            CatalogKind.FAVORITES -> favorites
            CatalogKind.CUSTOM -> customGroups.firstOrNull { it.first.id == group.name }?.second.orEmpty()
            CatalogKind.PROVIDER -> channels.filter { it.playlistId == group.playlistId && it.groupName == group.name }
        }.filter { includeHidden || !isHidden(it) }
        // Favoris et groupes personnalisés gardent l'ordre où on les a rangés, sauf tri choisi pour eux.
        val chosen = groupSorts[group.key] ?: if (group.kind == CatalogKind.FAVORITES || group.kind == CatalogKind.CUSTOM) return list else sort
        return sorted(list, chosen)
    }

    private fun sorted(list: List<ChannelEntity>, s: ChannelSort): List<ChannelEntity> = when (s) {
        ChannelSort.PLAYLIST -> list.sortedBy { it.position }
        ChannelSort.NAME -> list.sortedBy { nameOf(it).lowercase() }
        ChannelSort.ADDED -> list.sortedByDescending { stat[it.playlistId to it.name]?.firstSeen ?: 0 }
        ChannelSort.MODIFIED -> list.sortedByDescending { stat[it.playlistId to it.name]?.lastChanged ?: 0 }
        ChannelSort.RATING -> list.sortedByDescending { stat[it.playlistId to it.name]?.rating ?: 0.0 }
        ChannelSort.WATCH_TIME -> list.sortedByDescending { stat[it.playlistId to it.name]?.watchMs ?: 0 }
        // Les chaînes sans place choisie viennent après, dans l'ordre de la liste.
        ChannelSort.MANUAL -> list.sortedWith(compareBy({ prefs[it.playlistId to it.name]?.manualPosition ?: Int.MAX_VALUE }, { it.position }))
    }
}
