package com.titi.core.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/** Ce que l'écran affiche de la lecture. */
sealed interface PlaybackStatus {
    data object Loading : PlaybackStatus
    data object Playing : PlaybackStatus
    /** Le flux est tombé : nouvel essai prévu. */
    data class Retrying(val attempt: Int) : PlaybackStatus
    /** Abandon après plusieurs essais : message à afficher. */
    data class Failed(val reason: String) : PlaybackStatus
}

/**
 * Lecteur du direct au-dessus de Media3 ExoPlayer. `play(url)` lance une chaîne (adresse complète, identifiants
 * remis) ; en cas de panne, TITI réessaie selon RetryPolicy avant d'abandonner.
 * Tampon court au démarrage : une chaîne doit s'afficher vite quand on zappe.
 */
class LivePlayer(context: Context, http: OkHttpClient, private val scope: CoroutineScope) {
    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(http)))
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Démarrer dès 1 s de vidéo en mémoire (zapping rapide) ; reprendre après une coupure dès 2 s.
                .setBufferDurationsMs(15_000, 50_000, 1_000, 2_000)
                .build(),
        )
        .build()

    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    private val retry = RetryPolicy()
    private var currentUrl: String? = null
    private var retryJob: Job? = null

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    retry.reset()
                    _status.value = PlaybackStatus.Playing
                }
            }

            override fun onPlayerError(error: PlaybackException) = onFailure(error.errorCodeName)
        })
    }

    fun play(url: String) {
        retryJob?.cancel()
        retry.reset()
        currentUrl = url
        start(url)
    }

    /** Lance un film ou un épisode à partir de `startMs` (reprise). */
    fun playAt(url: String, startMs: Long) {
        play(url)
        if (startMs > 0) exo.seekTo(startMs)
    }

    fun stop() {
        retryJob?.cancel()
        exo.stop()
    }

    fun release() {
        retryJob?.cancel()
        exo.release()
    }

    private fun start(url: String) {
        _status.value = PlaybackStatus.Loading
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun onFailure(reason: String) {
        val url = currentUrl ?: return
        val wait = retry.nextDelay()
        if (wait == null) {
            _status.value = PlaybackStatus.Failed(reason)
            return
        }
        _status.value = PlaybackStatus.Retrying(attempt = (_status.value as? PlaybackStatus.Retrying)?.attempt?.plus(1) ?: 1)
        retryJob = scope.launch {
            delay(wait)
            if (currentUrl == url) start(url)
        }
    }
}
