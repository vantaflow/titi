package com.titi.core.player

/** Taille de la mémoire tampon : vidéo à charger avant de démarrer (`startMs`) et au plus (`maxMs`). */
enum class BufferSize(val label: String, val startMs: Int, val maxMs: Int) {
    SMALL("Petite", 1_000, 15_000),
    MEDIUM("Moyenne", 2_500, 30_000),
    LARGE("Grande", 5_000, 50_000),
    VERY_LARGE("Très grande", 10_000, 90_000),
}

/** Format d'image : normal (image entière), plein (étirée), zoom (rognée), réduit (un peu plus petite). */
enum class AspectMode(val label: String) { NORMAL("Normal"), FULL("Plein"), ZOOM("Zoom"), REDUCED("Réduit") }

/**
 * Réglages du lecteur (Réglages › Lecture). Ils se gardent sous forme de texte « clé=valeur;… » (`encode` /
 * `decode`) ; une valeur absente ou illisible reprend sa valeur par défaut.
 */
data class PlayerSettings(
    val buffer: BufferSize = BufferSize.SMALL,
    val softwareVideo: Boolean = false,
    val softwareAudio: Boolean = false,
    val passthrough: Boolean = false,
    val tunneling: Boolean = false,
    val afrLive: Boolean = false,
    val afrVod: Boolean = false,
    val afr5060Only: Boolean = false,
    val switchResolution: Boolean = false,
    val preferSurround: Boolean = false,
    val subtitlesAll: Boolean = false,
    val rwStepSec: Int = 10,
    val ffStepSec: Int = 30,
    val leftRewinds: Boolean = false,
    /** À la fin d'un épisode, le suivant démarre. */
    val autoNextEpisode: Boolean = true,
) {
    fun encode(): String = listOf(
        "buffer=${buffer.name}", "softVideo=$softwareVideo", "softAudio=$softwareAudio", "passthrough=$passthrough",
        "tunneling=$tunneling", "afrLive=$afrLive", "afrVod=$afrVod", "afr5060=$afr5060Only", "switchRes=$switchResolution",
        "surround=$preferSurround", "subsAll=$subtitlesAll", "rw=$rwStepSec", "ff=$ffStepSec", "leftRw=$leftRewinds", "nextEp=$autoNextEpisode",
    ).joinToString(";")

    companion object {
        fun decode(text: String?): PlayerSettings {
            val v = text.orEmpty().split(';').mapNotNull { it.split('=', limit = 2).takeIf { p -> p.size == 2 } }.associate { it[0] to it[1] }
            val d = PlayerSettings()
            fun b(key: String, default: Boolean) = v[key]?.toBooleanStrictOrNull() ?: default
            fun i(key: String, default: Int) = v[key]?.toIntOrNull()?.takeIf { it in 1..600 } ?: default
            return PlayerSettings(
                buffer = BufferSize.entries.firstOrNull { it.name == v["buffer"] } ?: d.buffer,
                softwareVideo = b("softVideo", d.softwareVideo), softwareAudio = b("softAudio", d.softwareAudio),
                passthrough = b("passthrough", d.passthrough), tunneling = b("tunneling", d.tunneling),
                afrLive = b("afrLive", d.afrLive), afrVod = b("afrVod", d.afrVod), afr5060Only = b("afr5060", d.afr5060Only),
                switchResolution = b("switchRes", d.switchResolution), preferSurround = b("surround", d.preferSurround),
                subtitlesAll = b("subsAll", d.subtitlesAll), rwStepSec = i("rw", d.rwStepSec), ffStepSec = i("ff", d.ffStepSec),
                leftRewinds = b("leftRw", d.leftRewinds), autoNextEpisode = b("nextEp", d.autoNextEpisode),
            )
        }
    }
}
