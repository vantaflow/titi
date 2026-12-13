package com.titi.tv.ui.settings

import com.titi.tv.ui.common.Choice

/** Une liste de la télé, telle que la rubrique « Listes » la montre. */
class PlaylistRow(val id: String, val name: String, val kind: String, val enabled: Boolean, val channels: Int, val prefixes: String, val suffixes: String)

/** Ce que la rubrique « Listes » montre et peut changer, en plus du code et de la mise à jour immédiate. */
class ListsSettings(
    val playlists: List<PlaylistRow> = emptyList(),
    val onEnabled: (String, Boolean) -> Unit = { _, _ -> },
    val onNames: (id: String, prefixes: String, suffixes: String) -> Unit = { _, _, _ -> },
    /** Mise à jour automatique : toutes les N heures (0 = seulement au démarrage). */
    val intervalHours: Int = 0,
    val onInterval: (Int) -> Unit = {},
)

/**
 * Lignes « Listes » propres à la télé : chaque liste (activer / désactiver, préfixes et suffixes à retirer des noms)
 * et la fréquence de mise à jour automatique. L'ajout et la modification des listes se font sur le site.
 */
internal fun listsRows(l: ListsSettings, open: (Choice?) -> Unit, ask: (TextRequest?) -> Unit): List<SettingRow> {
    val perList = l.playlists.map { p ->
        SettingRow("${p.name}  (${p.kind})", (if (p.enabled) "Activée" else "Désactivée") + "  ·  ${p.channels} chaînes" +
            (if (p.prefixes.isNotBlank() || p.suffixes.isNotBlank()) "  ·  noms nettoyés" else "")) {
            open(Choice(p.name, listOf(if (p.enabled) "Désactiver la liste" else "Activer la liste", "Préfixes à retirer des noms", "Suffixes à retirer des noms"), null) { l2 ->
                when {
                    l2.endsWith("la liste") -> { l.onEnabled(p.id, !p.enabled); open(null) }
                    l2.startsWith("Préfixes") -> { open(null); ask(TextRequest("Préfixes à retirer (séparés par des virgules, ex. « US:, UK: »)", p.prefixes) { l.onNames(p.id, it, p.suffixes); ask(null) }) }
                    else -> { open(null); ask(TextRequest("Suffixes à retirer (séparés par des virgules, ex. « | HD, | FHD »)", p.suffixes) { l.onNames(p.id, p.prefixes, it); ask(null) }) }
                }
            })
        }
    }
    val steps = listOf(0, 6, 12, 24)
    fun label(h: Int) = if (h == 0) "Seulement au démarrage" else "Toutes les $h h"
    return perList + SettingRow("Mise à jour automatique des listes", label(l.intervalHours)) {
        open(Choice("Mise à jour automatique", steps.map(::label), label(l.intervalHours)) { x -> l.onInterval(steps.first { label(it) == x }); open(null) })
    }
}
