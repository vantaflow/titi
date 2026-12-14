package com.titi.tv.ui.common

import com.titi.core.data.ChannelEntity

/*
 * Recherche d'une chaîne par son identifiant (« rowId » écrit en texte, comme le garde le zappeur).
 * Une liste peut compter plus de 50 000 chaînes : on convertit l'identifiant cherché une seule fois en nombre,
 * au lieu de convertir chaque chaîne en texte (des dizaines de milliers d'objets créés à chaque zapping).
 */

/** La chaîne d'identifiant `id`, ou null. */
fun List<ChannelEntity>.byRowId(id: String?): ChannelEntity? {
    val rowId = id?.toLongOrNull() ?: return null
    return firstOrNull { it.rowId == rowId }
}

/** Position de la chaîne d'identifiant `id`, ou -1. */
fun List<ChannelEntity>.indexOfRowId(id: String?): Int {
    val rowId = id?.toLongOrNull() ?: return -1
    return indexOfFirst { it.rowId == rowId }
}
