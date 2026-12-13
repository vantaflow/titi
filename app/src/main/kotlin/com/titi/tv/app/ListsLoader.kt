package com.titi.tv.app

import com.titi.core.cloud.Device
import com.titi.core.cloud.ListKind
import com.titi.core.cloud.RemoteList
import com.titi.core.cloud.SyncClient
import com.titi.core.data.ImportResult
import com.titi.core.data.Importer
import com.titi.core.data.PlaylistEntity
import com.titi.core.data.TitiDatabase
import com.titi.core.parse.Credentials
import com.titi.core.parse.XtreamClient
import com.titi.tv.cloud.SecretBox
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Récupère les listes saisies sur le site et les importe dans la base.
 * Les identifiants de chaque liste sont gardés chiffrés par `box` (Keystore), jamais en clair dans la base.
 * Appels bloquants : à lancer sur Dispatchers.IO.
 */
class ListsLoader(
    private val sync: SyncClient,
    private val db: TitiDatabase,
    private val box: SecretBox,
    private val http: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Rend le bilan d'import de chaque liste, dans l'ordre du site. */
    suspend fun loadAll(device: Device): List<Pair<String, ImportResult>> = sync.lists(device).lists.map { list ->
        db.playlists().upsert(
            PlaylistEntity(
                id = list.id,
                name = list.name,
                kind = list.kind.name,
                position = list.position,
                sealedSecret = box.seal(secretJson(list).toByteArray()),
                activeGeneration = db.playlists().byId(list.id)?.activeGeneration ?: 0,
            ),
        )
        list.name to import(list)
    }

    private suspend fun import(list: RemoteList): ImportResult = when (list.kind) {
        ListKind.XTREAM -> Importer(db).importXtream(list.id, XtreamClient(list.url.trimEnd('/'), Credentials(list.username, list.password), http), clock())
        ListKind.M3U -> http.newCall(Request.Builder().url(list.url).build()).execute().use { response ->
            if (!response.isSuccessful) return ImportResult(0, 0, "le fournisseur a répondu ${response.code}")
            Importer(db).importM3u(list.id, response.body.source(), credentialsInUrl(list.url), clock())
        }
        ListKind.STALKER -> ImportResult(0, 0, "les portails Stalker arrivent dans une prochaine version")
    }

    private fun secretJson(l: RemoteList) = JSONObject()
        .put("url", l.url).put("username", l.username).put("password", l.password).put("mac", l.mac).put("epgUrl", l.epgUrl)
        .toString()

    companion object {
        /** Une liste M3U de fournisseur Xtream porte ses identifiants dans l'adresse (username=…&password=…). */
        fun credentialsInUrl(url: String): Credentials {
            val u = url.toHttpUrlOrNull() ?: return Credentials("", "")
            return Credentials(u.queryParameter("username").orEmpty(), u.queryParameter("password").orEmpty())
        }
    }
}
