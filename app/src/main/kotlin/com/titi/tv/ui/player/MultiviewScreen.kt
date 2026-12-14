package com.titi.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.titi.core.data.ChannelEntity
import com.titi.core.player.Multiview
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.common.ChoicePanel
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.launch

/** Une vignette : sa chaîne, son lecteur, et un message si elle n'a pas pu s'ouvrir. */
private class Tile(val channel: ChannelEntity, val player: ExoPlayer) {
    var error by mutableStateOf<String?>(null)
}

/**
 * Multi-vue : jusqu'à `maxTiles` chaînes à l'écran (1, 2 côte à côte, puis grille 2 × 2).
 * Les flèches choisissent une vignette (bordure d'accent) ; le son suit la vignette choisie.
 * OK ouvre son menu : ajouter un écran, changer de chaîne, plein écran, retirer l'écran.
 * Une vignette qui échoue affiche un message, les autres continuent. Retour quitte la multi-vue.
 */
@Composable
fun MultiviewScreen(
    first: ChannelEntity,
    candidates: List<ChannelEntity>,
    nameOf: (ChannelEntity) -> String,
    maxTiles: Int,
    newPlayer: () -> ExoPlayer,
    /** Adresse prête à lire (peut interroger le portail : fonction suspendue). */
    urlOf: suspend (ChannelEntity) -> String,
    onFullscreen: (ChannelEntity) -> Unit,
    onExit: () -> Unit,
) {
    val tiles = remember { mutableStateListOf<Tile>() }
    var selected by mutableIntStateOf(0).let { remember { it } }
    var choice by remember { mutableStateOf<Choice?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun open(c: ChannelEntity): Tile {
        val p = newPlayer()
        val tile = Tile(c, p)
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { tile.error = "Impossible d'ouvrir cette chaîne (${error.errorCodeName})" }
        })
        scope.launch {
            val url = runCatching { urlOf(c) }.getOrElse { tile.error = "Impossible d'ouvrir cette chaîne"; return@launch }
            p.setMediaItem(MediaItem.fromUri(url))
            p.prepare()
            p.playWhenReady = true
        }
        return tile
    }

    fun applyVolumes() = tiles.forEachIndexed { i, t -> t.player.volume = if (i == selected) 1f else 0f }

    LaunchedEffect(Unit) { tiles += open(first); applyVolumes() }
    DisposableEffect(Unit) { onDispose { tiles.forEach { it.player.release() } } }
    // TITI quitté (touche Accueil) : les vignettes se taisent et libèrent les connexions ; au retour, elles repartent.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> tiles.forEach { it.player.stop() }
                androidx.lifecycle.Lifecycle.Event.ON_START -> tiles.forEach { it.player.prepare(); it.player.playWhenReady = true }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BackHandler { if (choice != null) choice = null else onExit() }

    fun menu() {
        val entries = linkedMapOf<String, () -> Unit>()
        fun pickChannel(title: String, then: (ChannelEntity) -> Unit) {
            choice = Choice(title, candidates.map(nameOf), null) { l -> candidates.firstOrNull { nameOf(it) == l }?.let(then); choice = null }
        }
        if (tiles.size < maxTiles) entries["Ajouter un écran"] = { pickChannel("Ajouter un écran") { c -> tiles += open(c); selected = tiles.lastIndex; applyVolumes() } }
        else entries["Ajouter un écran (limite atteinte)"] = {
            notice = "$maxTiles écrans au plus : limite des décodeurs de la box ou des connexions du fournisseur"; choice = null
        }
        entries["Changer de chaîne"] = {
            pickChannel("Changer de chaîne") { c ->
                val old = tiles[selected]
                old.player.release()
                tiles[selected] = open(c)
                applyVolumes()
            }
        }
        entries["Plein écran"] = { choice = null; onFullscreen(tiles[selected].channel) }
        if (tiles.size > 1) entries["Retirer l'écran"] = {
            tiles.removeAt(selected).player.release()
            selected = selected.coerceAtMost(tiles.lastIndex)
            applyVolumes()
            choice = null
        }
        choice = Choice(nameOf(tiles[selected].channel), entries.keys.toList(), null) { entries[it]?.invoke() }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(choice) { if (choice == null) com.titi.tv.ui.common.requestFocusSoon(focus) }
    val (cols, rows) = Multiview.grid(tiles.size)
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || choice != null || tiles.isEmpty()) return@onKeyEvent false
            val move = when (e.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                Key.DirectionUp -> -cols
                Key.DirectionDown -> cols
                Key.DirectionCenter, Key.Enter -> { menu(); return@onKeyEvent true }
                else -> return@onKeyEvent false
            }
            selected = (selected + move).coerceIn(0, tiles.lastIndex)
            applyVolumes()
            true
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            for (r in 0 until rows) {
                Row(Modifier.weight(1f)) {
                    for (c in 0 until cols) {
                        val i = r * cols + c
                        Box(Modifier.weight(1f).padding(3.dp)) {
                            tiles.getOrNull(i)?.let { tile ->
                                Box(Modifier.fillMaxSize().border(if (i == selected) 3.dp else 0.dp, if (i == selected) TitiColors.Accent else Color.Transparent, RoundedCornerShape(6.dp))) {
                                    AndroidView(
                                        factory = { ctx -> PlayerView(ctx).apply { useController = false; isFocusable = false } },
                                        update = { it.player = tile.player },
                                        modifier = Modifier.fillMaxSize().padding(3.dp),
                                    )
                                    Text(nameOf(tile.channel), color = Color.White, fontSize = 13.sp,
                                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp).background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                                    tile.error?.let { Text(it, color = TitiColors.Error, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center).padding(16.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
        notice?.let {
            LaunchedEffect(it) { kotlinx.coroutines.delay(4_000); notice = null }
            Text(it, color = TitiColors.Text, fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp).background(TitiColors.Surface, RoundedCornerShape(8.dp)).padding(12.dp))
        }
        choice?.let { ChoicePanel(it, Modifier.align(Alignment.CenterEnd)) }
    }
}
