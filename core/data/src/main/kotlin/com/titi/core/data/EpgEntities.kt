package com.titi.core.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Une source de guide TV (fichier XMLTV) rattachée à une liste. Plus `priority` est petit, plus elle passe avant :
 * si deux sources donnent les programmes d'une même chaîne, ceux de la source prioritaire sont affichés.
 * `shiftMinutes` décale toutes les heures de la source (fournisseur mal réglé) ; `keepDays` : jours passés gardés.
 */
@Entity(tableName = "epg_sources")
data class EpgSourceEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val priority: Int,
    /** Adresse du guide, identifiants masqués par {u} et {p} (voir Credentials). */
    val urlTemplate: String = "",
    val shiftMinutes: Int = 0,
    val keepDays: Int = 2,
    val lastUpdate: Long = 0,
)

/** Un programme du guide. `epgChannelId` = l'identifiant tvg-id de la chaîne dans le guide. */
@Entity(tableName = "programs", indices = [Index("epgChannelId", "start"), Index("sourceId")])
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val sourceId: String,
    val epgChannelId: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String?,
)

/**
 * Guide attribué à la main à une chaîne (quand son tvg-id manque ou est faux). Clé : liste + nom de la chaîne,
 * car les chaînes sont recréées à chaque mise à jour de la liste : l'attribution survit ainsi aux mises à jour.
 */
@Entity(tableName = "epg_overrides", primaryKeys = ["playlistId", "channelName"])
data class EpgOverrideEntity(val playlistId: String, val channelName: String, val epgChannelId: String)
