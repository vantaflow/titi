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

/** Un film du catalogue. */
data class XtreamMovie(
    val streamId: String,
    val name: String,
    val categoryId: String?,
    val year: Int?,
    val poster: String?,
    val rating: Double?,
    val extension: String,
    /** Date d'ajout chez le fournisseur (secondes depuis 1970), si donnée. */
    val added: Long?,
)

/** Une série du catalogue. */
data class XtreamSeries(val seriesId: String, val name: String, val categoryId: String?, val cover: String?, val rating: Double?)

/** Fiche d'un film ou d'une série. Champs vides si le fournisseur ne les donne pas. */
data class XtreamDetails(val plot: String?, val cast: String?, val director: String?, val trailerYoutubeId: String?)

data class XtreamEpisode(val id: String, val season: Int, val number: Int, val title: String, val extension: String)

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

    fun liveCategories(): List<XtreamCategory> = categories("get_live_categories")

    /** Appelle `onEach` pour chaque chaîne du direct, au fil de la lecture. */
    fun liveStreams(onEach: (XtreamChannel) -> Unit) = liveStreamSequence().forEach(onEach)

    /** Les chaînes du direct en séquence paresseuse : la réponse est lue au fur et à mesure, puis fermée. */
    fun liveStreamSequence(): Sequence<XtreamChannel> = objects("get_live_streams").map(::toChannel)

    /** Adresse de lecture d'une chaîne, identifiants masqués (à stocker) ; Credentials.unmask la complète. */
    fun liveUrlTemplate(streamId: String, extension: String = "ts") = "$baseUrl/live/{u}/{p}/$streamId.$extension"

    fun movieUrlTemplate(streamId: String, extension: String) = "$baseUrl/movie/{u}/{p}/$streamId.$extension"

    fun episodeUrlTemplate(episodeId: String, extension: String) = "$baseUrl/series/{u}/{p}/$episodeId.$extension"

    // ---------- Vidéo à la demande ----------

    fun vodCategories(): List<XtreamCategory> = categories("get_vod_categories")

    fun seriesCategories(): List<XtreamCategory> = categories("get_series_categories")

    fun movieSequence(): Sequence<XtreamMovie> = objects("get_vod_streams").map { o ->
        XtreamMovie(
            streamId = o.text("stream_id").orEmpty(),
            name = o.text("name").orEmpty(),
            categoryId = o.text("category_id"),
            year = o.text("year")?.take(4)?.toIntOrNull(),
            poster = o.text("stream_icon")?.takeIf { it.isNotBlank() },
            rating = o.text("rating")?.toDoubleOrNull(),
            extension = o.text("container_extension") ?: "mp4",
            added = o.text("added")?.toLongOrNull(),
        )
    }

    fun seriesSequence(): Sequence<XtreamSeries> = objects("get_series").map { o ->
        XtreamSeries(o.text("series_id").orEmpty(), o.text("name").orEmpty(), o.text("category_id"), o.text("cover")?.takeIf { it.isNotBlank() }, o.text("rating")?.toDoubleOrNull())
    }

    /** Fiche d'un film (résumé, acteurs, réalisateur, bande-annonce). */
    fun movieDetails(streamId: String): XtreamDetails = details(getJson("&action=get_vod_info&vod_id=$streamId") as? JsonObject)

    /** Fiche d'une série et ses épisodes, rangés par saison. */
    fun seriesDetails(seriesId: String): Pair<XtreamDetails, List<XtreamEpisode>> {
        val root = getJson("&action=get_series_info&series_id=$seriesId") as? JsonObject
        val episodes = (root?.get("episodes") as? JsonObject).orEmpty().flatMap { (season, list) ->
            (list as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                XtreamEpisode(
                    id = o.text("id") ?: return@mapNotNull null,
                    season = o.text("season")?.toIntOrNull() ?: season.toIntOrNull() ?: 0,
                    number = o.text("episode_num")?.toIntOrNull() ?: 0,
                    title = o.text("title").orEmpty(),
                    extension = o.text("container_extension") ?: "mp4",
                )
            }
        }.sortedWith(compareBy({ it.season }, { it.number }))
        return details(root) to episodes
    }

    private fun details(root: JsonObject?): XtreamDetails {
        val info = root?.get("info") as? JsonObject
        return XtreamDetails(
            plot = info.text("plot")?.takeIf { it.isNotBlank() },
            cast = info.text("cast")?.takeIf { it.isNotBlank() },
            director = info.text("director")?.takeIf { it.isNotBlank() },
            trailerYoutubeId = info.text("youtube_trailer")?.takeIf { it.isNotBlank() },
        )
    }

    private fun categories(action: String): List<XtreamCategory> =
        (getJson("&action=$action") as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            XtreamCategory(o.text("category_id") ?: return@mapNotNull null, o.text("category_name").orEmpty())
        }

    /** Les objets d'une réponse en tableau, lus au fur et à mesure. */
    private fun objects(action: String): Sequence<JsonObject> = sequence {
        open("&action=$action").use { response ->
            if (!response.isSuccessful) throw XtreamException("le fournisseur a répondu ${response.code}")
            for (e in json.decodeToSequence<JsonElement>(response.body.byteStream())) if (e is JsonObject) yield(e)
        }
    }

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
