package com.titi.core.parse

import okio.BufferedSource

/** Une entrée d'une liste M3U : nom affiché, adresse du flux et attributs (tvg-id, tvg-logo, group-title, catchup…). */
data class M3uEntry(val name: String, val url: String, val attributes: Map<String, String>) {
    val tvgId: String? get() = attributes["tvg-id"]?.takeIf { it.isNotBlank() }
    val logo: String? get() = attributes["tvg-logo"]?.takeIf { it.isNotBlank() }
    val group: String? get() = attributes["group-title"]?.takeIf { it.isNotBlank() }
}

/**
 * Lecteur de listes M3U / M3U8 « étendues ». Il lit ligne par ligne et appelle `onEntry` pour chaque chaîne :
 * une liste de 100 000 chaînes ne tient jamais entière en mémoire.
 *
 * Format :
 *   #EXTM3U
 *   #EXTINF:-1 tvg-id="…" tvg-logo="…" group-title="…",Nom de la chaîne
 *   #EXTGRP:Groupe          (facultatif, si group-title manque)
 *   http://serveur/flux.ts
 */
object M3uParser {
    private val ATTRIBUTE = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")

    fun parse(source: BufferedSource, onEntry: (M3uEntry) -> Unit) = entries(source).forEach(onEntry)

    /** Les entrées sous forme de séquence paresseuse : chaque entrée est lue au moment où on la demande. */
    fun entries(source: BufferedSource): Sequence<M3uEntry> = sequence {
        var info: String? = null      // dernière ligne #EXTINF, en attente de son adresse
        var extGroup: String? = null  // dernier #EXTGRP
        while (true) {
            val line = source.readUtf8Line()?.trim()?.removePrefix("﻿") ?: break
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> { info = line; extGroup = null }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> extGroup = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit // #EXTM3U, #EXTVLCOPT… : ignorés
                else -> {
                    yield(entryOf(info, extGroup, url = line))
                    info = null
                    extGroup = null
                }
            }
        }
    }

    /** Construit l'entrée à partir de la ligne #EXTINF (peut manquer) et de l'adresse. */
    private fun entryOf(info: String?, extGroup: String?, url: String): M3uEntry {
        if (info == null) return M3uEntry(url, url, emptyMap())
        // Les attributs sont avant la virgule qui sépare le nom ; le nom peut lui-même contenir des virgules,
        // et une valeur d'attribut aussi (entre guillemets) : on cherche la première virgule hors guillemets.
        val split = firstCommaOutsideQuotes(info)
        val head = if (split >= 0) info.substring(0, split) else info
        val attributes = ATTRIBUTE.findAll(head).associate { it.groupValues[1].lowercase() to it.groupValues[2] }.toMutableMap()
        if (attributes["group-title"].isNullOrBlank() && !extGroup.isNullOrBlank()) attributes["group-title"] = extGroup
        val name = (if (split >= 0) info.substring(split + 1).trim() else "")
            .ifEmpty { attributes["tvg-name"].orEmpty() }
            .ifEmpty { url }
        return M3uEntry(name, url, attributes)
    }

    private fun firstCommaOutsideQuotes(s: String): Int {
        var inQuotes = false
        for (i in s.indices) {
            when (s[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }
}
