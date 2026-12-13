package com.titi.core.player

/**
 * Règles de la multi-vue : nombre de vignettes permis (décodeurs vidéo de la box, connexions du fournisseur,
 * 2 sans information, 4 au plus) et disposition (colonnes × lignes).
 */
object Multiview {
    fun maxTiles(decoders: Int?, connections: Int?): Int {
        val byDecoders = decoders ?: 2
        val byConnections = connections ?: 4
        return minOf(byDecoders, byConnections, 4).coerceAtLeast(1)
    }

    /** Colonnes et lignes : 1 → plein écran, 2 → côte à côte, 3 ou 4 → grille 2 × 2. */
    fun grid(count: Int): Pair<Int, Int> = when {
        count <= 1 -> 1 to 1
        count == 2 -> 2 to 1
        else -> 2 to 2
    }
}
