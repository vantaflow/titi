package com.titi.core.model

/** Numéros de version de TITI. */
object AppVersion {
    /**
     * Code de version Android d'un numéro « majeur.mineur.correctif » : majeur × 10 000 + mineur × 100 + correctif.
     * Mineur et correctif vont de 0 à 99, sinon deux versions pourraient avoir le même code.
     * Sert à savoir si une version proposée au téléchargement est plus récente que celle installée.
     */
    fun codeOf(versionName: String): Int {
        val parts = versionName.trim().split(".").map { it.toIntOrNull() }
        require(parts.size == 3 && parts.all { it != null }) { "Version attendue : x.y.z (reçu « $versionName »)" }
        val (major, minor, patch) = parts.map { it!! }
        require(minor in 0..99 && patch in 0..99) { "Mineur et correctif doivent aller de 0 à 99 (reçu « $versionName »)" }
        return major * 10_000 + minor * 100 + patch
    }
}
