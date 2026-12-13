package com.titi.tv.ui.settings

import com.titi.core.data.CatalogGroup
import com.titi.core.data.ChannelSort
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.home.SORT_LABELS

/** Ce que la rubrique « Chaînes » montre et peut changer. */
class ChannelsSettings(
    val globalSort: ChannelSort = ChannelSort.PLAYLIST,
    val onGlobalSort: (ChannelSort) -> Unit = {},
    val hiddenGroups: List<CatalogGroup> = emptyList(),
    val onUnhide: (CatalogGroup) -> Unit = {},
    val onResetWatchTime: () -> Unit = {},
)

/** Lignes de la rubrique « Chaînes ». `say` affiche un court bilan sous la ligne « Mettre à jour les listes ». */
internal fun channelsRows(c: ChannelsSettings, open: (Choice?) -> Unit, say: (String) -> Unit): List<SettingRow> = listOf(
    SettingRow("Tri des chaînes", SORT_LABELS[c.globalSort]) {
        open(Choice("Tri des chaînes", SORT_LABELS.values.toList(), SORT_LABELS[c.globalSort]) { l ->
            SORT_LABELS.entries.firstOrNull { it.value == l }?.let { c.onGlobalSort(it.key) }; open(null)
        })
    },
    SettingRow("Groupes masqués", if (c.hiddenGroups.isEmpty()) "Aucun" else "${c.hiddenGroups.size} masqué(s) · OK pour en réafficher") {
        if (c.hiddenGroups.isNotEmpty()) open(Choice("Réafficher un groupe", c.hiddenGroups.map { it.label }, null) { l ->
            c.hiddenGroups.firstOrNull { it.label == l }?.let(c.onUnhide); open(null)
        })
    },
    SettingRow("Réinitialiser le temps de visionnage", "Remet à zéro le tri « Temps de visionnage »") {
        open(Choice("Réinitialiser le temps de visionnage ?", listOf("Oui, remettre à zéro", "Non"), null) { l ->
            if (l.startsWith("Oui")) { c.onResetWatchTime(); say("Temps de visionnage remis à zéro") }
            open(null)
        })
    },
)
