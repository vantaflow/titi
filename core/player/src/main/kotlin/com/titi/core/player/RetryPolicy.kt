package com.titi.core.player

/**
 * Quand un flux tombe, TITI réessaie après 1 s, 2 s puis 4 s ; ensuite il abandonne et affiche un message.
 * `reset()` après une lecture qui a repris normalement.
 */
class RetryPolicy(private val delaysMs: List<Long> = listOf(1_000, 2_000, 4_000)) {
    private var attempt = 0

    /** Délai avant le prochain essai, ou null s'il faut abandonner. */
    fun nextDelay(): Long? = delaysMs.getOrNull(attempt)?.also { attempt++ }

    fun reset() {
        attempt = 0
    }
}
