package com.titi.core.data

/** Règles autour des sources de guide d'une liste. */
class EpgSources(private val db: TitiDatabase) {

    /**
     * Une liste Xtream fournit son propre guide (xmltv.php) : il est ajouté automatiquement comme source, derrière
     * celles saisies à la main (priorité XTREAM_PRIORITY). Appeler à chaque import d'une liste Xtream.
     */
    suspend fun ensureXtreamSource(playlistId: String, baseUrl: String) {
        val id = xtreamSourceId(playlistId)
        val existing = db.epg().source(id)
        val url = "$baseUrl/xmltv.php?username={u}&password={p}"
        if (existing == null || existing.urlTemplate != url) {
            db.epg().upsertSource((existing ?: EpgSourceEntity(id = id, playlistId = playlistId, priority = XTREAM_PRIORITY)).copy(urlTemplate = url))
        }
    }

    companion object {
        /** Les sources saisies à la main ont une priorité de 0 à 99 ; celle du fournisseur Xtream passe après. */
        const val XTREAM_PRIORITY = 100

        fun xtreamSourceId(playlistId: String) = "xtream-$playlistId"

        /** Vrai si le guide doit être remis à jour : jamais chargé, ou dernière mise à jour plus vieille que l'intervalle. */
        fun isDue(lastUpdate: Long, intervalHours: Int, now: Long): Boolean =
            lastUpdate == 0L || now - lastUpdate >= intervalHours * 3_600_000L
    }
}
