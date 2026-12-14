package com.titi.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.core.data.ChannelEntity
import com.titi.core.player.AspectMode
import com.titi.core.player.Tracks
import com.titi.feature.epg.EpgCell
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.delay

/** Format d'image sur la vue vidéo : normal (entière), plein (étirée), zoom (rognée), réduit (85 %). */
internal fun applyAspect(view: PlayerView, mode: AspectMode) {
    view.resizeMode = when (mode) {
        AspectMode.FULL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val scale = if (mode == AspectMode.REDUCED) 0.85f else 1f
    view.scaleX = scale
    view.scaleY = scale
}

/**
 * Choix d'une case du guide : programme passé et revoyable → replay depuis son début ; sinon la chaîne en direct.
 */
internal fun pickFromGuide(channel: ChannelEntity, cell: EpgCell?, actions: PlayerActions, zap: () -> Unit) {
    val now = System.currentTimeMillis()
    if (cell != null && cell.end <= now && actions.canReplay(channel, cell.start)) {
        actions.replay(channel, cell.start)
    } else {
        zap()
        if (actions.replayStart != null) actions.goLive()
    }
}

/** Bandeau « Replay » en haut à droite : l'heure regardée, et comment revenir au direct. */
@Composable
internal fun ReplayBadge(watchedAt: () -> Long, modifier: Modifier) {
    var at by remember { mutableLongStateOf(watchedAt()) }
    LaunchedEffect(Unit) { while (true) { at = watchedAt(); delay(1_000) } }
    Column(modifier.padding(24.dp).background(Color(0xCC0E1116), RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Replay  ·  ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date(at))}", color = TitiColors.Accent, fontSize = 16.sp)
        Text("Retour : revenir au direct", color = TitiColors.TextMuted, fontSize = 12.sp)
    }
}

/**
 * Panneau d'options du lecteur (touche Menu ou tuile « Options »), à droite de l'écran :
 * pistes audio, sous-titres, pistes vidéo, format d'image, minuterie, replay, favoris, lecteur externe.
 * Chaque entrée ouvre un choix (`open`) dans le panneau de choix commun.
 */
@Composable
internal fun OptionsPanel(
    channel: ChannelEntity,
    program: EpgCell?,
    exo: Player,
    actions: PlayerActions,
    replaying: Boolean,
    open: (Choice?) -> Unit,
    close: () -> Unit,
    modifier: Modifier,
    /** Vrai pendant qu'un choix (pistes, format…) est ouvert par-dessus : le focus revient ici quand il se ferme. */
    covered: Boolean = false,
) {
    val allEntries = buildList<Pair<String, () -> Unit>> {
        add("Pistes audio" to {
            val opts = Tracks.options(exo, C.TRACK_TYPE_AUDIO)
            open(Choice("Pistes audio", opts.map { it.label }.ifEmpty { listOf("Aucune autre piste") }, opts.firstOrNull { it.selected }?.label) { l ->
                opts.firstOrNull { it.label == l }?.let { Tracks.select(exo, C.TRACK_TYPE_AUDIO, it) }; open(null); close()
            })
        })
        add("Sous-titres" to {
            val opts = Tracks.options(exo, C.TRACK_TYPE_TEXT)
            val off = exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) || opts.none { it.selected }
            open(Choice("Sous-titres", listOf("Aucun") + opts.map { it.label }, if (off) "Aucun" else opts.first { it.selected }.label) { l ->
                if (l == "Aucun") Tracks.setSubtitlesOff(exo, true) else opts.firstOrNull { it.label == l }?.let { Tracks.select(exo, C.TRACK_TYPE_TEXT, it) }
                open(null); close()
            })
        })
        add("Pistes vidéo" to {
            val opts = Tracks.options(exo, C.TRACK_TYPE_VIDEO)
            open(Choice("Pistes vidéo", opts.map { it.label }.ifEmpty { listOf("Une seule piste") }, opts.firstOrNull { it.selected }?.label) { l ->
                opts.firstOrNull { it.label == l }?.let { Tracks.select(exo, C.TRACK_TYPE_VIDEO, it) }; open(null); close()
            })
        })
        add("Format d'image" to {
            val modes = AspectMode.entries
            val labels = modes.map { it.label } + modes.map { "${it.label} — toutes les chaînes" }
            open(Choice("Format d'image", labels, actions.aspectOf(channel).label) { l ->
                val all = l.endsWith("toutes les chaînes")
                val mode = modes.first { l.startsWith(it.label) }
                actions.setAspect(if (all) null else channel, mode); open(null); close()
            })
        })
        add("Minuterie de sommeil" + (actions.sleepLeft()?.let { " (reste $it min)" } ?: "") to {
            val steps = listOf(15, 30, 60, 90, 120)
            open(Choice("Minuterie de sommeil", listOf("Arrêt") + steps.map { "$it min" }, if (actions.sleepLeft() == null) "Arrêt" else null) { l ->
                actions.sleepIn(if (l == "Arrêt") 0 else l.removeSuffix(" min").toInt()); open(null); close()
            })
        })
        program?.takeIf { actions.canReplay(channel, it.start) }?.let { p ->
            add("Redémarrer le programme" to { actions.replay(channel, p.start); close() })
        }
        if (replaying) add("Revenir au direct" to { actions.goLive(); close() })
        if (actions.isRecording(channel)) {
            add("Arrêter l'enregistrement" to { actions.stopRecording(channel); close() })
        } else {
            add("Enregistrer 1 heure" to { actions.recordNow(channel, null, program?.title ?: channel.name); close() })
            program?.takeIf { it.end > System.currentTimeMillis() }?.let { p ->
                add("Enregistrer jusqu'à la fin du programme" to { actions.recordNow(channel, p.end, p.title); close() })
            }
        }
        add("Multi-vue" to { close(); actions.openMultiview() })
        add("Image dans l'image" to { close(); actions.pictureInPicture() })
        add((if (actions.isFavorite(channel)) "Retirer des favoris" else "Ajouter aux favoris") to { actions.toggleFavorite(channel); close() })
        add("Ouvrir dans un lecteur externe" to { actions.openExternal(); close() })
    }
    // Ordre et boutons cachés choisis dans Réglages › Télécommande.
    val entries = allEntries
        .filter { panelKeyOf(it.first) !in actions.panelHidden }
        .sortedBy { e -> actions.panelOrder.indexOf(panelKeyOf(e.first)).let { if (it < 0) Int.MAX_VALUE else it } }
    val first = remember { FocusRequester() }
    LaunchedEffect(covered) { if (!covered) com.titi.tv.ui.common.requestFocusSoon(first) }
    Column(modifier.fillMaxHeight().width(360.dp).background(TitiColors.Surface).padding(vertical = 28.dp, horizontal = 14.dp)) {
        Text("Options", color = TitiColors.Text, fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp, bottom = 18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(entries.size) { i ->
                val (label, action) = entries[i]
                Surface(
                    onClick = action,
                    modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent, focusedContainerColor = TitiColors.Text,
                        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
                    ),
                ) { Text(label, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) }
            }
        }
    }
}

/** Boutons du panneau d'options (clé stable → nom affiché dans les réglages), dans l'ordre d'origine. */
val PANEL_BUTTONS: List<Pair<String, String>> = listOf(
    "AUDIO" to "Pistes audio", "SUBS" to "Sous-titres", "VIDEO" to "Pistes vidéo", "ASPECT" to "Format d'image",
    "SLEEP" to "Minuterie de sommeil", "RESTART" to "Redémarrer le programme", "LIVE" to "Revenir au direct",
    "RECORD" to "Enregistrer / arrêter", "MULTIVIEW" to "Multi-vue", "PIP" to "Image dans l'image",
    "FAVORITE" to "Favoris", "EXTERNAL" to "Lecteur externe",
)

/** Clé stable d'une entrée du panneau d'après son libellé (qui peut varier : « reste 12 min », « Retirer des favoris »…). */
internal fun panelKeyOf(label: String): String = when {
    label.startsWith("Pistes audio") -> "AUDIO"
    label.startsWith("Sous-titres") -> "SUBS"
    label.startsWith("Pistes vidéo") -> "VIDEO"
    label.startsWith("Format") -> "ASPECT"
    label.startsWith("Minuterie") -> "SLEEP"
    label.startsWith("Redémarrer") -> "RESTART"
    label.startsWith("Revenir au direct") -> "LIVE"
    label.contains("nregistre") -> "RECORD"
    label.startsWith("Multi-vue") -> "MULTIVIEW"
    label.startsWith("Image dans") -> "PIP"
    label.contains("favoris") -> "FAVORITE"
    else -> "EXTERNAL"
}
