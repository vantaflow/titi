package com.titi.core.model

/**
 * Masquage avant journalisation. Les adresses des listes et des flux contiennent souvent l'utilisateur et le mot de
 * passe du fournisseur : aucune ne doit apparaître en clair dans un journal (Logcat, rapport d'erreur).
 */
object Redact {
    private val URL = Regex("""\b(https?|rtmps?|rtsp|udp|rtp|mms)://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

    /** Remplace chaque adresse par son schéma suivi de trois étoiles (ex. « http », deux-points, deux barres, « *** »). */
    fun urls(message: String): String = URL.replace(message) { "${it.groupValues[1]}://***" }
}
