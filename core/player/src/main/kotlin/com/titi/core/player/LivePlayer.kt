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
class LivePlayer(
    context: Context,
    http: OkHttpClient,
    private val scope: CoroutineScope,
    /** Réglages techniques (Réglages › Lecture) : tampon, décodeurs, passthrough, tunnel, AFR. */
    val settings: PlayerSettings = PlayerSettings(),
) {
    val exo: ExoPlayer = ExoPlayer.Builder(context, PlayerFactory.renderers(context, settings))
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(http)))
        .setTrackSelector(PlayerFactory.trackSelector(context, settings))
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Tampon choisi dans les réglages : petit par défaut pour zapper vite ; reprise après coupure dès 2 s.
                .setBufferDurationsMs(maxOf(15_000, settings.buffer.startMs * 2), settings.buffer.maxMs, settings.buffer.startMs, maxOf(2_000, settings.buffer.startMs))
                .build(),
        )
        .build()
        .apply {
            // AFR « doux » de Media3 : l'image s'aligne sur la fréquence de l'écran quand c'est sans coupure.
            videoChangeFrameRateStrategy = if (settings.afrLive || settings.afrVod) {
                androidx.media3.common.C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            } else {
                androidx.media3.common.C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            }
        }

    /** Adresse en cours de lecture (pour la passer à un lecteur externe). */
    val url: String? get() = currentUrl

    /** Pause ou reprise (touche Lecture/Pause). */
    fun togglePause() { exo.playWhenReady = !exo.playWhenReady }

    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    private val retry = RetryPolicy()
    private var currentUrl: String? = null
    private var retryJob: Job? = null
    /** Moment de la dernière demande de lecture (horloge depuis le démarrage), 0 une fois l'image arrivée. */
    private var playAskedAt = 0L

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    retry.reset()
                    _status.value = PlaybackStatus.Playing
                }
            }

            override fun onPlayerError(error: PlaybackException) = onFailure(error.errorCodeName)

            // Mesure du zapping : temps entre la demande de lecture et la première image affichée (adb logcat -s TITI).
            override fun onRenderedFirstFrame() {
                if (playAskedAt > 0) android.util.Log.i("TITI", "zapping : première image en ${android.os.SystemClock.elapsedRealtime() - playAskedAt} ms")
                playAskedAt = 0
            }
        })
    }

    fun play(url: String) {
        playAskedAt = android.os.SystemClock.elapsedRealtime()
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
