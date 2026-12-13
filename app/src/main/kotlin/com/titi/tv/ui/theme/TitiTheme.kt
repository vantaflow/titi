package com.titi.tv.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Couleurs de fond proposées dans Réglages › Apparence. */
val BACKGROUNDS: List<Pair<String, Color>> = listOf("Sombre" to Color(0xFF101215), "Noir" to Color(0xFF000000), "Gris foncé" to Color(0xFF1C1F24))

/** Tailles de texte proposées (nom affiché → facteur). */
val TEXT_SCALES: List<Pair<String, Float>> = listOf("Petite" to 0.9f, "Moyenne" to 1f, "Grande" to 1.1f, "Très grande" to 1.2f)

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
    /** Fond choisi (Réglages › Apparence) : « Sombre », « Noir » ou « Gris foncé ». */
    var backgroundName by mutableStateOf("Sombre")
    /** Taille du texte : 0,9 (petite) à 1,2 (très grande). */
    var textScale by mutableStateOf(1f)
    /** Horloge à l'écran : « Non », « En haut à droite » ou « En haut à gauche » ; avec la date ou non. */
    var clockPosition by mutableStateOf("Non")
    var clockDate by mutableStateOf(false)
    /** Numéros des chaînes affichés dans le guide et les listes. */
    var showNumbers by mutableStateOf(true)

    /** Relit l'apparence gardée dans les préférences « titi-look ». */
    fun load(p: android.content.SharedPreferences) {
        accentName = p.getString("accent", "Bleu") ?: "Bleu"
        backgroundName = p.getString("background", "Sombre") ?: "Sombre"
        textScale = p.getFloat("textScale", 1f)
        clockPosition = p.getString("clock", "Non") ?: "Non"
        clockDate = p.getBoolean("clockDate", false)
        showNumbers = p.getBoolean("numbers", true)
    }

    val Accent: Color get() = ACCENTS.firstOrNull { it.first == accentName }?.second ?: ACCENTS.first().second
    val Background: Color get() = BACKGROUNDS.firstOrNull { it.first == backgroundName }?.second ?: BACKGROUNDS.first().second
    val Rail = Color(0xFF0B0C0E)
    val Surface = Color(0xFF1A1D22)
    val SurfaceHigh = Color(0xFF262A31)
    val Border = Color(0xFF30353D)
    val Text = Color(0xFFF2F4F7)
    val TextSoft = Color(0xFFD5DAE1)
    val TextMuted = Color(0xFF9AA3AF)
    val Error = Color(0xFFFFB4A8)
}
