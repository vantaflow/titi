package com.titi.core.parse

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeToSequence
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** État du compte Xtream. */
data class XtreamAccount(val authorized: Boolean, val maxConnections: Int)

data class XtreamCategory(val id: String, val name: String)

/** Une chaîne du direct. `archiveDays` > 0 : le fournisseur garde le replay ce nombre de jours. */
data class XtreamChannel(
    val streamId: String,
    val name: String,
    val number: Int?,
    val logo: String?,
    val epgId: String?,
    val categoryId: String?,
    val archiveDays: Int,
)

/**
 * Client de l'API Xtream Codes (player_api.php). Appels bloquants, à lancer hors du fil principal.
 * Les fournisseurs envoient les nombres tantôt en texte (« "7" »), tantôt en nombre (7) : tout est lu comme texte,
 * puis converti. Les listes de chaînes sont lues élément par élément, sans tout garder en mémoire.
 */
class XtreamClient(private val baseUrl: String, private val credentials: Credentials, private val http: OkHttpClient) {

    fun account(): XtreamAccount {
        val info = getJson("")?.jsonObject?.get("user_info") as? JsonObject
        return XtreamAccount(
            authorized = info.text("auth") == "1",
            maxConnections = info.text("max_connections")?.toIntOrNull() ?: 1,
        )
    }

    fun liveCategories(): List<XtreamCategory> =
        (getJson("&action=get_live_categories") as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            XtreamCategory(o.text("category_id") ?: return@mapNotNull null, o.text("category_name").orEmpty())
        }

    /** Appelle `onEach` pour chaque chaîne du direct, au fil de la lecture. */
    fun liveStreams(onEach: (XtreamChannel) -> Unit) = liveStreamSequence().forEach(onEach)

    /** Les chaînes du direct en séquence paresseuse : la réponse est lue au fur et à mesure, puis fermée. */
    fun liveStreamSequence(): Sequence<XtreamChannel> = sequence {
        open("&action=get_live_streams").use { response ->
            if (!response.isSuccessful) throw XtreamException("le fournisseur a répondu ${response.code}")
            for (e in json.decodeToSequence<JsonElement>(response.body.byteStream())) {
                if (e is JsonObject) yield(toChannel(e))
            }
        }
    }

    /** Adresse de lecture d'une chaîne, identifiants masqués (à stocker) ; Credentials.unmask la complète. */
    fun liveUrlTemplate(streamId: String, extension: String = "ts") = "$baseUrl/live/{u}/{p}/$streamId.$extension"

    private fun apiUrl(params: String) =
        "$baseUrl/player_api.php?username=${credentials.username}&password=${credentials.password}$params"

    private fun open(params: String) = try {
        http.newCall(Request.Builder().url(apiUrl(params)).build()).execute()
    } catch (e: IOException) {
        throw XtreamException("fournisseur injoignable")
    }

    private fun getJson(params: String): JsonElement? = open(params).use { r ->
        if (!r.isSuccessful) return null
        runCatching { json.parseToJsonElement(r.body.string()) }.getOrNull()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Lit une chaîne seule (utile aux tests). */
        fun parseChannel(text: String): XtreamChannel = toChannel(json.parseToJsonElement(text).jsonObject)

        private fun toChannel(o: JsonObject) = XtreamChannel(
            streamId = o.text("stream_id").orEmpty(),
            name = o.text("name").orEmpty(),
            number = o.text("num")?.toIntOrNull(),
            logo = o.text("stream_icon")?.takeIf { it.isNotBlank() },
            epgId = o.text("epg_channel_id")?.takeIf { it.isNotBlank() },
            categoryId = o.text("category_id"),
            archiveDays = if (o.text("tv_archive") == "1") o.text("tv_archive_duration")?.toIntOrNull() ?: 0 else 0,
        )

        /** Valeur d'un champ sous forme de texte, qu'elle soit envoyée en texte ou en nombre ; null si absente. */
        private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.content?.takeIf { it != "null" }
    }
}

class XtreamException(message: String) : IOException(message)
