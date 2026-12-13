package com.titi.core.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Règles des enregistrements et des rappels, sans base ni horloge (testables directement). */
object PlannerRules {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    /** Enregistrement lancé maintenant : 1 h, ou jusqu'à la fin du programme en cours s'il est connu. */
    fun instant(now: Long, programEnd: Long?, untilEnd: Boolean): Pair<Long, Long> =
        now to (if (untilEnd && programEnd != null && programEnd > now) programEnd else now + HOUR)

    /** Enregistrement d'un programme futur, marges comprises (minutes avant le début, après la fin). */
    fun scheduled(start: Long, end: Long, marginBeforeMin: Int, marginAfterMin: Int): Pair<Long, Long> =
        start - marginBeforeMin * 60_000L to end + marginAfterMin * 60_000L

    /** Prochaine occurrence d'un enregistrement répété, après `now` ; null sans répétition. */
    fun next(r: RecordingEntity, now: Long): Pair<Long, Long>? {
        val step = when (r.repeat) { Repeat.NONE -> return null; Repeat.DAILY -> DAY; Repeat.WEEKLY -> 7 * DAY }
        // Toujours au moins une occurrence plus loin (un enregistrement fini en avance ne repart pas aussitôt).
        var start = r.start
        var end = r.end
        do { start += step; end += step } while (end <= now)
        return start to end
    }

    fun reminderAt(programStart: Long, minutesBefore: Int): Long = programStart - minutesBefore * 60_000L

    /** Nom de fichier : « AAAA-MM-JJ_HH-MM_Titre.ts », sans caractère interdit dans un système de fichiers. */
    fun fileName(title: String, start: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm").withZone(zone).format(Instant.ofEpochMilli(start))
        val safe = title.trim().replace(Regex("""[\\/:*?"<>|]+"""), "-").replace(Regex("""\s+"""), "_").take(60).ifEmpty { "Enregistrement" }
        return "${date}_$safe.ts"
    }
}
