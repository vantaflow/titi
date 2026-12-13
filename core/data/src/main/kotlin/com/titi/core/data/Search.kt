package com.titi.core.data

/** Options de la recherche (réglages de la personne). */
data class SearchOptions(
    val favoritesFirst: Boolean = true,
    /** Faux : un programme déjà terminé n'apparaît que si sa chaîne a du replay. */
    val showPastWithoutReplay: Boolean = false,
    val keepHistory: Boolean = true,
)

/** Résultat d'une recherche : chaînes et programmes. */
data class SearchResults(val channels: List<ChannelEntity>, val programs: List<ProgramEntity>)

/** Recherche dans les chaînes et le guide, sans tenir compte des accents ni des majuscules. */
class Search(private val db: TitiDatabase) {

    suspend fun search(text: String, options: SearchOptions, now: Long, limit: Int = 100): SearchResults {
        val match = toMatch(text) ?: return SearchResults(emptyList(), emptyList())
        if (options.keepHistory) db.search().remember(SearchHistoryEntity(text.trim(), now))

        val pattern = "%" + text.trim().replace(Regex("\\s+"), "%") + "%"
        // Si l'index plein texte ne trouve rien (index incomplet sur certains appareils), on compare le texte.
        var channels = db.search().channels(match, limit).ifEmpty { db.search().channelsLike(pattern, limit) }
        if (options.favoritesFirst) {
            val favorites = db.library().favoriteChannels().map { it.playlistId to it.name }.toSet()
            channels = channels.sortedByDescending { (it.playlistId to it.name) in favorites } // tri stable : l'ordre alphabétique reste
        }

        // Programmes des 7 derniers jours au plus ; les passés seulement si leur chaîne a du replay (sauf option).
        val withReplay = db.channels().withReplayEpgIds().toSet()
        val from = now - 7 * 86_400_000L
        val programs = db.search().programs(match, from = from, limit = limit).ifEmpty { db.search().programsLike(pattern, from, limit) }
            .filter { it.stop > now || options.showPastWithoutReplay || it.epgChannelId in withReplay }
        return SearchResults(channels, programs)
    }

    suspend fun history(limit: Int = 20): List<String> = db.search().history(limit).map { it.query }

    companion object {
        /**
         * Texte tapé → requête FTS : chaque mot devient un début de mot (« fran 2 » → « fran* 2* »).
         * Les signes qui ont un sens pour FTS (guillemets, *, -, …) sont retirés. Rend null si rien ne reste.
         */
        fun toMatch(text: String): String? {
            val words = text.split(Regex("\\s+")).map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }.filter { it.isNotEmpty() }
            return words.takeIf { it.isNotEmpty() }?.joinToString(" ") { "$it*" }
        }
    }
}
