package com.titi.core.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Une liste (source) de la télé. Ses identifiants ne sont PAS ici en clair : `sealedSecret` est chiffré par le
 * Keystore de la box (voir l'appli). `activeGeneration` désigne la version des chaînes affichée : pendant une mise
 * à jour, la nouvelle version s'écrit à côté et ne remplace l'ancienne qu'à la fin, si tout s'est bien passé.
 */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** M3U, XTREAM ou STALKER. */
    val kind: String,
    val position: Int,
    val enabled: Boolean = true,
    val sealedSecret: ByteArray,
    val activeGeneration: Int = 0,
    /** Version affichée des films et séries : ils se chargent après les chaînes, à part (voir Importer.importXtreamVod). */
    val activeVodGeneration: Int = 0,
    val lastUpdate: Long = 0,
    /** Dernière erreur de mise à jour, affichée à la personne ; null si la dernière a réussi. */
    val lastError: String? = null,
)

/**
 * Une chaîne. `urlTemplate` est l'adresse du flux avec {u} et {p} à la place des identifiants (voir Credentials).
 * `generation` : version de la liste à laquelle elle appartient.
 */
@Entity(
    tableName = "channels",
    indices = [Index("playlistId", "generation", "groupName"), Index("playlistId", "generation", "position")],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val playlistId: String,
    val generation: Int,
    /** Ordre dans la liste du fournisseur. */
    val position: Int,
    val name: String,
    val groupName: String,
    val number: Int?,
    val urlTemplate: String,
    val tvgId: String?,
    val logo: String?,
    /** Mode de replay (xc, default, append, shift, flussonic) ou null sans replay. */
    val catchupMode: String?,
    val catchupDays: Int,
    /** Modèle d'adresse du replay donné par la liste (attribut catchup-source), s'il y en a un. */
    val catchupSource: String? = null,
)
