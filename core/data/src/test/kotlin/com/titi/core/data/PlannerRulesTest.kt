package com.titi.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlannerRulesTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    @Test fun `un enregistrement immédiat dure une heure sans programme connu`() {
        assertEquals(now to now + hour, PlannerRules.instant(now, programEnd = null, untilEnd = false))
    }

    @Test fun `jusqu'à la fin du programme s'arrête à sa fin`() {
        assertEquals(now to now + 20 * min, PlannerRules.instant(now, programEnd = now + 20 * min, untilEnd = true))
    }

    @Test fun `jusqu'à la fin sans programme connu revient à une heure`() {
        assertEquals(now to now + hour, PlannerRules.instant(now, programEnd = null, untilEnd = true))
    }

    @Test fun `les marges élargissent un enregistrement programmé`() {
        assertEquals(now + hour - 2 * min to now + 2 * hour + 5 * min, PlannerRules.scheduled(now + hour, now + 2 * hour, marginBeforeMin = 2, marginAfterMin = 5))
    }

    @Test fun `une répétition quotidienne passée reprend le lendemain à la même heure`() {
        val r = rec(start = now - hour, end = now - 30 * min, repeat = Repeat.DAILY)
        assertEquals(now - hour + day to now - 30 * min + day, PlannerRules.next(r, now))
    }

    @Test fun `un enregistrement répété fini avant l'heure reprend à l'occurrence suivante`() {
        val r = rec(start = now - 10 * min, end = now + 50 * min, repeat = Repeat.DAILY)
        assertEquals(now - 10 * min + day, PlannerRules.next(r, now)?.first)
    }

    @Test fun `une répétition hebdomadaire saute de sept jours`() {
        val r = rec(start = now - hour, end = now - 30 * min, repeat = Repeat.WEEKLY)
        assertEquals(now - hour + 7 * day, PlannerRules.next(r, now)?.first)
    }

    @Test fun `sans répétition un enregistrement terminé n'a pas de suite`() {
        assertNull(PlannerRules.next(rec(start = now - hour, end = now - 30 * min, repeat = Repeat.NONE), now))
    }

    @Test fun `le rappel sonne N minutes avant le programme`() {
        assertEquals(now + hour - 5 * min, PlannerRules.reminderAt(now + hour, minutesBefore = 5))
    }

    @Test fun `un nom de fichier ne garde que des caractères sûrs`() {
        val start = java.time.Instant.parse("2027-01-15T20:00:00Z").toEpochMilli()
        assertEquals("2027-01-15_20-00_Match_PSG-OM.ts", PlannerRules.fileName("Match PSG/OM", start, java.time.ZoneOffset.UTC))
    }

    private fun rec(start: Long, end: Long, repeat: Repeat) = RecordingEntity(
        id = "r", playlistId = "p", channelName = "C", title = "T", start = start, end = end, repeat = repeat, state = RecordingState.DONE,
    )
}
