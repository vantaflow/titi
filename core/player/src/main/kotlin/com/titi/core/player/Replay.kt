package com.titi.core.player

/**
 * Règles du replay (catch-up), sans dépendance à l'écran :
 * - un programme se revoit s'il a commencé et reste dans la fenêtre annoncée par la chaîne (catchup-days, 1 jour
 *   si rien n'est annoncé) ;
 * - reculer ou avancer donne le nouvel instant regardé ; arriver à moins de 10 s du direct rend null (retour au direct).
 */
object Replay {
    const val DAY = 86_400_000L
    private const val LIVE_MARGIN = 10_000L

    fun canReplay(mode: String?, days: Int, start: Long, now: Long): Boolean =
        mode != null && start < now && start >= oldest(days, now)

    fun seek(watched: Long, delta: Long, now: Long, days: Int): Long? {
        val target = watched + delta
        if (target >= now - LIVE_MARGIN) return null
        return maxOf(target, oldest(days, now))
    }

    /** Instant le plus ancien que la chaîne permet de revoir. */
    fun oldest(days: Int, now: Long): Long = now - maxOf(days, 1) * DAY
}
