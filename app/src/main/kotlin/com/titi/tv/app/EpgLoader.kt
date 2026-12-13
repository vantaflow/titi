package com.titi.tv.app

import com.titi.core.data.EpgImporter
import com.titi.core.data.EpgSources
import com.titi.core.data.PlaylistEntity
import com.titi.core.data.TitiDatabase
import com.titi.core.model.Redact
import com.titi.tv.cloud.SecretBox
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Charge le guide des programmes des listes, en arrière-plan, une fois le lecteur ouvert.
 * Pour une liste Xtream (ou une liste get.php lue par Xtream), le guide vient du fournisseur (xmltv.php).
 * Le guide n'est rechargé que s'il est plus vieux que `intervalHours`. Appels bloquants : Dispatchers.IO.
 */
class EpgLoader(
    private val db: TitiDatabase,
    private val box: SecretBox,
    private val http: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Rend une ligne de bilan par liste (« 120 000 programmes » ou l'erreur, sans adresse). */
    suspend fun loadAll(intervalHours: Int = 12): List<String> = db.playlists().all().filter { it.enabled }.map { playlist ->
        runCatching { load(playlist, intervalHours) }.getOrElse { "${playlist.name} : ${Redact.urls(it.message ?: "erreur")}" }
    }

    private suspend fun load(playlist: PlaylistEntity, intervalHours: Int): String {
        val secret = JSONObject(String(box.open(playlist.sealedSecret)))
        val xtream = when (playlist.kind) {
            "XTREAM" -> secret.optString("url").trimEnd('/') to com.titi.core.parse.Credentials(secret.optString("username"), secret.optString("password"))
            "M3U" -> ListsLoader.xtreamOf(secret.optString("url"))
            else -> null
        } ?: return "${playlist.name} : pas de guide fourni"
        val (base, credentials) = xtream
        EpgSources(db).ensureXtreamSource(playlist.id, base)
        val sourceId = EpgSources.xtreamSourceId(playlist.id)
        val source = db.epg().source(sourceId)!!
        if (!EpgSources.isDue(source.lastUpdate, intervalHours, clock())) return "${playlist.name} : guide à jour"
        val url = credentials.unmask(source.urlTemplate)
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return "${playlist.name} : guide indisponible (${response.code})"
            val count = EpgImporter(db).import(sourceId, response.body.byteStream(), clock())
            return "${playlist.name} : $count programmes"
        }
    }
}
