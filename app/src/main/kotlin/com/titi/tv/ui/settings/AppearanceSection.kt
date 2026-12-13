package com.titi.tv.ui.settings

import android.content.SharedPreferences
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.theme.ACCENTS
import com.titi.tv.ui.theme.BACKGROUNDS
import com.titi.tv.ui.theme.TEXT_SCALES
import com.titi.tv.ui.theme.TitiColors

/**
 * Rubrique « Apparence » : couleur d'accent, fond, taille du texte, horloge (position, date), numéros des chaînes.
 * Chaque choix est gardé dans « titi-look » et appliqué aussitôt à toute l'interface (TitiColors).
 */
internal fun appearanceRows(p: SharedPreferences, open: (Choice?) -> Unit): List<SettingRow> {
    fun pick(title: String, options: List<String>, current: String, dot: (String) -> androidx.compose.ui.graphics.Color? = { null }, save: (String) -> Unit) =
        SettingRow(title, current) { open(Choice(title, options, current, dot) { save(it); open(null) }) }
    return listOf(
        pick("Couleur d'accent", ACCENTS.map { it.first }, TitiColors.accentName, { n -> ACCENTS.firstOrNull { it.first == n }?.second }) {
            TitiColors.accentName = it; p.edit().putString("accent", it).apply()
        },
        pick("Couleur de fond", BACKGROUNDS.map { it.first }, TitiColors.backgroundName, { n -> BACKGROUNDS.firstOrNull { it.first == n }?.second }) {
            TitiColors.backgroundName = it; p.edit().putString("background", it).apply()
        },
        pick("Taille du texte", TEXT_SCALES.map { it.first }, TEXT_SCALES.firstOrNull { it.second == TitiColors.textScale }?.first ?: "Moyenne") { l ->
            val v = TEXT_SCALES.first { it.first == l }.second
            TitiColors.textScale = v; p.edit().putFloat("textScale", v).apply()
        },
        pick("Horloge", listOf("Non", "En haut à droite", "En haut à gauche"), TitiColors.clockPosition) {
            TitiColors.clockPosition = it; p.edit().putString("clock", it).apply()
        },
        pick("Date sur l'horloge", listOf("Oui", "Non"), if (TitiColors.clockDate) "Oui" else "Non") {
            TitiColors.clockDate = it == "Oui"; p.edit().putBoolean("clockDate", it == "Oui").apply()
        },
        pick("Numéros des chaînes", listOf("Oui", "Non"), if (TitiColors.showNumbers) "Oui" else "Non") {
            TitiColors.showNumbers = it == "Oui"; p.edit().putBoolean("numbers", it == "Oui").apply()
        },
    )
}
