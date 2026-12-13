package com.titi.core.data

import androidx.room.withTransaction
import com.titi.core.parse.XmltvParser
import com.titi.core.parse.XmltvProgram
import java.io.InputStream

/**
 * Écrit un guide XMLTV dans la base, par lots, pour une source donnée.
 * Le guide précédent de la source est remplacé ; le décalage horaire de la source est appliqué ;
 * les programmes terminés depuis plus de `keepDays` jours ne sont pas gardés.
 */
class EpgImporter(private val db: TitiDatabase) {

    suspend fun import(sourceId: String, input: InputStream, now: Long): Int {
        val source = requireNotNull(db.epg().source(sourceId)) { "source de guide inconnue : $sourceId" }
        val shift = source.shiftMinutes * 60_000L
        val oldest = now - source.keepDays * DAY

        // Le guide est lu élément par élément ; chaque lot plein est écrit aussitôt, puis oublié :
        // la mémoire utilisée ne dépend pas de la taille du guide.
        val batch = ArrayList<ProgramEntity>(BATCH_SIZE)
        suspend fun flush() {
            if (batch.isEmpty()) return
            db.withTransaction { db.epg().insertPrograms(batch) }
            batch.clear()
        }
        var count = 0
        db.epg().clearSource(sourceId)
        for (p in XmltvParser.items(input)) {
            if (p !is XmltvProgram || p.stop + shift < oldest) continue
            batch += ProgramEntity(sourceId = sourceId, epgChannelId = p.channelId, start = p.start + shift, stop = p.stop + shift, title = p.title, description = p.description)
            count++
            if (batch.size == BATCH_SIZE) flush()
        }
        flush()
        db.epg().upsertSource(source.copy(lastUpdate = now))
        return count
    }

    companion object {
        const val BATCH_SIZE = 5_000
        const val DAY = 86_400_000L
    }
}
