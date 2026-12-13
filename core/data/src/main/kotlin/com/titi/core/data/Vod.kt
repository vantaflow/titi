package com.titi.core.data

/** Ce que l'écran propose à l'ouverture d'un film ou d'un épisode. */
enum class ResumeChoice { START, RESUME_OR_START }

/** Reprise de lecture et « Ma liste ». */
class Vod(private val db: TitiDatabase, private val clock: () -> Long = System::currentTimeMillis) {

    suspend fun savePosition(playlistId: String, itemKey: String, positionMs: Long, durationMs: Long) =
        db.vod().savePosition(PlaybackPositionEntity(playlistId, itemKey, positionMs, durationMs, clock()))

    /**
     * « Reprendre » n'est proposé qu'entre 30 secondes et 95 % de la durée : avant, autant repartir du début ;
     * après, le film est considéré comme vu.
     */
    suspend fun resumeChoice(playlistId: String, itemKey: String): Pair<ResumeChoice, Long> {
        val p = db.vod().position(playlistId, itemKey) ?: return ResumeChoice.START to 0L
        val watchedEnough = p.positionMs >= MIN_RESUME_MS
        val notFinished = p.durationMs <= 0 || p.positionMs < p.durationMs * FINISHED_RATIO
        return if (watchedEnough && notFinished) ResumeChoice.RESUME_OR_START to p.positionMs else ResumeChoice.START to 0L
    }

    suspend fun toggleMyList(kind: String, playlistId: String, itemKey: String, title: String): Boolean {
        val inList = db.vod().myList(kind).any { it.playlistId == playlistId && it.itemKey == itemKey }
        if (inList) db.vod().removeFromMyList(kind, playlistId, itemKey)
        else db.vod().addToMyList(MyListEntity(kind, playlistId, itemKey, title, clock()))
        return !inList
    }

    suspend fun inMyList(kind: String, playlistId: String, itemKey: String): Boolean =
        db.vod().myList(kind).any { it.playlistId == playlistId && it.itemKey == itemKey }

    companion object {
        const val MIN_RESUME_MS = 30_000L
        const val FINISHED_RATIO = 0.95
    }
}
