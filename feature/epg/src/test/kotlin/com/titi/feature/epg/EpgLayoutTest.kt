package com.titi.feature.epg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgLayoutTest {
    private val min = 60_000L
    private val t0 = 1_797_120_000_000L // 2026-12-13 00:00 UTC

    /** Deux chaînes : A a trois programmes de 30 min, B un programme d'une heure puis un trou. */
    private val programs = mapOf(
        0 to listOf(EpgCell(t0, t0 + 30 * min, "A1"), EpgCell(t0 + 30 * min, t0 + 60 * min, "A2"), EpgCell(t0 + 60 * min, t0 + 90 * min, "A3")),
        1 to listOf(EpgCell(t0, t0 + 60 * min, "B1")),
    )
    private val layout = EpgLayout(pixelsPerMinute = 4f, rowHeight = 50f) { row -> programs[row].orEmpty() }

    @Test fun `position horizontale d'une heure et largeur d'un programme`() {
        assertEquals(0f, layout.xOf(t0, origin = t0))
        assertEquals(120f, layout.xOf(t0 + 30 * min, origin = t0))
        assertEquals(120f, layout.widthOf(EpgCell(t0, t0 + 30 * min, "x")))
    }

    @Test fun `programme sous une heure donnée, ou aucun dans un trou`() {
        assertEquals("A2", layout.cellAt(0, t0 + 45 * min)?.title)
        assertEquals("B1", layout.cellAt(1, t0 + 10 * min)?.title)
        assertNull(layout.cellAt(1, t0 + 70 * min))
    }

    @Test fun `droite et gauche passent au programme suivant ou précédent de la chaîne`() {
        val focus = EpgFocus(row = 0, time = t0 + 10 * min)
        val right = layout.move(focus, EpgMove.RIGHT, rows = 2)
        assertEquals("A2", layout.cellAt(right.row, right.time)?.title)
        val left = layout.move(right, EpgMove.LEFT, rows = 2)
        assertEquals("A1", layout.cellAt(left.row, left.time)?.title)
    }

    @Test fun `haut et bas changent de chaîne en gardant l'heure visée`() {
        val focus = EpgFocus(row = 0, time = t0 + 40 * min) // sur A2
        val down = layout.move(focus, EpgMove.DOWN, rows = 2)
        assertEquals(1, down.row)
        assertEquals("B1", layout.cellAt(down.row, down.time)?.title)
        // De retour en haut, l'heure visée (40 min) ramène sur A2, pas sur A1.
        assertEquals("A2", layout.move(down, EpgMove.UP, rows = 2).let { layout.cellAt(it.row, it.time)?.title })
    }

    @Test fun `bords - pas de chaîne au-dessus de la première ni en dessous de la dernière`() {
        assertEquals(0, layout.move(EpgFocus(0, t0), EpgMove.UP, rows = 2).row)
        assertEquals(1, layout.move(EpgFocus(1, t0), EpgMove.DOWN, rows = 2).row)
    }

    @Test fun `après le dernier programme, droite mène au début du trou`() {
        val f = layout.move(EpgFocus(row = 1, time = t0 + 10 * min), EpgMove.RIGHT, rows = 2)
        assertEquals(t0 + 60 * min, f.time) // fin de B1 = début du trou dans le guide
    }
}
