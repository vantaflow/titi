package com.titi.core.model

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Durées de déblocage proposées après la saisie du PIN. */
enum class UnlockFor(val durationMs: Long?) {
    MINUTES_10(10 * 60_000L),
    MINUTES_30(30 * 60_000L),
    HOURS_1(60 * 60_000L),
    HOURS_2(2 * 60 * 60_000L),
    /** Jusqu'à ce que l'appli soit relancée. */
    UNTIL_RESTART(null),
    /** Jusqu'à ce que la personne regarde une chaîne qui n'est pas bloquée. */
    UNTIL_UNBLOCKED_CHANNEL(null),
}

/**
 * Contrôle parental : code PIN à 4 chiffres, chaînes et groupes bloqués, PIN demandé aussi pour les réglages (option).
 * Le PIN n'est jamais gardé en clair : seule son empreinte PBKDF2 salée l'est (`storedPin`).
 * Les chaînes et groupes bloqués sont désignés par « liste|nom ».
 * Un déblocage ne dure que le temps de cet objet (« jusqu'au redémarrage » s'arrête quand l'appli est relancée).
 */
class ParentalLock(private val clock: () -> Long = System::currentTimeMillis, storedPin: String? = null) {
    private var pinHash: String? = storedPin
    private var unlockedUntil: Long = 0
    private var unlockedUntilRestart = false
    private var unlockedUntilFreeChannel = false

    val blockedChannels = mutableSetOf<String>()
    val blockedGroups = mutableSetOf<String>()
    var pinForSettings = false

    /** Empreinte à enregistrer dans les réglages (vide tant qu'aucun PIN n'a été créé). */
    fun storedPin(): String = pinHash.orEmpty()

    /** Crée ou change le PIN. Pour changer, l'ancien est demandé. Rend false si refusé. */
    fun setPin(oldPin: String?, newPin: String): Boolean {
        if (pinHash != null && (oldPin == null || !check(oldPin))) return false
        if (!PIN_FORMAT.matches(newPin)) return false
        pinHash = hash(newPin, randomSalt())
        return true
    }

    fun check(pin: String): Boolean {
        val stored = pinHash ?: return false
        val salt = Base64.getDecoder().decode(stored.substringBefore(':'))
        return hash(pin, salt) == stored
    }

    fun isBlocked(playlistId: String, channelName: String, groupName: String) =
        "$playlistId|$channelName" in blockedChannels || "$playlistId|$groupName" in blockedGroups

    /** Faut-il demander le PIN avant de lancer cette chaîne ? */
    fun needsPin(playlistId: String, channelName: String, groupName: String) =
        pinHash != null && isBlocked(playlistId, channelName, groupName) && !isUnlocked()

    fun needsPinForSettings() = pinHash != null && pinForSettings && !isUnlocked()

    /** Vérifie le PIN et débloque pour la durée choisie. Rend false si le PIN est faux. */
    fun unlock(pin: String, duration: UnlockFor): Boolean {
        if (!check(pin)) return false
        when (duration) {
            UnlockFor.UNTIL_RESTART -> unlockedUntilRestart = true
            UnlockFor.UNTIL_UNBLOCKED_CHANNEL -> unlockedUntilFreeChannel = true
            else -> unlockedUntil = clock() + duration.durationMs!!
        }
        return true
    }

    /** À appeler à chaque changement de chaîne : une chaîne libre met fin au déblocage « jusqu'à une chaîne non bloquée ». */
    fun onChannelWatched(playlistId: String, channelName: String, groupName: String) {
        if (!isBlocked(playlistId, channelName, groupName)) unlockedUntilFreeChannel = false
    }

    private fun isUnlocked() = unlockedUntilRestart || unlockedUntilFreeChannel || clock() < unlockedUntil

    private companion object {
        val PIN_FORMAT = Regex("^\\d{4}$")
        const val ITERATIONS = 100_000

        fun randomSalt() = ByteArray(16).also(SecureRandom()::nextBytes)

        /** « sel:empreinte », tous deux en base64. */
        fun hash(pin: String, salt: ByteArray): String {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)).encoded
            val b64 = Base64.getEncoder()
            return b64.encodeToString(salt) + ":" + b64.encodeToString(key)
        }
    }
}
