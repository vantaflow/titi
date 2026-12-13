package com.titi.tv.app

import com.titi.core.data.ChannelEntity
import com.titi.core.data.TitiDatabase
import com.titi.feature.epg.EpgCell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Programmes du guide, chargés à la demande par chaîne et gardés en mémoire (au plus MAX_ROWS chaînes).
 * La vue du guide demande les programmes d'une ligne pendant son dessin : on rend ce qu'on a (vide au début),
 * on lance la lecture en base, et `onLoaded` redemande un dessin quand elle est finie.
 */
class ProgramsCache(
    private val db: TitiDatabase,
    private val scope: CoroutineScope,
    private val channels: List<ChannelEntity>,
    private val onLoaded: () -> Unit,
) {
    private val cache = object : LinkedHashMap<Int, List<EpgCell>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<EpgCell>>?) = size > MAX_ROWS
    }
    private val loading = HashSet<Int>()

    fun programsOf(row: Int): List<EpgCell> {
        cache[row]?.let { return it }
        if (loading.add(row)) scope.launch { load(row) }
        return emptyList()
    }

    private suspend fun load(row: Int) {
        val channel = channels.getOrNull(row)
        val now = System.currentTimeMillis()
        val cells = withContext(Dispatchers.IO) {
            val epgId = channel?.let { db.epg().overrideFor(it.playlistId, it.name) ?: it.tvgId }
            if (channel == null || epgId == null) emptyList()
            else db.epg().programs(channel.playlistId, epgId, now - DAY, now + 2 * DAY).map { EpgCell(it.start, it.stop, it.title) }
        }
        cache[row] = cells
        loading.remove(row)
        onLoaded()
    }

    private companion object {
        const val MAX_ROWS = 400
        const val DAY = 86_400_000L
    }
}
