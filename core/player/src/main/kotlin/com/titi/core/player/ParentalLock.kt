package com.titi.core.player

import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Durée pendant laquelle les chaînes bloquées restent ouvertes après le PIN. */
enum class UnlockDuration(val label: String, val ms: Long?) {
    MIN_10("10 min", 10 * 60_000L), MIN_30("30 min", 30 * 60_000L), HOUR_1("1 h", 3_600_000L), HOUR_2("2 h", 7_200_000L),
    UNTIL_RESTART("Jusqu'au prochain lancement", null), UNTIL_UNBLOCKED_CHANNEL("Jusqu'à une chaîne non bloquée", null),
}

/**
 * Verrou parental de la session : une chaîne (ou un groupe) bloquée demande le PIN, sauf pendant la durée de
 * déblocage choisie. « Jusqu'à une chaîne non bloquée » referme dès qu'on regarde une chaîne libre.
 */
class ParentalLock(var duration: UnlockDuration) {
    private var unlockedAt: Long? = null

    fun needsPin(blocked: Boolean, now: Long): Boolean {
        if (!blocked) return false
        val at = unlockedAt ?: return true
        val limit = duration.ms ?: return false
        return now - at >= limit
    }

    fun unlocked(now: Long) { unlockedAt = now }

    /** À chaque chaîne regardée : une chaîne libre referme le déblocage « jusqu'à une chaîne non bloquée ». */
    fun watched(blocked: Boolean) {
        if (!blocked && duration == UnlockDuration.UNTIL_UNBLOCKED_CHANNEL) unlockedAt = null
    }

    fun lock() { unlockedAt = null }
}

/** Empreinte du PIN (PBKDF2-SHA256, sel aléatoire) : le PIN lui-même n'est jamais gardé. Format « sel:empreinte ». */
object Pin {
    fun hash(pin: String, salt: String = java.util.UUID.randomUUID().toString()): String {
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt.toByteArray(), 20_000, 256)).encoded
        return "$salt:" + key.joinToString("") { "%02x".format(it) }
    }

    fun matches(pin: String, stored: String?): Boolean {
        val salt = stored?.substringBefore(':', "") ?: return false
        if (salt.isEmpty()) return false
        return MessageDigest.isEqual(hash(pin, salt).toByteArray(), stored.toByteArray())
    }
}
