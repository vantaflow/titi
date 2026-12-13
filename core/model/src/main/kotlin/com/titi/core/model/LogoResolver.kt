package com.titi.core.model

import java.text.Normalizer

/** D'où peut venir le logo d'une chaîne. */
enum class LogoSource { PLAYLIST, EPG, FOLDER }

/**
 * Choisit le logo d'une chaîne : la première source de `priority` qui en a un l'emporte.
 * Pour le dossier de logos, le nom de la chaîne est rapproché des noms de fichiers sans tenir compte de la casse,
 * des accents, des espaces et signes, ni des suffixes de qualité (HD, FHD, UHD, 4K, SD).
 */
class LogoResolver(private val priority: List<LogoSource>, folderFiles: List<String> = emptyList()) {
    /** Fichiers du dossier rangés par nom simplifié (sans extension). */
    private val folder: Map<String, String> = folderFiles.associateBy { simplify(it.substringAfterLast('/').substringBeforeLast('.')) }

    fun logoFor(channelName: String, playlistLogo: String?, epgLogo: String?): String? = priority.firstNotNullOfOrNull { source ->
        when (source) {
            LogoSource.PLAYLIST -> playlistLogo?.takeIf { it.isNotBlank() }
            LogoSource.EPG -> epgLogo?.takeIf { it.isNotBlank() }
            LogoSource.FOLDER -> folder[simplify(channelName)]
        }
    }

    companion object {
        private val QUALITY = Regex("(hd|fhd|uhd|4k|sd)$")

        /** « TF 1 FHD » → « tf1 », « France-2 » → « france2 », « Canal+ » → « canal ». */
        fun simplify(name: String): String {
            val noAccents = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            val compact = noAccents.replace(Regex("[^a-z0-9]"), "")
            return compact.replace(QUALITY, "").ifEmpty { compact }
        }
    }
}
