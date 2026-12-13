package com.titi.tv.ui.settings

import com.titi.tv.planner.PlannerSettings
import com.titi.tv.planner.SmbShare
import com.titi.tv.ui.common.Choice

/** Saisie d'un texte demandée par une ligne de réglage (titre, valeur de départ, ce qu'on fait du texte). */
class TextRequest(val title: String, val initial: String, val password: Boolean = false, val numeric: Boolean = false, val onDone: (String) -> Unit)

/**
 * Rubrique « Enregistrements et rappels » : marges, partage SMB (serveur, partage, dossier, identifiants),
 * minutes d'avance des rappels, délai de la fenêtre, action par défaut, réveil de la box.
 */
internal fun plannerRows(p: PlannerSettings, set: (PlannerSettings) -> Unit, open: (Choice?) -> Unit, ask: (TextRequest?) -> Unit): List<SettingRow> {
    fun minutes(title: String, value: Int, steps: List<Int>, change: (Int) -> PlannerSettings) = SettingRow(title, "$value min") {
        open(Choice(title, steps.map { "$it min" }, "$value min") { set(change(it.removeSuffix(" min").toInt())); open(null) })
    }
    fun text(title: String, value: String, secret: Boolean = false, change: (String) -> SmbShare) =
        SettingRow(title, if (value.isBlank()) "Non renseigné" else if (secret) "••••••" else value) {
            ask(TextRequest(title, if (secret) "" else value, secret) { set(p.copy(smb = change(it.trim()))); ask(null) })
        }
    return listOf(
        minutes("Commencer avant le programme", p.marginBeforeMin, listOf(0, 1, 2, 5, 10, 15)) { p.copy(marginBeforeMin = it) },
        minutes("Continuer après le programme", p.marginAfterMin, listOf(0, 2, 5, 10, 15, 30)) { p.copy(marginAfterMin = it) },
        SettingRow("Dossier des enregistrements", p.smb.label) {},
        text("Partage réseau : serveur (nom ou adresse IP)", p.smb.server) { p.smb.copy(server = it) },
        text("Partage réseau : nom du partage", p.smb.share) { p.smb.copy(share = it) },
        text("Partage réseau : dossier (facultatif)", p.smb.folder) { p.smb.copy(folder = it) },
        text("Partage réseau : utilisateur", p.smb.user) { p.smb.copy(user = it) },
        text("Partage réseau : mot de passe", p.smb.password, secret = true) { p.smb.copy(password = it) },
        minutes("Rappel avant le programme", p.remindBeforeMin, listOf(0, 1, 2, 5, 10, 15, 30)) { p.copy(remindBeforeMin = it) },
        SettingRow("Durée d'affichage de la fenêtre de rappel", "${p.popupSec} s") {
            open(Choice("Durée d'affichage", listOf(10, 20, 30, 60, 120).map { "$it s" }, "${p.popupSec} s") { set(p.copy(popupSec = it.removeSuffix(" s").toInt())); open(null) })
        },
        SettingRow("Action par défaut du rappel", if (p.watchByDefault) "Regarder" else "Ignorer") {
            open(Choice("Action par défaut", listOf("Regarder", "Ignorer"), if (p.watchByDefault) "Regarder" else "Ignorer") { set(p.copy(watchByDefault = it == "Regarder")); open(null) })
        },
        SettingRow("Sortir la box de veille", if (p.wakeUp) "Oui" else "Non") {
            open(Choice("Sortir la box de veille", listOf("Oui", "Non"), if (p.wakeUp) "Oui" else "Non") { set(p.copy(wakeUp = it == "Oui")); open(null) })
        },
    )
}
