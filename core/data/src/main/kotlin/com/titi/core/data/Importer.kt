package com.titi.core.data

import androidx.room.withTransaction
import com.titi.core.parse.Credentials
import com.titi.core.parse.M3uEntry
import com.titi.core.parse.M3uParser
import okio.BufferedSource

/** Bilan d'un import : nombre de chaînes et de lots écrits, ou message d'erreur. */
data class ImportResult(val channels: Int, val batches: Int, val error: String? = null)

/**
 * Écrit les chaînes d'une source dans la base, par lots de BATCH_SIZE.
 *
 * Les chaînes sont écrites sous un nouveau numéro de version (« génération ») :
 * - premier import : cette version est affichée tout de suite, les chaînes apparaissent au fil de l'import ;
 * - mise à jour : l'ancienne version reste affichée jusqu'à la fin ; en cas d'erreur, la nouvelle est effacée
 *   et l'ancienne reste utilisable.
 */
class Importer(private val db: TitiDatabase) {

    suspend fun importM3u(
        playlistId: String,
        source: BufferedSource,
        credentials: Credentials,
        now: Long,
        afterBatch: suspend () -> Unit = {},
    ): ImportResult {
        val playlist = requireNotNull(db.playlists().byId(playlistId)) { "liste inconnue : $playlistId" }
        val generation = playlist.activeGeneration + 1
        val firstImport = playlist.activeGeneration == 0
        if (firstImport) db.playlists().activate(playlistId, generation, now)

        var count = 0
        var batches = 0
        val batch = ArrayList<ChannelEntity>(BATCH_SIZE)
        suspend fun flush() {
            if (batch.isEmpty()) return
            db.withTransaction { db.channels().insertAll(batch) }
            batch.clear()
            batches++
            afterBatch()
        }

        return try {
            for (entry in M3uParser.entries(source)) {
                batch += entry.toChannel(playlistId, generation, position = count++, credentials)
                if (batch.size == BATCH_SIZE) flush()
            }
            flush()
            db.withTransaction {
                db.playlists().activate(playlistId, generation, now)
                db.channels().deleteOtherGenerations(playlistId, keep = generation)
            }
            ImportResult(count, batches)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            db.withTransaction {
                db.channels().deleteGeneration(playlistId, generation)
                if (firstImport) db.playlists().activate(playlistId, 0, now)
                db.playlists().setError(playlistId, e.message ?: "erreur de lecture de la liste")
            }
            ImportResult(count, batches, error = e.message ?: "erreur")
        }
    }

    private fun M3uEntry.toChannel(playlistId: String, generation: Int, position: Int, credentials: Credentials) = ChannelEntity(
        playlistId = playlistId,
        generation = generation,
        position = position,
        name = name,
        groupName = group ?: NO_GROUP,
        number = attributes["tvg-chno"]?.toIntOrNull(),
        urlTemplate = credentials.mask(url),
        tvgId = tvgId,
        logo = logo,
        catchupMode = attributes["catchup"]?.takeIf { it.isNotBlank() },
        catchupDays = attributes["catchup-days"]?.toIntOrNull() ?: 0,
    )

    companion object {
        const val BATCH_SIZE = 2_000
        const val NO_GROUP = "Sans groupe"
    }
}
