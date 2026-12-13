package com.titi.core.data

import androidx.room.withTransaction

/** Réglages du suivi : délais avant de compter une chaîne comme regardée, nombre de récents, jours d'historique. */
data class WatchSettings(
    val recentDelayMs: Long = 10_000,
    val recentCount: Int = 10,
    val historyDelayMs: Long = 30_000,
    val historyDays: Int = 7,
)

/**
 * Appelé quand la personne quitte une chaîne, avec le temps passé dessus.
 * Au-delà des délais réglés, la chaîne entre dans les récents et dans l'historique ; le temps passé s'ajoute
 * toujours à son temps de visionnage (tri « par temps de visionnage »).
 */
class WatchTracker(private val db: TitiDatabase, private val settings: () -> WatchSettings) {

    suspend fun onWatched(channel: ChannelEntity, watchedMs: Long, now: Long) = db.withTransaction {
        val s = settings()
        db.organize().addWatchTime(channel.playlistId, channel.name, watchedMs)
        if (watchedMs >= s.recentDelayMs) {
            db.history().touchRecent(RecentEntity(channel.playlistId, channel.name, now))
            db.history().trimRecents(s.recentCount)
        }
        if (watchedMs >= s.historyDelayMs) db.history().addHistory(HistoryEntity(playlistId = channel.playlistId, channelName = channel.name, watchedAt = now))
        db.history().deleteHistoryBefore(now - s.historyDays * 86_400_000L)
    }
}
