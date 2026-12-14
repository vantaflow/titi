package com.titi.core.data

import androidx.room.withTransaction
import com.titi.core.parse.Credentials
import com.titi.core.parse.M3uEntry
import com.titi.core.parse.M3uParser
import com.titi.core.parse.Separators
import com.titi.core.parse.XtreamChannel
import com.titi.core.parse.XtreamClient
import com.titi.core.parse.XtreamException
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

    /** Importe une liste M3U lue depuis `source`. */
    suspend fun importM3u(
        playlistId: String,
        source: BufferedSource,
        credentials: Credentials,
        now: Long,
        afterBatch: suspend (written: Int) -> Unit = {},
    ): ImportResult = importChannels(playlistId, now, afterBatch) { generation ->
        M3uParser.entries(source).filterNot { Separators.isSeparator(it.name) }
            .mapIndexed { i, entry -> entry.toChannel(playlistId, generation, i, credentials) }
    }

    /** Importe le direct d'un compte Xtream (catégories puis chaînes). */
    suspend fun importXtream(
        playlistId: String,
        client: XtreamClient,
        now: Long,
        afterBatch: suspend (written: Int) -> Unit = {},
    ): ImportResult = importChannels(playlistId, now, afterBatch) { generation ->
        // Un compte refusé répond quand même « 200 » avec auth=0 : on vérifie d'abord, sinon rien de sensé n'arriverait.
        if (!client.account().authorized) throw XtreamException("identifiants refusés par le fournisseur")
        val groups = client.liveCategories().associate { it.id to it.name }
        client.liveStreamSequence().filterNot { Separators.isSeparator(it.name) }
            .mapIndexed { i, ch -> ch.toChannel(playlistId, generation, i, groups[ch.categoryId], client) }
    }

    /**
     * Importe les chaînes d'un portail Stalker. L'adresse gardée est « stalker:<cmd> » : le vrai lien, souvent
     * temporaire, est demandé au portail au moment de la lecture (create_link).
     */
    suspend fun importStalker(
        playlistId: String,
        client: com.titi.core.parse.StalkerClient,
        now: Long,
        afterBatch: suspend (written: Int) -> Unit = {},
    ): ImportResult = importChannels(playlistId, now, afterBatch) { generation ->
        client.channels().asSequence().filterNot { Separators.isSeparator(it.name) }.mapIndexed { i, ch ->
            ChannelEntity(
                playlistId = playlistId, generation = generation, position = i, name = ch.name, groupName = ch.genre ?: NO_GROUP,
                number = ch.number, urlTemplate = STALKER_PREFIX + ch.cmd, tvgId = null, logo = ch.logo,
                catchupMode = null, catchupDays = 0,
            )
        }
    }

    /**
     * Films puis séries d'un compte Xtream, chargés APRÈS les chaînes (un catalogue de VOD peut compter des dizaines
     * de milliers de titres : les chaînes ne doivent pas l'attendre). Même principe de version de secours que les
     * chaînes : la nouvelle VOD ne remplace l'ancienne qu'une fois entièrement écrite.
     */
    suspend fun importXtreamVod(playlistId: String, client: XtreamClient): ImportResult {
        val playlist = requireNotNull(db.playlists().byId(playlistId)) { "liste inconnue : $playlistId" }
        val generation = playlist.activeVodGeneration + 1
        return try {
            val count = writeVod(playlistId, generation, client)
            db.withTransaction {
                db.playlists().activateVod(playlistId, generation)
                db.vod().deleteOtherGenerations(playlistId, keep = generation)
            }
            ImportResult(count, 0)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            db.vod().deleteGeneration(playlistId, generation)
            ImportResult(0, 0, e.message ?: "erreur")
        }
    }

    /** Écrit films et séries par lots ; rend le nombre de titres écrits. */
    private suspend fun writeVod(playlistId: String, generation: Int, client: XtreamClient): Int {
        val movieCategories = client.vodCategories().associate { it.id to it.name }
        val seriesCategories = client.seriesCategories().associate { it.id to it.name }
        val movies = client.movieSequence().map { m ->
            VodEntity(playlistId = playlistId, generation = generation, kind = "MOVIE", itemId = m.streamId, name = m.name,
                category = movieCategories[m.categoryId] ?: NO_GROUP, year = m.year, poster = m.poster, rating = m.rating,
                urlTemplate = client.movieUrlTemplate(m.streamId, m.extension), addedAt = m.added?.times(1_000))
        }
        val series = client.seriesSequence().map { s ->
            VodEntity(playlistId = playlistId, generation = generation, kind = "SERIES", itemId = s.seriesId, name = s.name,
                category = seriesCategories[s.categoryId] ?: NO_GROUP, year = null, poster = s.cover, rating = s.rating,
                urlTemplate = "", addedAt = null)
        }
        var count = 0
        for (chunk in (movies + series).chunked(BATCH_SIZE)) {
            db.withTransaction { db.vod().insertAll(chunk) }
            count += chunk.size
            // Petite pause : le lecteur peut lire la base entre deux lots (zapping et guide restent fluides).
            kotlinx.coroutines.delay(VodRefresh.PAUSE_BETWEEN_BATCHES_MS)
        }
        return count
    }

    /**
     * Cœur de l'import, commun à tous les types de sources : écrit les chaînes de `channels` par lots sous une
     * nouvelle génération, puis l'active (ou l'efface en cas d'erreur).
     */
    private suspend fun importChannels(
        playlistId: String,
        now: Long,
        afterBatch: suspend (written: Int) -> Unit,
        channels: (generation: Int) -> Sequence<ChannelEntity>,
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
            afterBatch(count)
        }

        return try {
            for (channel in channels(generation)) {
                batch += channel
                count++
                if (batch.size == BATCH_SIZE) flush()
            }
            flush()
            db.withTransaction {
                // Dates d'ajout et de modification (tris « par date d'ajout » et « par dernière modification »).
                db.organize().recordChanges(playlistId, oldGeneration = playlist.activeGeneration, newGeneration = generation, now = now)
                db.organize().recordFirstSeen(playlistId, generation, now)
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
        catchupSource = attributes["catchup-source"]?.takeIf { it.isNotBlank() }?.let(credentials::mask),
    )

    private fun XtreamChannel.toChannel(playlistId: String, generation: Int, position: Int, group: String?, client: XtreamClient) =
        ChannelEntity(
            playlistId = playlistId,
            generation = generation,
            position = position,
            name = name,
            groupName = group ?: NO_GROUP,
            number = number,
            urlTemplate = client.liveUrlTemplate(streamId),
            tvgId = epgId,
            logo = logo,
            catchupMode = if (archiveDays > 0) "xc" else null,
            catchupDays = archiveDays,
        )

    companion object {
        const val BATCH_SIZE = 2_000
        const val NO_GROUP = "Sans groupe"
        /** Début de l'adresse d'une chaîne de portail Stalker (lien demandé à la lecture). */
        const val STALKER_PREFIX = "stalker:"
    }
}
