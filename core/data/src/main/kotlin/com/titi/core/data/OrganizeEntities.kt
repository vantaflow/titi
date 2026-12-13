package com.titi.core.data

import androidx.room.Entity

/** Réglages de la personne sur une chaîne : masquée, nom choisi, place choisie à la main. Clé : liste + nom d'origine. */
@Entity(tableName = "channel_prefs", primaryKeys = ["playlistId", "channelName"])
data class ChannelPrefEntity(
    val playlistId: String,
    val channelName: String,
    val hidden: Boolean = false,
    val customName: String? = null,
    val manualPosition: Int? = null,
)

/** Réglages sur un groupe de la liste : masqué, nom choisi, place choisie à la main. */
@Entity(tableName = "group_prefs", primaryKeys = ["playlistId", "groupName"])
data class GroupPrefEntity(
    val playlistId: String,
    val groupName: String,
    val hidden: Boolean = false,
    val customName: String? = null,
    val manualPosition: Int? = null,
)

/**
 * Ce qu'on sait d'une chaîne au fil du temps : première apparition, dernier changement d'adresse,
 * temps de visionnage cumulé, note (0 si inconnue).
 */
@Entity(tableName = "channel_stats", primaryKeys = ["playlistId", "channelName"])
data class ChannelStatsEntity(
    val playlistId: String,
    val channelName: String,
    val firstSeen: Long,
    val lastChanged: Long,
    val watchMs: Long = 0,
    val rating: Double = 0.0,
)
