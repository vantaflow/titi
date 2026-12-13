package com.titi.core.testing

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.io.Closeable
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Faux fournisseur IPTV sur un serveur HTTP local. Il imite les réponses des vrais fournisseurs :
 * - M3U : /get.php?username=…&password=…&type=m3u_plus
 * - Xtream : /player_api.php (connexion et actions), /xmltv.php, /live/…, /timeshift/…, /movie/…, /series/…
 * - Stalker : /stalker_portal/server/load.php (poignée de main, profil, chaînes, liens, archive, VOD)
 * Identifiants acceptés : `username` / `password`, et la MAC `mac` pour Stalker.
 */
class FakeProvider(
    private val catalog: FakeCatalog,
    private val username: String = "user",
    private val password: String = "pass",
    val mac: String = "00:1A:79:00:00:01",
    /** Jours de guide générés à partir d'aujourd'hui (UTC). */
    private val guideDays: Int = 1,
) : Closeable {
    private val server = MockWebServer()
    private val stalkerToken = "jeton-stalker-de-test"

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = route(request)
        }
        server.start()
    }

    /** Adresse complète d'un chemin du faux fournisseur (ex. « /get.php?… »). */
    fun url(path: String): String = server.url(path).toString()

    override fun close() = server.close()

    private fun route(r: RecordedRequest): MockResponse {
        val url = r.url
        val path = url.encodedPath
        val q = { name: String -> url.queryParameter(name) }
        val credsOk = q("username") == username && q("password") == password
        return when {
            path == "/get.php" -> if (credsOk) text(m3u()) else status(401)
            path == "/player_api.php" -> json(if (credsOk) xtream(q("action"), q("series_id"), q("vod_id")) else """{"user_info":{"auth":0}}""")
            path == "/xmltv.php" -> if (credsOk) text(xmltv(), "application/xml") else status(401)
            path.startsWith("/stalker_portal/") -> stalker(r)
            STREAM_PATH.matches(path) -> stream(path)
            else -> status(404)
        }
    }

    // ---------- M3U ----------

    private fun m3u(): String = buildString {
        appendLine("#EXTM3U")
        for (c in catalog.channels) {
            val catchup = if (c.catchupDays > 0) " catchup=\"xc\" catchup-days=\"${c.catchupDays}\"" else ""
            appendLine("#EXTINF:-1 tvg-id=\"${c.tvgId}\" tvg-name=\"${c.name}\" tvg-logo=\"${c.logo}\" group-title=\"${c.group}\"$catchup,${c.name}")
            appendLine(url("/live/$username/$password/${c.id}.ts"))
        }
    }

    // ---------- Xtream ----------

    private fun vodInfo(id: String?): String {
        val m = catalog.movies.firstOrNull { it.id.toString() == id } ?: return "[]"
        return """{"info":{"name":"${m.name}","plot":"Résumé du ${m.name}.","cast":"Acteur Un, Actrice Deux","director":"Réalisatrice","youtube_trailer":"abc123","releasedate":"${m.year}-01-01","rating":"7.5"},""" +
            """"movie_data":{"stream_id":${m.id},"name":"${m.name}","container_extension":"mp4"}}"""
    }

    private fun xtream(action: String?, seriesId: String?, vodId: String? = null): String = when (action) {
        null -> """{"user_info":{"auth":1,"status":"Active","max_connections":"2","username":"$username"},"server_info":{"timezone":"UTC"}}"""
        "get_live_categories" -> categories(catalog.groupNames)
        "get_live_streams" -> catalog.channels.joinToString(",", "[", "]") { c ->
            """{"num":${c.id},"name":"${c.name}","stream_id":${c.id},"stream_icon":"${c.logo}","epg_channel_id":"${c.tvgId}",""" +
                """"category_id":"${catalog.groupNames.indexOf(c.group) + 1}","tv_archive":${if (c.catchupDays > 0) 1 else 0},"tv_archive_duration":${c.catchupDays}}"""
        }
        "get_vod_categories" -> categories(catalog.movies.map { it.category }.distinct())
        "get_vod_streams" -> catalog.movies.joinToString(",", "[", "]") { m ->
            """{"name":"${m.name}","stream_id":${m.id},"year":"${m.year}","container_extension":"mp4","category_id":"${movieCategoryId(m.category)}","stream_icon":"https://affiches.fake/${m.id}.jpg","rating":"7.5","added":"1797000000"}"""
        }
        "get_series_categories" -> categories(catalog.series.map { it.category }.distinct())
        "get_series" -> catalog.series.joinToString(",", "[", "]") { s -> """{"name":"${s.name}","series_id":${s.id},"category_id":"${seriesCategoryId(s.category)}","cover":"https://affiches.fake/s${s.id}.jpg","rating":"8"}""" }
        "get_series_info" -> seriesInfo(seriesId?.toIntOrNull())
        "get_vod_info" -> vodInfo(vodId)
        else -> "[]"
    }

    /** Numéro de catégorie d'un film ou d'une série : sa place dans la liste des catégories, à partir de 1. */
    private fun movieCategoryId(category: String) = catalog.movies.map { it.category }.distinct().indexOf(category) + 1

    private fun seriesCategoryId(category: String) = catalog.series.map { it.category }.distinct().indexOf(category) + 1

    private fun categories(names: List<String>) =
        names.mapIndexed { i, n -> """{"category_id":"${i + 1}","category_name":"$n","parent_id":0}""" }.joinToString(",", "[", "]")

    private fun seriesInfo(id: Int?): String {
        val s = catalog.series.firstOrNull { it.id == id } ?: return "[]"
        val seasons = (1..s.seasons).joinToString(",") { season ->
            "\"$season\":" + (1..s.episodesPerSeason).joinToString(",", "[", "]") { e ->
                """{"id":"${s.id * 1000 + season * 100 + e}","episode_num":$e,"title":"Épisode $e","container_extension":"mp4","season":$season}"""
            }
        }
        return """{"info":{"name":"${s.name}","plot":"Résumé de ${s.name}.","cast":"Acteur Un","director":"Réalisateur"},"episodes":{$seasons}}"""
    }

    /** Guide XMLTV : un programme d'une heure par chaîne et par heure, sur `guideDays` jours. */
    private fun xmltv(): String = buildString {
        val fmt = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")
        val start = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC)
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<tv>\n")
        catalog.channels.forEach { append("<channel id=\"${it.tvgId}\"><display-name>${it.name}</display-name></channel>\n") }
        for (c in catalog.channels) for (h in 0 until guideDays * 24) {
            val from = start.plusHours(h.toLong())
            append("<programme start=\"${fmt.format(from)}\" stop=\"${fmt.format(from.plusHours(1))}\" channel=\"${c.tvgId}\">")
            append("<title>Programme $h de ${c.name}</title><desc>Description du programme $h.</desc></programme>\n")
        }
        append("</tv>\n")
    }

    // ---------- Stalker ----------

    private fun stalker(r: RecordedRequest): MockResponse {
        val q = { name: String -> r.url.queryParameter(name) }
        if (r.headers["Cookie"]?.contains("mac=$mac") != true) return status(401)
        if (q("type") == "stb" && q("action") == "handshake") return json("""{"js":{"token":"$stalkerToken"}}""")
        if (r.headers["Authorization"] != "Bearer $stalkerToken") return status(401)
        val js = when (q("type") to q("action")) {
            "stb" to "get_profile" -> """{"id":1,"status":0}"""
            "itv" to "get_genres" -> catalog.groupNames.mapIndexed { i, g -> """{"id":"${i + 1}","title":"$g"}""" }.joinToString(",", "[", "]")
            "itv" to "get_all_channels" -> """{"data":""" + catalog.channels.joinToString(",", "[", "]") { c ->
                """{"id":"${c.id}","name":"${c.name}","number":"${c.id}","cmd":"ffrt http://localhost/ch/${c.id}","tv_genre_id":"${catalog.groupNames.indexOf(c.group) + 1}","tv_archive":${if (c.catchupDays > 0) 1 else 0}}"""
            } + "}"
            "itv" to "create_link" -> """{"cmd":"ffrt ${url("/live/$username/$password/${q("cmd")?.substringAfterLast('/') ?: 1}.ts")}"}"""
            "tv_archive" to "create_link" -> """{"cmd":"ffrt ${url("/timeshift/$username/$password/60/2026-01-01:00-00/${q("cmd") ?: 1}.ts")}"}"""
            "vod" to "get_categories" -> categories(catalog.movies.map { it.category }.distinct())
            "vod" to "get_ordered_list" -> """{"data":""" + catalog.movies.joinToString(",", "[", "]") { m -> """{"id":"${m.id}","name":"${m.name}","cmd":"/movie/${m.id}"}""" } + "}"
            else -> "[]"
        }
        return json("""{"js":$js}""")
    }

    // ---------- Flux ----------

    /** Flux vidéo : la courte vidéo générée par la CI (ressource flux/test.ts) si présente, sinon des paquets MPEG-TS vides. */
    private fun stream(path: String): MockResponse {
        val parts = path.split("/")
        if (parts[2] != username || parts[3] != password) return status(401)
        val bytes = javaClass.getResourceAsStream("/flux/test.ts")?.use { it.readBytes() } ?: emptyTransportStream()
        return MockResponse.Builder().code(200).addHeader("Content-Type", "video/mp2t").body(okio.Buffer().write(bytes)).build()
    }

    private fun emptyTransportStream(): ByteArray = ByteArray(188 * 10) { if (it % 188 == 0) 0x47 else 0xFF.toByte() }

    private fun text(body: String, type: String = "text/plain; charset=utf-8") =
        MockResponse.Builder().code(200).addHeader("Content-Type", type).body(body).build()

    private fun json(body: String) = text(body, "application/json")

    private fun status(code: Int) = MockResponse.Builder().code(code).build()

    private companion object {
        val STREAM_PATH = Regex("^/(live|movie|series)/[^/]+/[^/]+/[^/]+$|^/timeshift/[^/]+/[^/]+/\\d+/[^/]+/[^/]+$")
    }
}
