package com.titi.feature.epg

/** Un programme dans la grille : début et fin en millisecondes, titre. */
data class EpgCell(val start: Long, val end: Long, val title: String, val description: String = "")

/** Case visée par la télécommande : une chaîne (ligne) et une heure. */
data class EpgFocus(val row: Int, val time: Long)

enum class EpgMove { LEFT, RIGHT, UP, DOWN }

/**
 * Mise en page du guide, sans rien dessiner : où placer chaque programme, et où aller avec les flèches.
 *
 * - L'axe horizontal est le temps : `pixelsPerMinute` pixels par minute à partir d'une heure d'origine.
 * - Une ligne par chaîne, de hauteur `rowHeight`.
 * - Haut / Bas changent de chaîne en gardant l'heure visée (comme dans les guides TV habituels) ;
 *   Gauche / Droite passent au programme précédent ou suivant de la même chaîne.
 * `programsOf(ligne)` rend les programmes d'une chaîne, triés par heure.
 */
class EpgLayout(
    val pixelsPerMinute: Float,
    val rowHeight: Float,
    private val programsOf: (row: Int) -> List<EpgCell>,
) {
    fun xOf(time: Long, origin: Long): Float = (time - origin) / MINUTE * pixelsPerMinute

    fun widthOf(cell: EpgCell): Float = (cell.end - cell.start) / MINUTE * pixelsPerMinute

    /** Programme d'une chaîne à une heure donnée, ou null s'il n'y en a pas (trou dans le guide). */
    fun cellAt(row: Int, time: Long): EpgCell? = programsOf(row).firstOrNull { time >= it.start && time < it.end }

    fun move(focus: EpgFocus, move: EpgMove, rows: Int): EpgFocus = when (move) {
        EpgMove.UP -> focus.copy(row = (focus.row - 1).coerceAtLeast(0))
        EpgMove.DOWN -> focus.copy(row = (focus.row + 1).coerceAtMost(rows - 1))
        EpgMove.RIGHT -> focus.copy(time = nextStart(focus))
        EpgMove.LEFT -> focus.copy(time = previousStart(focus))
    }

    /** Début du programme suivant ; dans un trou, on avance d'une demi-heure. */
    private fun nextStart(f: EpgFocus): Long {
        val current = cellAt(f.row, f.time)
        if (current != null) return current.end
        return programsOf(f.row).firstOrNull { it.start > f.time }?.start ?: (f.time + STEP)
    }

    /** Début du programme précédent ; dans un trou, on recule d'une demi-heure. */
    private fun previousStart(f: EpgFocus): Long {
        val current = cellAt(f.row, f.time)
        val before = programsOf(f.row).lastOrNull { it.end <= (current?.start ?: f.time) }
        return before?.start ?: ((current?.start ?: f.time) - STEP)
    }

    private companion object {
        const val MINUTE = 60_000f
        const val STEP = 30 * 60_000L
    }
}
