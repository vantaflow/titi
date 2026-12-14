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
    /**
     * Rend le bilan d'import de chaque liste, dans l'ordre du site.
     * `onProgress(nom de la liste, chaînes déjà chargées)` est appelé après chaque lot écrit.
     */
    suspend fun loadAll(device: Device, onProgress: (String, Int) -> Unit = { _, _ -> }): List<Pair<String, ImportResult>> = sync.lists(device).lists.map { list ->
        // Ce que la télé sait déjà de la liste (activée ou non, chaînes et VOD actives) est gardé.
        val known = db.playlists().byId(list.id)
        db.playlists().upsert(
            PlaylistEntity(
                id = list.id,
                name = list.name,
                kind = list.kind.name,
                position = list.position,
                enabled = known?.enabled ?: true,
                sealedSecret = box.seal(secretJson(list).toByteArray()),
                activeGeneration = known?.activeGeneration ?: 0,
                activeVodGeneration = known?.activeVodGeneration ?: 0,
            ),
        )
        list.name to import(list) { written -> onProgress(list.name, written) }
    }

    private suspend fun import(list: RemoteList, progress: suspend (Int) -> Unit): ImportResult = when (list.kind) {
        ListKind.XTREAM -> importXtream(list.id, list.url.trimEnd('/'), Credentials(list.username, list.password), progress)
        ListKind.M3U -> importM3uOrXtream(list, progress)
        ListKind.STALKER -> Importer(db).importStalker(list.id, com.titi.core.parse.StalkerClient(list.url, list.mac, http), clock(), progress)
    }

    /**
     * Films et séries des listes Xtream (ou get.php lues par Xtream), chargés après les chaînes, en arrière-plan.
     * Une liste n'est relue que si c'est dû (VodRefresh : une fois par jour) ; `lastLoaded` et `markLoaded`
     * lisent et notent la date du dernier chargement réussi. Rend une ligne de bilan par liste concernée.
     */
    suspend fun loadVod(lastLoaded: (String) -> Long, markLoaded: (String, Long) -> Unit): List<String> =
        db.playlists().all().filter { it.enabled }.mapNotNull { p ->
            if (!com.titi.core.data.VodRefresh.isDue(lastLoaded(p.id), clock())) return@mapNotNull "${p.name} : films et séries à jour"
            loadVodOf(p, markLoaded)
        }

    private suspend fun loadVodOf(p: com.titi.core.data.PlaylistEntity, markLoaded: (String, Long) -> Unit): String? {
        val secret = JSONObject(String(box.open(p.sealedSecret)))
        val xtream = when (p.kind) {
            "XTREAM" -> secret.optString("url").trimEnd('/') to Credentials(secret.optString("username"), secret.optString("password"))
            "M3U" -> xtreamOf(secret.optString("url"))
            else -> null
        } ?: return null
        val r = Importer(db).importXtreamVod(p.id, XtreamClient(xtream.first, xtream.second, http))
        if (r.error == null) markLoaded(p.id, clock())
        return "${p.name} : ${r.channels} films et séries${r.error?.let { ", erreur" } ?: ""}"
    }

    private suspend fun importXtream(playlistId: String, baseUrl: String, credentials: Credentials, progress: suspend (Int) -> Unit) =
        Importer(db).importXtream(playlistId, XtreamClient(baseUrl, credentials, http), clock(), progress)

    /**
     * Une adresse « …/get.php?username=…&password=… » vient d'un serveur Xtream : beaucoup de fournisseurs refusent
     * le téléchargement de la liste en un bloc mais acceptent l'interface Xtream (player_api.php), plus riche
     * (catégories, replay, VOD). On essaie donc d'abord Xtream, puis le M3U classique si Xtream échoue.
     */
    private suspend fun importM3uOrXtream(list: RemoteList, progress: suspend (Int) -> Unit): ImportResult {
        xtreamOf(list.url)?.let { (base, credentials) ->
            val viaXtream = importXtream(list.id, base, credentials, progress)
            if (viaXtream.error == null) return viaXtream
        }
        return http.newCall(Request.Builder().url(list.url).build()).execute().use { response ->
            if (!response.isSuccessful) return ImportResult(0, 0, "le fournisseur a répondu ${response.code}")
            Importer(db).importM3u(list.id, response.body.source(), credentialsInUrl(list.url), clock(), progress)
        }
    }

    private fun secretJson(l: RemoteList) = JSONObject()
        .put("url", l.url).put("username", l.username).put("password", l.password).put("mac", l.mac).put("epgUrl", l.epgUrl)
        .toString()

    companion object {
        /** Adresse du serveur et identifiants si `url` est une liste get.php de serveur Xtream, sinon null. */
        fun xtreamOf(url: String): Pair<String, Credentials>? {
            val u = url.toHttpUrlOrNull() ?: return null
            val user = u.queryParameter("username").orEmpty()
            val pass = u.queryParameter("password").orEmpty()
            if (!u.encodedPath.endsWith("/get.php") || user.isEmpty() || pass.isEmpty()) return null
            val base = u.newBuilder().encodedPath("/").query(null).build().toString().trimEnd('/')
            return base to Credentials(user, pass)
        }

        /** Une liste M3U de fournisseur Xtream porte ses identifiants dans l'adresse (username=…&password=…). */
        fun credentialsInUrl(url: String): Credentials {
            val u = url.toHttpUrlOrNull() ?: return Credentials("", "")
            return Credentials(u.queryParameter("username").orEmpty(), u.queryParameter("password").orEmpty())
        }
    }
}
