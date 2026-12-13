package com.titi.tv.ui.vod

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView

/**
 * Lecture d'un film ou d'un épisode en plein écran, avec la barre de lecture de Media3 (OK : pause / lecture,
 * Gauche / Droite : reculer / avancer). Retour enregistre la position (`onLeave(position, durée)`) pour la reprise.
 */
@Composable
fun VodPlayerScreen(player: Player, onEnded: () -> Unit = {}, onLeave: (positionMs: Long, durationMs: Long) -> Unit) {
    // Fin du film ou de l'épisode : l'hôte enchaîne l'épisode suivant (si l'option est active).
    androidx.compose.runtime.DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) onEnded() }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Retour : enregistre la position (reprise) puis revient à la fiche.
    BackHandler { onLeave(player.currentPosition, player.duration.coerceAtLeast(0)) }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("vod-player")) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    controllerShowTimeoutMs = 3_000
                    this.player = player
                    requestFocus()
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
