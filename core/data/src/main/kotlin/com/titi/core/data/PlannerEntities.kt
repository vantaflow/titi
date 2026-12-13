package com.titi.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Répétition d'un enregistrement programmé. */
enum class Repeat(val label: String) { NONE("Une seule fois"), DAILY("Tous les jours"), WEEKLY("Toutes les semaines") }

/** État d'un enregistrement. */
enum class RecordingState { SCHEDULED, RECORDING, DONE, FAILED, CANCELED }

/**
 * Un enregistrement : chaîne (liste + nom), titre, début et fin (marges comprises), répétition, état, et le fichier
 * écrit (chemin local ou « smb://serveur/partage/fichier »). `note` explique un échec ou une bascule sur le stockage local.
 */
@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val channelName: String,
    val title: String,
    val start: Long,
    val end: Long,
    val repeat: Repeat = Repeat.NONE,
    val state: RecordingState = RecordingState.SCHEDULED,
    val file: String? = null,
    val bytes: Long = 0,
    val note: String? = null,
)

/** Un rappel : chaîne, programme (titre, début), heure de la fenêtre. */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val channelName: String,
    val title: String,
    val programStart: Long,
    val remindAt: Long,
)
