package com.titi.tv.ui.settings

import com.titi.core.player.RemoteAction
import com.titi.core.player.RemoteKey
import com.titi.core.player.RemoteMap
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.player.PANEL_BUTTONS

/** Ce que la rubrique « Télécommande » montre et peut changer. */
class RemoteSettings(
    val map: RemoteMap = RemoteMap(),
    val onMap: (RemoteMap) -> Unit = {},
    /** Ordre des boutons du panneau d'options (clés de PANEL_BUTTONS) et boutons cachés. */
    val panelOrder: List<String> = PANEL_BUTTONS.map { it.first },
    val panelHidden: Set<String> = emptySet(),
    val onPanel: (List<String>, Set<String>) -> Unit = { _, _ -> },
)

/** Demande de réorganisation (liste d'éléments, nom affiché, ce qu'on fait du nouvel ordre). */
class ReorderRequest(val title: String, val items: List<String>, val labelOf: (String) -> String, val onSave: (List<String>) -> Unit)

/**
 * Rubrique « Télécommande » : une ligne par touche (action actuelle dessous, OK pour la changer), puis l'ordre et
 * la visibilité des boutons du panneau d'options, et le retour aux réglages d'origine.
 */
internal fun remoteRows(r: RemoteSettings, open: (Choice?) -> Unit, reorder: (ReorderRequest?) -> Unit): List<SettingRow> {
    val keys = RemoteKey.entries.map { k ->
        SettingRow(k.label, r.map.actionFor(k).label) {
            open(Choice(k.label, RemoteAction.entries.map { it.label }, r.map.actionFor(k).label) { l ->
                r.onMap(r.map.with(k, RemoteAction.entries.first { it.label == l })); open(null)
            })
        }
    }
    val names = PANEL_BUTTONS.toMap()
    val order = (r.panelOrder + PANEL_BUTTONS.map { it.first }).distinct()
    return keys + listOf(
        SettingRow("Ordre des boutons du panneau d'options", order.take(3).joinToString(", ") { names[it].orEmpty() } + "…") {
            reorder(ReorderRequest("Ordre des boutons", order, { names[it].orEmpty() }) { r.onPanel(it, r.panelHidden); reorder(null) })
        },
        SettingRow("Boutons cachés du panneau d'options", if (r.panelHidden.isEmpty()) "Aucun" else r.panelHidden.joinToString(", ") { names[it].orEmpty() }) {
            open(Choice("Montrer ou cacher un bouton", order.map { (if (it in r.panelHidden) "Caché : " else "Visible : ") + names[it] }, null) { l ->
                val key = order.first { l.endsWith(names[it].orEmpty()) }
                r.onPanel(order, if (key in r.panelHidden) r.panelHidden - key else r.panelHidden + key); open(null)
            })
        },
        SettingRow("Restaurer la télécommande d'origine", "Touches et panneau comme au premier lancement") {
            open(Choice("Restaurer la télécommande d'origine ?", listOf("Oui, restaurer", "Non"), null) { l ->
                if (l.startsWith("Oui")) { r.onMap(r.map.restored()); r.onPanel(PANEL_BUTTONS.map { it.first }, emptySet()) }
                open(null)
            })
        },
    )
}
