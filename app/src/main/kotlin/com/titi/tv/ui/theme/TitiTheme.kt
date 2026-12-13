package com.titi.tv.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Couleurs d'accent proposées dans Réglages › Apparence (nom affiché → couleur). */
val ACCENTS: List<Pair<String, Color>> = listOf(
    "Bleu" to Color(0xFF4A90E2),
    "Cyan" to Color(0xFF26C6DA),
    "Sarcelle" to Color(0xFF26A69A),
    "Vert" to Color(0xFF66BB6A),
    "Ambre" to Color(0xFFFFB000),
    "Orange" to Color(0xFFFF8A3D),
    "Rouge" to Color(0xFFEF5350),
    "Rose" to Color(0xFFEC407A),
    "Violet" to Color(0xFFAB47BC),
    "Indigo" to Color(0xFF5C6BC0),
)

/**
 * Couleurs de TITI : fond gris-noir, textes clairs, et une couleur d'accent choisie par la personne
 * (Réglages › Apparence, bleu par défaut). Changer `accentName` recolore toute l'interface aussitôt.
 */
object TitiColors {
    var accentName by mutableStateOf("Bleu")

    val Accent: Color get() = ACCENTS.firstOrNull { it.first == accentName }?.second ?: ACCENTS.first().second
    val Background = Color(0xFF101215)
    val Rail = Color(0xFF0B0C0E)
    val Surface = Color(0xFF1A1D22)
    val SurfaceHigh = Color(0xFF262A31)
    val Border = Color(0xFF30353D)
    val Text = Color(0xFFF2F4F7)
    val TextSoft = Color(0xFFD5DAE1)
    val TextMuted = Color(0xFF9AA3AF)
    val Error = Color(0xFFFFB4A8)
}
