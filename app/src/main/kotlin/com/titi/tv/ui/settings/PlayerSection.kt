package com.titi.tv.ui.settings

import com.titi.core.player.BufferSize
import com.titi.core.player.PlayerSettings
import com.titi.tv.ui.common.Choice

/**
 * Rubrique « Lecture » des réglages : tampon, sauts du replay, touches, pistes, décodeurs, AFR.
 * Chaque ligne ouvre un choix (`open`) ; un choix appliqué rend des réglages modifiés (`set`), que TITI applique
 * en recréant le lecteur.
 */
internal fun playerRows(p: PlayerSettings, set: (PlayerSettings) -> Unit, open: (Choice?) -> Unit): List<SettingRow> {
    fun yesNo(v: Boolean) = if (v) "Oui" else "Non"
    fun toggle(title: String, value: Boolean, change: (Boolean) -> PlayerSettings) = SettingRow(title, yesNo(value)) {
        open(Choice(title, listOf("Oui", "Non"), yesNo(value)) { set(change(it == "Oui")); open(null) })
    }
    fun seconds(title: String, value: Int, steps: List<Int>, change: (Int) -> PlayerSettings) = SettingRow(title, "$value s") {
        open(Choice(title, steps.map { "$it s" }, "$value s") { set(change(it.removeSuffix(" s").toInt())); open(null) })
    }
    fun decoder(title: String, software: Boolean, change: (Boolean) -> PlayerSettings) = SettingRow(title, if (software) "Logiciel" else "Matériel") {
        open(Choice(title, listOf("Matériel", "Logiciel"), if (software) "Logiciel" else "Matériel") { set(change(it == "Logiciel")); open(null) })
    }
    return listOf(
        SettingRow("Taille de la mémoire tampon", p.buffer.label) {
            open(Choice("Taille de la mémoire tampon", BufferSize.entries.map { it.label }, p.buffer.label) { l ->
                set(p.copy(buffer = BufferSize.entries.first { it.label == l })); open(null)
            })
        },
        seconds("Saut arrière (RW)", p.rwStepSec, listOf(5, 10, 15, 30, 60)) { p.copy(rwStepSec = it) },
        seconds("Saut avant (FF)", p.ffStepSec, listOf(10, 30, 60, 120, 300)) { p.copy(ffStepSec = it) },
        toggle("Gauche recule dans le direct (replay)", p.leftRewinds) { p.copy(leftRewinds = it) },
        toggle("Épisode suivant automatique", p.autoNextEpisode) { p.copy(autoNextEpisode = it) },
        toggle("Piste surround par défaut", p.preferSurround) { p.copy(preferSurround = it) },
        toggle("Sous-titres pour toutes les chaînes", p.subtitlesAll) { p.copy(subtitlesAll = it) },
        decoder("Décodeur vidéo", p.softwareVideo) { p.copy(softwareVideo = it) },
        decoder("Décodeur audio", p.softwareAudio) { p.copy(softwareAudio = it) },
        toggle("Passthrough audio (AC3, DTS vers l'ampli)", p.passthrough) { p.copy(passthrough = it) },
        toggle("Lecture en tunnel", p.tunneling) { p.copy(tunneling = it) },
        toggle("Fréquence d'images auto (direct)", p.afrLive) { p.copy(afrLive = it) },
        toggle("Fréquence d'images auto (films et séries)", p.afrVod) { p.copy(afrVod = it) },
        toggle("Seulement pour 50 / 60 images par seconde", p.afr5060Only) { p.copy(afr5060Only = it) },
        toggle("Changer la résolution de l'écran", p.switchResolution) { p.copy(switchResolution = it) },
    )
}
