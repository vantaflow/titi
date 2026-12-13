package com.titi.core.parse

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Une chaîne d'un portail Stalker : `cmd` sert à demander le lien de lecture (create_link). */
data class StalkerChannel(val id: String, val name: String, val number: Int?, val genre: String?, val logo: String?, val cmd: String, val archiveDays: Int)

/**
 * Client d'un portail Stalker (Ministra / MAG) : la box se présente avec sa MAC, reçoit un jeton (handshake),
 * puis lit les genres et les chaînes ; le lien d'une chaîne se demande au moment de la lire (create_link), car il
 * est souvent temporaire. Appels bloquants (Dispatchers.IO).
 */
class StalkerClient(portalUrl: String, private val mac: String, private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val api: String = apiUrl(portalUrl)
    private var token: String? = null

    fun channels(): List<StalkerChannel> {
        val genres = (call("itv", "get_genres") as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .associate { str(it, "id").orEmpty() to str(it, "title").orEmpty() }
        val data = (call("itv", "get_all_channels") as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
        return data.mapNotNull { it as? JsonObject }.map { o ->
            val archive = str(o, "tv_archive") == "1"
            StalkerChannel(
                id = str(o, "id").orEmpty(),
                name = str(o, "name").orEmpty(),
                number = str(o, "number")?.toIntOrNull(),
                genre = genres[str(o, "tv_genre_id")],
                logo = str(o, "logo")?.takeIf { it.isNotBlank() },
                cmd = str(o, "cmd").orEmpty(),
                // La durée d'archive est donnée en heures.
                archiveDays = if (archive) ((str(o, "tv_archive_duration")?.toIntOrNull() ?: 24) + 23) / 24 else 0,
            )
        }
    }

    /** Lien de lecture d'une chaîne (« ffmpeg http://… » → « http://… »). */
    fun createLink(cmd: String): String {
        val js = call("itv", "create_link", "cmd" to cmd, "forced_storage" to "0", "disable_ad" to "0") as? JsonObject
        val link = js?.let { str(it, "cmd") } ?: error("le portail n'a pas donné de lien")
        return link.substringAfter(' ', link).trim()
    }

    private fun handshake() {
        val js = request("stb", "handshake", "token" to "") as? JsonObject
        token = js?.let { str(it, "token") } ?: error("le portail a refusé la MAC")
        request("stb", "get_profile")
    }

    /**
     * Appel authentifié. Le client est partagé (lecteur, multi-vue, enregistrements) : un seul appel à la fois.
     * Un jeton expiré (réponse vide ou refusée) est redemandé une fois avant d'abandonner.
     */
    @Synchronized
    private fun call(type: String, action: String, vararg params: Pair<String, String>): JsonElement? {
        if (token == null) handshake()
        val first = runCatching { request(type, action, *params) }.getOrNull()
        if (first != null) return first
        token = null
        handshake()
        return request(type, action, *params)
    }

    private fun request(type: String, action: String, vararg params: Pair<String, String>): JsonElement? {
        val url = api.toHttpUrl().newBuilder()
            .addQueryParameter("type", type).addQueryParameter("action", action)
            .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
            .addQueryParameter("JsHttpRequest", "1-xml")
            .build()
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3")
            .header("Cookie", "mac=$mac; stb_lang=fr; timezone=Europe/Paris")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "le portail a répondu ${r.code}" }
            return runCatching { json.parseToJsonElement(r.body.string()).jsonObject["js"] }.getOrNull()
        }
    }

    private fun str(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.content

    companion object {
        /** Adresse de l'interface du portail : …/stalker_portal/server/load.php, sinon …/portal.php à la racine. */
        fun apiUrl(portalUrl: String): String {
            val u = portalUrl.toHttpUrl()
            val path = u.encodedPath
            return if (path.contains("/stalker_portal")) u.newBuilder().encodedPath(path.substringBefore("/stalker_portal") + "/stalker_portal/server/load.php").query(null).build().toString()
            else u.newBuilder().encodedPath("/portal.php").query(null).build().toString()
        }
    }
}
