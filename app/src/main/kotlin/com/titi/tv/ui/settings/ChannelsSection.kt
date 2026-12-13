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
    /** Réglages des récents et de l'historique : lecture (clé, valeur par défaut) et écriture. */
    val watch: (String, Int) -> Int = { _, d -> d },
    val onWatch: (String, Int) -> Unit = { _, _ -> },
)

/** Lignes de la rubrique « Chaînes ». `say` affiche un court bilan sous la ligne « Mettre à jour les listes ». */
internal fun channelsRows(c: ChannelsSettings, open: (Choice?) -> Unit, say: (String) -> Unit): List<SettingRow> {
    fun watchRow(c: ChannelsSettings, title: String, key: String, default: Int, steps: List<Int>, unit: String): SettingRow {
        val v = c.watch(key, default)
        return SettingRow(title, "$v$unit") {
            open(Choice(title, steps.map { "$it$unit" }, "$v$unit") { l -> c.onWatch(key, steps.first { "$it$unit" == l }); open(null) })
        }
    }
    return listOf(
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
    watchRow(c, "Nombre de chaînes récentes", "recentCount", 10, listOf(5, 10, 15, 20, 30), ""),
    watchRow(c, "Délai avant d'entrer dans les récentes", "recentDelay", 10, listOf(0, 5, 10, 30, 60), " s"),
    watchRow(c, "Délai avant d'entrer dans l'historique", "historyDelay", 30, listOf(0, 10, 30, 60, 120), " s"),
    watchRow(c, "Jours d'historique gardés", "historyDays", 7, listOf(1, 3, 7, 14, 30), " j"),
    SettingRow("Réinitialiser le temps de visionnage", "Remet à zéro le tri « Temps de visionnage »") {
        open(Choice("Réinitialiser le temps de visionnage ?", listOf("Oui, remettre à zéro", "Non"), null) { l ->
            if (l.startsWith("Oui")) { c.onResetWatchTime(); say("Temps de visionnage remis à zéro") }
            open(null)
        })
    },
)
}
