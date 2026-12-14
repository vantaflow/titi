package com.titi.core.data

/**
 * Quand recharger les films et séries d'une liste.
 * Le catalogue est gros (plus de 200 000 titres chez certains fournisseurs) : le relire à chaque lancement occupait
 * la box une bonne minute et ralentissait le zapping. On le relit donc au plus une fois par jour,
 * ou plus tôt quand les listes changent sur le site (l'appelant oublie alors la date du dernier chargement).
 */
object VodRefresh {
    /** Intervalle entre deux chargements automatiques. */
    const val INTERVAL_MS = 24 * 3_600_000L

    /** Pause entre deux lots écrits en base, pour laisser passer les lectures du lecteur (zapping, guide). */
    const val PAUSE_BETWEEN_BATCHES_MS = 40L

    /** Vrai s'il faut recharger : jamais chargé, chargé il y a plus d'un jour, ou date dans le futur (horloge changée). */
    fun isDue(lastLoaded: Long, now: Long): Boolean =
        lastLoaded <= 0L || lastLoaded > now || now - lastLoaded >= INTERVAL_MS
}
