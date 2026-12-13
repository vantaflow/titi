package com.titi.core.data

/** Les tris proposés pour les chaînes d'un groupe. */
enum class ChannelSort { PLAYLIST, NAME, ADDED, MODIFIED, RATING, WATCH_TIME, MANUAL }

/** Une chaîne prête à afficher : la chaîne de la liste et le nom choisi par la personne (ou le nom d'origine). */
data class ShownChannel(val channel: ChannelEntity, val displayName: String)

/**
 * Organisation des chaînes et des groupes par la personne : masquer, renommer, trier, réordonner.
 * Tout est rangé par (liste, nom d'origine) et survit donc aux mises à jour des listes.
 */
class ChannelOrganizer(private val db: TitiDatabase) {
    private val dao get() = db.organize()

    // ---------- Masquer / afficher ----------

    suspend fun setChannelHidden(c: ChannelEntity, hidden: Boolean) =
        dao.upsertChannelPref((dao.channelPref(c.playlistId, c.name) ?: ChannelPrefEntity(c.playlistId, c.name)).copy(hidden = hidden))

    suspend fun setGroupHidden(playlistId: String, group: String, hidden: Boolean) =
        dao.upsertGroupPref((dao.groupPref(playlistId, group) ?: GroupPrefEntity(playlistId, group)).copy(hidden = hidden))

    // ---------- Renommer / restaurer (null = nom d'origine) ----------

    suspend fun renameChannel(c: ChannelEntity, name: String?) =
        dao.upsertChannelPref((dao.channelPref(c.playlistId, c.name) ?: ChannelPrefEntity(c.playlistId, c.name)).copy(customName = name?.trim()?.ifEmpty { null }))

    suspend fun renameGroup(playlistId: String, group: String, name: String?) =
        dao.upsertGroupPref((dao.groupPref(playlistId, group) ?: GroupPrefEntity(playlistId, group)).copy(customName = name?.trim()?.ifEmpty { null }))

    // ---------- Ordre manuel ----------

    /** Enregistre l'ordre choisi à la main pour ces chaînes (la première reçoit la place 0). */
    suspend fun setManualOrder(channels: List<ChannelEntity>) = channels.forEachIndexed { i, c ->
        dao.upsertChannelPref((dao.channelPref(c.playlistId, c.name) ?: ChannelPrefEntity(c.playlistId, c.name)).copy(manualPosition = i))
    }

    suspend fun resetPositions(playlistId: String, group: String) = dao.resetPositions(playlistId, group)

    suspend fun resetWatchTime() = dao.resetWatchTime()

    // ---------- Affichage ----------

    /**
     * Chaînes d'un groupe d'une liste, prêtes à afficher : sans les masquées (sauf `includeHidden`, pour l'écran
     * « Gérer la visibilité »), avec les noms choisis, dans l'ordre demandé.
     */
    suspend fun channelsOf(playlistId: String, group: String, sort: ChannelSort, includeHidden: Boolean = false): List<ShownChannel> {
        val prefs = dao.channelPrefs(playlistId).associateBy { it.channelName }
        val stats = dao.stats(playlistId).associateBy { it.channelName }
        val channels = db.channels().visible(playlistId).filter { it.groupName == group && (includeHidden || prefs[it.name]?.hidden != true) }
        val shown = channels.map { ShownChannel(it, prefs[it.name]?.customName ?: it.name) }
        return when (sort) {
            ChannelSort.PLAYLIST -> shown.sortedBy { it.channel.position }
            ChannelSort.NAME -> shown.sortedBy { it.displayName.lowercase() }
            ChannelSort.ADDED -> shown.sortedByDescending { stats[it.channel.name]?.firstSeen ?: 0 }
            ChannelSort.MODIFIED -> shown.sortedByDescending { stats[it.channel.name]?.lastChanged ?: 0 }
            ChannelSort.RATING -> shown.sortedByDescending { stats[it.channel.name]?.rating ?: 0.0 }
            ChannelSort.WATCH_TIME -> shown.sortedByDescending { stats[it.channel.name]?.watchMs ?: 0 }
            // Les chaînes sans place choisie viennent après, dans l'ordre de la liste.
            ChannelSort.MANUAL -> shown.sortedWith(compareBy({ prefs[it.channel.name]?.manualPosition ?: Int.MAX_VALUE }, { it.channel.position }))
        }
    }

    /** Groupes d'une liste (noms d'origine → noms affichés), sans les masqués sauf `includeHidden`, dans l'ordre choisi. */
    suspend fun groupsOf(playlistId: String, includeHidden: Boolean = false): List<Pair<String, String>> {
        val prefs = dao.groupPrefs(playlistId).associateBy { it.groupName }
        return db.channels().visible(playlistId).map { it.groupName }.distinct()
            .filter { includeHidden || prefs[it]?.hidden != true }
            .withIndex()
            .sortedWith(compareBy({ prefs[it.value]?.manualPosition ?: Int.MAX_VALUE }, { it.index }))
            .map { it.value to (prefs[it.value]?.customName ?: it.value) }
    }
}
