package com.titi.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.titi.core.data.CatalogGroup
import com.titi.core.data.CatalogKind
import com.titi.core.data.ChannelCatalog
import com.titi.core.data.ChannelEntity
import com.titi.core.data.ChannelSort
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.common.ChoicePanel
import com.titi.tv.ui.common.ReorderPanel
import com.titi.tv.ui.common.TextInputPanel

/** Noms des tris, tels qu'affichés. */
val SORT_LABELS: Map<ChannelSort, String> = linkedMapOf(
    ChannelSort.PLAYLIST to "Ordre de la liste", ChannelSort.NAME to "Nom", ChannelSort.ADDED to "Date d'ajout",
    ChannelSort.MODIFIED to "Dernière modification", ChannelSort.RATING to "Note", ChannelSort.WATCH_TIME to "Temps de visionnage",
    ChannelSort.MANUAL to "Manuel",
)

/**
 * Ce que l'organisation des chaînes demande à l'hôte (base de données) ; après chaque action, l'hôte recharge le
 * catalogue. Les groupes personnalisés sont désignés par leur identifiant.
 */
class OrganizeActions(
    val toggleFavorite: (ChannelEntity) -> Unit,
    val setHidden: (ChannelEntity, Boolean) -> Unit,
    val rename: (ChannelEntity, String?) -> Unit,
    val copyTo: (groupId: String, ChannelEntity) -> Unit,
    val createGroup: (name: String, first: ChannelEntity?) -> Unit,
    val removeFrom: (groupId: String, ChannelEntity) -> Unit,
    val renameGroup: (CatalogGroup, String?) -> Unit,
    val setGroupHidden: (CatalogGroup, Boolean) -> Unit,
    val deleteGroup: (CatalogGroup) -> Unit,
    val sortGroup: (CatalogGroup, ChannelSort?) -> Unit,
    val sortOf: (CatalogGroup) -> ChannelSort?,
    val saveOrder: (CatalogGroup, List<ChannelEntity>) -> Unit,
    val resetPositions: (CatalogGroup) -> Unit,
    /** Contrôle parental : possible seulement quand un code PIN existe. `toggleBlock` reçoit une chaîne ou un groupe. */
    val canBlock: () -> Boolean = { false },
    val isBlocked: (ChannelEntity) -> Boolean = { false },
    val isGroupBlocked: (CatalogGroup) -> Boolean = { false },
    val toggleBlock: (Any) -> Unit = {},
)

/** Enregistrer ou se faire rappeler un programme depuis le guide (OK long). */
class GuidePlanner(
    val recordNow: (ChannelEntity, com.titi.feature.epg.EpgCell?) -> Unit,
    val schedule: (ChannelEntity, com.titi.feature.epg.EpgCell) -> Unit,
    val remind: (ChannelEntity, com.titi.feature.epg.EpgCell) -> Unit,
    val watchLater: (ChannelEntity, com.titi.feature.epg.EpgCell) -> Unit = { _, _ -> },
)

/** Ce qui est ouvert par-dessus l'écran principal pour organiser les chaînes. */
sealed interface OrganizeOverlay {
    data class Menu(val choice: Choice) : OrganizeOverlay
    data class Input(val title: String, val initial: String, val onDone: (String) -> Unit) : OrganizeOverlay
    data class Reorder(val group: CatalogGroup, val channels: List<ChannelEntity>) : OrganizeOverlay
}

/** Menu d'une chaîne (OK long dans le guide). `group` est la catégorie affichée, `hiddenMode` le mode « visibilité ». */
fun channelMenu(
    c: ChannelEntity,
    group: CatalogGroup,
    catalog: ChannelCatalog,
    a: OrganizeActions,
    show: (OrganizeOverlay?) -> Unit,
    cell: com.titi.feature.epg.EpgCell? = null,
    planner: GuidePlanner? = null,
): OrganizeOverlay {
    val entries = linkedMapOf<String, () -> Unit>()
    // Programme visé : à venir → programmer / rappel ; en cours → enregistrer jusqu'à la fin.
    val now = System.currentTimeMillis()
    if (planner != null && cell != null && cell.start > now) {
        entries["Programmer l'enregistrement"] = { planner.schedule(c, cell); show(null) }
        entries["Ajouter un rappel"] = { planner.remind(c, cell); show(null) }
        entries["Regarder plus tard (Ma liste)"] = { planner.watchLater(c, cell); show(null) }
    } else if (planner != null && cell != null && cell.end > now) {
        entries["Enregistrer jusqu'à la fin du programme"] = { planner.recordNow(c, cell); show(null) }
    } else if (planner != null) {
        entries["Enregistrer 1 heure"] = { planner.recordNow(c, null); show(null) }
    }
    entries[if (catalog.isFavorite(c)) "Retirer des favoris" else "Ajouter aux favoris"] = { a.toggleFavorite(c); show(null) }
    entries[if (catalog.isHidden(c)) "Afficher la chaîne" else "Masquer la chaîne"] = { a.setHidden(c, !catalog.isHidden(c)); show(null) }
    entries["Renommer"] = { show(OrganizeOverlay.Input("Renommer la chaîne", catalog.nameOf(c)) { a.rename(c, it); show(null) }) }
    if (catalog.nameOf(c) != c.name) entries["Restaurer le nom d'origine"] = { a.rename(c, null); show(null) }
    entries["Copier dans un groupe"] = {
        val customs = catalog.groups().filter { it.kind == CatalogKind.CUSTOM }
        show(OrganizeOverlay.Menu(Choice("Copier dans un groupe", customs.map { it.label } + "Nouveau groupe…", null) { picked ->
            val target = customs.firstOrNull { it.label == picked }
            if (target != null) { a.copyTo(target.name, c); show(null) }
            else show(OrganizeOverlay.Input("Nom du nouveau groupe", "") { name -> a.createGroup(name, c); show(null) })
        }))
    }
    if (group.kind == CatalogKind.CUSTOM) entries["Retirer de ce groupe"] = { a.removeFrom(group.name, c); show(null) }
    if (a.canBlock()) entries[if (a.isBlocked(c)) "Débloquer la chaîne (code PIN)" else "Bloquer la chaîne (contrôle parental)"] = { show(null); a.toggleBlock(c) }
    return OrganizeOverlay.Menu(Choice(catalog.nameOf(c), entries.keys.toList(), null) { entries[it]?.invoke() })
}

/** Menu d'une catégorie (OK long sur un groupe). `hiddenShown` dit si les chaînes masquées sont affichées. */
fun groupMenu(
    g: CatalogGroup,
    channels: List<ChannelEntity>,
    hiddenShown: Boolean,
    toggleHiddenShown: () -> Unit,
    a: OrganizeActions,
    show: (OrganizeOverlay?) -> Unit,
): OrganizeOverlay {
    val entries = linkedMapOf<String, () -> Unit>()
    if (g.kind == CatalogKind.PROVIDER || g.kind == CatalogKind.CUSTOM) {
        entries["Renommer le groupe"] = { show(OrganizeOverlay.Input("Renommer le groupe", g.label) { a.renameGroup(g, it); show(null) }) }
        if (g.kind == CatalogKind.PROVIDER && g.label != g.name) entries["Restaurer le nom d'origine"] = { a.renameGroup(g, null); show(null) }
    }
    if (g.kind == CatalogKind.PROVIDER) entries[if (g.hidden) "Afficher le groupe" else "Masquer le groupe"] = { a.setGroupHidden(g, !g.hidden); show(null) }
    if (g.kind == CatalogKind.PROVIDER && a.canBlock()) entries[if (a.isGroupBlocked(g)) "Débloquer le groupe (code PIN)" else "Bloquer le groupe (contrôle parental)"] = { show(null); a.toggleBlock(g) }
    entries["Trier les chaînes"] = {
        val current = a.sortOf(g)
        show(OrganizeOverlay.Menu(Choice("Trier les chaînes", listOf("Tri général des réglages") + SORT_LABELS.values, current?.let { SORT_LABELS[it] } ?: "Tri général des réglages") { l ->
            a.sortGroup(g, SORT_LABELS.entries.firstOrNull { it.value == l }?.key); show(null)
        }))
    }
    if (channels.size >= 2) entries["Réorganiser les chaînes"] = { show(OrganizeOverlay.Reorder(g, channels)) }
    if (g.kind == CatalogKind.PROVIDER) entries["Réinitialiser les positions"] = { a.resetPositions(g); show(null) }
    entries[if (hiddenShown) "Cacher les chaînes masquées" else "Gérer la visibilité (montrer les masquées)"] = { toggleHiddenShown(); show(null) }
    entries["Créer un groupe"] = { show(OrganizeOverlay.Input("Nom du nouveau groupe", "") { a.createGroup(it, null); show(null) }) }
    if (g.kind == CatalogKind.CUSTOM) entries["Supprimer le groupe"] = { a.deleteGroup(g); show(null) }
    return OrganizeOverlay.Menu(Choice(g.label, entries.keys.toList(), null) { entries[it]?.invoke() })
}

/** Affiche le panneau ouvert (menu, saisie ou réorganisation) à droite ; Retour le referme. */
@Composable
fun OrganizeLayer(overlay: OrganizeOverlay?, catalog: ChannelCatalog, a: OrganizeActions, close: () -> Unit) {
    if (overlay == null) return
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize()) {
        val m = Modifier.align(Alignment.CenterEnd)
        when (overlay) {
            is OrganizeOverlay.Menu -> ChoicePanel(overlay.choice, m)
            is OrganizeOverlay.Input -> TextInputPanel(overlay.title, overlay.initial, overlay.onDone, m)
            is OrganizeOverlay.Reorder -> ReorderPanel("Réorganiser « ${overlay.group.label} »", overlay.channels, catalog::nameOf, { a.saveOrder(overlay.group, it); close() }, m)
        }
    }
}
