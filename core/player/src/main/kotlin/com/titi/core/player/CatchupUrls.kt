package com.titi.core.player

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Demande de replay : `liveUrl` est l'adresse du direct de la chaîne (identifiants déjà remis), `source` le modèle
 * de replay donné par la liste (attribut catchup-source), heures en millisecondes.
 */
data class CatchupRequest(val mode: String?, val liveUrl: String, val source: String?, val start: Long, val end: Long, val now: Long)

/**
 * Construit l'adresse du replay d'un programme selon le mode annoncé par le fournisseur :
 * - xc        : Xtream Codes, /timeshift/<u>/<p>/<durée en min>/<AAAA-MM-JJ:HH-MM>/<id>.ts
 * - default   : le modèle de la liste, ses marqueurs remplacés
 * - append    : le modèle de la liste ajouté au bout de l'adresse du direct
 * - shift     : ?utc=<début>&lutc=<maintenant> ajouté à l'adresse du direct
 * - flussonic : index-<début>-<durée>.m3u8 (HLS) ou timeshift_abs-<début>.ts (MPEG-TS)
 * Rend null quand la chaîne n'a pas de replay utilisable.
 */
object CatchupUrls {
    private val XTREAM_LIVE = Regex("""^(.+)/live/([^/]+)/([^/]+)/([^/.]+)\.\w+$""")
    private val XTREAM_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm").withZone(ZoneOffset.UTC)

    fun build(r: CatchupRequest): String? = when (r.mode?.lowercase()) {
        "xc" -> xtream(r)
        "default" -> r.source?.let { fill(it, r) }
        "append" -> r.source?.let { r.liveUrl + fill(it, r) }
        "shift" -> r.liveUrl + (if ('?' in r.liveUrl) "&" else "?") + "utc=${seconds(r.start)}&lutc=${seconds(r.now)}"
        "flussonic", "fs" -> flussonic(r)
        else -> null
    }

    private fun xtream(r: CatchupRequest): String? {
        val m = XTREAM_LIVE.matchEntire(r.liveUrl) ?: return null
        val (base, user, pass, id) = m.destructured
        val minutes = (r.end - r.start) / 60_000
        return "$base/timeshift/$user/$pass/$minutes/${XTREAM_DATE.format(Instant.ofEpochMilli(r.start))}/$id.ts"
    }

    private fun flussonic(r: CatchupRequest): String? {
        val duration = (r.end - r.start) / 1_000
        val base = r.liveUrl.substringBeforeLast('/')
        return when {
            r.liveUrl.contains(".m3u8") -> "$base/index-${seconds(r.start)}-$duration.m3u8"
            r.liveUrl.endsWith("/mpegts") || r.liveUrl.endsWith(".ts") -> "$base/timeshift_abs-${seconds(r.start)}.ts"
            else -> null
        }
    }

    /** Remplace les marqueurs courants des modèles de replay. */
    private fun fill(template: String, r: CatchupRequest): String {
        val start = Instant.ofEpochMilli(r.start).atZone(ZoneOffset.UTC)
        val values = mapOf(
            "{utc}" to seconds(r.start), "\${start}" to seconds(r.start), "{start}" to seconds(r.start),
            "{utcend}" to seconds(r.end), "\${end}" to seconds(r.end), "{end}" to seconds(r.end),
            "{lutc}" to seconds(r.now), "\${now}" to seconds(r.now), "\${timestamp}" to seconds(r.now),
            "{duration}" to ((r.end - r.start) / 1_000).toString(),
            "{offset}" to ((r.now - r.start) / 1_000).toString(),
            "{Y}" to "%04d".format(start.year), "{m}" to "%02d".format(start.monthValue), "{d}" to "%02d".format(start.dayOfMonth),
            "{H}" to "%02d".format(start.hour), "{M}" to "%02d".format(start.minute), "{S}" to "%02d".format(start.second),
        )
        return values.entries.fold(template) { acc, (k, v) -> acc.replace(k, v) }
    }

    private fun seconds(ms: Long) = (ms / 1_000).toString()
}
