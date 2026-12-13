package com.titi.core.player

import java.util.Locale

/** Noms lisibles des pistes proposées dans le panneau du lecteur. */
object TrackLabels {
    fun audio(language: String?, channels: Int, label: String?, index: Int = 0): String {
        val name = label?.takeIf { it.isNotBlank() } ?: languageName(language) ?: "Piste ${index + 1}"
        val layout = when {
            channels >= 8 -> "7.1"
            channels >= 6 -> "5.1"
            channels == 2 -> "Stéréo"
            channels == 1 -> "Mono"
            else -> null
        }
        return listOfNotNull(name, layout).joinToString(" · ")
    }

    fun subtitle(language: String?, label: String?, index: Int = 0): String =
        label?.takeIf { it.isNotBlank() } ?: languageName(language) ?: "Sous-titres ${index + 1}"

    fun video(height: Int, index: Int): String = if (height > 0) "${height}p" else "Piste ${index + 1}"

    private fun languageName(code: String?): String? = code?.takeIf { it.isNotBlank() && it != "und" }
        ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH) }
        ?.takeIf { it.isNotBlank() }
        ?.replaceFirstChar { it.titlecase(Locale.FRENCH) }
}
