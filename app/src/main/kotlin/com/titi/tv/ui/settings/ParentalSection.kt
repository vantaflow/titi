package com.titi.tv.ui.settings

import com.titi.core.player.UnlockDuration
import com.titi.tv.ui.common.Choice

/** Ce que la rubrique « Contrôle parental » montre et peut changer. */
class ParentalSettings(
    val hasPin: Boolean = false,
    /** Vérifie le PIN actuel (pour le changer). */
    val checkPin: (String) -> Boolean = { false },
    val setPin: (String?) -> Unit = {},
    val duration: UnlockDuration = UnlockDuration.MIN_10,
    val onDuration: (UnlockDuration) -> Unit = {},
    val pinForSettings: Boolean = false,
    val onPinForSettings: (Boolean) -> Unit = {},
    val blockedCount: Int = 0,
)

/**
 * Rubrique « Contrôle parental » : créer ou changer le PIN (l'ancien d'abord), durée du déblocage, PIN exigé pour
 * les réglages. Les chaînes et groupes se bloquent par OK long dans le guide ou sur un groupe.
 */
internal fun parentalRows(p: ParentalSettings, open: (Choice?) -> Unit, ask: (TextRequest?) -> Unit, say: (String) -> Unit): List<SettingRow> {
    fun newPin() = ask(TextRequest("Nouveau code PIN (4 chiffres)", "", password = true, numeric = true) { first ->
        if (first.length < 4 || !first.all(Char::isDigit)) { say("Le code PIN doit avoir au moins 4 chiffres"); ask(null); return@TextRequest }
        ask(TextRequest("Confirmez le code PIN", "", password = true, numeric = true) { second ->
            if (second == first) { p.setPin(first); say("Code PIN enregistré") } else say("Les deux codes ne sont pas pareils")
            ask(null)
        })
    })
    val rows = mutableListOf(
        SettingRow(if (p.hasPin) "Changer le code PIN" else "Créer un code PIN", if (p.hasPin) "Code actuel demandé d'abord" else "Nécessaire pour bloquer chaînes et groupes") {
            if (!p.hasPin) newPin() else ask(TextRequest("Code PIN actuel", "", password = true, numeric = true) { old ->
                if (p.checkPin(old)) newPin() else { say("Code PIN incorrect"); ask(null) }
            })
        },
        SettingRow("Durée du déblocage", p.duration.label) {
            open(Choice("Durée du déblocage", UnlockDuration.entries.map { it.label }, p.duration.label) { l ->
                p.onDuration(UnlockDuration.entries.first { it.label == l }); open(null)
            })
        },
        SettingRow("Code PIN pour ouvrir les réglages", if (p.pinForSettings) "Oui" else "Non") {
            open(Choice("Code PIN pour les réglages", listOf("Oui", "Non"), if (p.pinForSettings) "Oui" else "Non") { p.onPinForSettings(it == "Oui"); open(null) })
        },
        SettingRow("Chaînes et groupes bloqués", if (p.blockedCount == 0) "Aucun · OK long dans le guide pour bloquer" else "${p.blockedCount} bloqué(s) · OK long pour débloquer") {},
    )
    if (p.hasPin) rows += SettingRow("Supprimer le code PIN", "Débloque tout") {
        ask(TextRequest("Code PIN actuel", "", password = true, numeric = true) { old ->
            if (p.checkPin(old)) { p.setPin(null); say("Code PIN supprimé") } else say("Code PIN incorrect")
            ask(null)
        })
    }
    return rows
}
