package com.titi.tv.ui.player

import com.titi.tv.ui.common.byRowId
import com.titi.tv.ui.common.indexOfRowId

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import com.titi.core.player.RemoteAction
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.titi.core.data.ChannelEntity
import com.titi.core.player.LivePlayer
import com.titi.core.player.PlaybackStatus
import com.titi.core.player.Zapper
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.delay

/** Délai d'affichage du panneau d'infos après un changement de chaîne. Tailles : écran de box Full HD = 960 × 540 dp. */
private const val INFO_PANEL_MS = 4_000L

/**
 * Lecteur du direct, à la manière des lecteurs IPTV habituels :
 * - Haut / Bas, Ch+ / Ch− : chaîne suivante ou précédente ; chiffres : aller à un numéro ;
 * - OK : liste des chaînes à gauche, par-dessus la vidéo ; Retour la referme ;
 * - un panneau d'infos s'affiche en bas à chaque changement de chaîne.
 * `play(channel)` lance la lecture (l'appelant reconstitue l'adresse).
 */
@Composable
fun PlayerScreen(
    channels: List<ChannelEntity>,
    zapper: Zapper,
    player: LivePlayer?,
    programsOf: ((Int, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>))? = null,
    /** Programme en cours d'une chaîne (lu dans le guide), ou null s'il n'y en a pas. */
    programNow: suspend (ChannelEntity) -> com.titi.feature.epg.EpgCell? = { null },
    /** Retour sans panneau ouvert : quitter le plein écran (vers l'écran principal). */
    onExitFullscreen: () -> Unit = {},
    /** Chaînes regardées récemment, la plus récente d'abord (tuiles du panneau). */
    recents: List<ChannelEntity> = emptyList(),
    /** Replay, format d'image, minuterie, lecteur externe, favoris (voir PlayerActions). */
    actions: PlayerActions = PlayerActions(),
    play: (ChannelEntity) -> Unit,
) {
    val currentId by zapper.current.collectAsState()
    val typed by zapper.typedNumber.collectAsState()
    val status = player?.status?.collectAsState()?.value
    val current = channels.byRowId(currentId)
    var listOpen by remember { mutableStateOf(false) }
    var guideOpen by remember { mutableStateOf(false) }
    var nowOnAir by remember { mutableStateOf<com.titi.feature.epg.EpgCell?>(null) }
    var tilesOpen by remember { mutableStateOf(false) }
    var infoVisible by remember { mutableStateOf(true) }
    // Panneau d'options (touche Menu ou tuile « Options ») et choix ouvert depuis ce panneau.
    var optionsOpen by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<com.titi.tv.ui.common.Choice?>(null) }
    // Touche à appui long en attente : décidée au relâchement (court) ou à la répétition (long).
    var pendingKey by remember { mutableStateOf<com.titi.core.player.RemoteKey?>(null) }
    val focus = remember { FocusRequester() }
    val replaying = actions.replayStart != null
    val hasReplay = current != null && actions.canReplay(current, System.currentTimeMillis() - 60_000)

    // Chaque changement de chaîne lance sa lecture et montre le panneau d'infos quelques secondes.
    LaunchedEffect(current?.rowId) {
        current?.let(play)
        nowOnAir = current?.let { programNow(it) }
        infoVisible = true
        delay(INFO_PANEL_MS)
        infoVisible = false
    }
    // Retour (quel que soit le focus) : ferme d'abord un panneau ouvert, sinon quitte le plein écran.
    BackHandler {
        when {
            choice != null -> choice = null
            optionsOpen -> optionsOpen = false
            guideOpen -> guideOpen = false
            listOpen -> listOpen = false
            tilesOpen -> tilesOpen = false
            // En replay, Retour ramène d'abord au direct.
            replaying -> actions.goLive()
            else -> onExitFullscreen()
        }
    }
    val panelOpen = listOpen || guideOpen || tilesOpen || optionsOpen || choice != null
    LaunchedEffect(panelOpen) { if (!panelOpen) com.titi.tv.ui.common.requestFocusSoon(focus) }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onKeyEvent { e ->
            if (panelOpen) return@onKeyEvent false
            val rw = -actions.settings.rwStepSec * 1_000L
            val ff = actions.settings.ffStepSec * 1_000L
            // Chiffres : aller à un numéro de chaîne.
            if (e.type == KeyEventType.KeyDown) digitOf(e.key)?.let { zapper.digit(it); return@onKeyEvent true }
            // En replay, Gauche et Droite reculent et avancent, quelle que soit leur affectation.
            if (e.type == KeyEventType.KeyDown && replaying && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
                actions.seekBy(if (e.key == Key.DirectionLeft) rw else ff); return@onKeyEvent true
            }
            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft && hasReplay && actions.settings.leftRewinds) {
                actions.seekBy(rw); return@onKeyEvent true
            }
            val key = remoteKeyOf(e.key) ?: return@onKeyEvent false
            val long = longVariant(key)
            // Touche sans appui long : l'action part à l'appui. Avec appui long : elle se décide au relâchement
            // (appui court) ou à la première répétition (appui long).
            fun perform(k: com.titi.core.player.RemoteKey) {
                when (actions.remote.actionFor(k)) {
                    RemoteAction.NOTHING -> {}
                    RemoteAction.NEXT_CHANNEL -> zapper.next()
                    RemoteAction.PREVIOUS_CHANNEL -> zapper.previous()
                    RemoteAction.LAST_CHANNEL -> actions.lastChannel()
                    RemoteAction.CHANNEL_LIST -> listOpen = true
                    RemoteAction.GUIDE -> guideOpen = programsOf != null
                    RemoteAction.INFO -> infoVisible = !infoVisible
                    RemoteAction.TILES -> tilesOpen = true
                    RemoteAction.OPTIONS -> optionsOpen = true
                    RemoteAction.FAVORITE -> current?.let(actions.toggleFavorite)
                    RemoteAction.PLAY_PAUSE -> player?.togglePause()
                    RemoteAction.STOP -> player?.stop()
                    RemoteAction.REWIND -> if (hasReplay) actions.seekBy(rw)
                    RemoteAction.FORWARD -> if (replaying) actions.seekBy(ff)
                    RemoteAction.RESTART_PROGRAM -> current?.let { c -> nowOnAir?.takeIf { actions.canReplay(c, it.start) }?.let { actions.replay(c, it.start) } }
                    RemoteAction.GO_LIVE -> actions.goLive()
                    RemoteAction.RECORD -> current?.let { c -> if (actions.isRecording(c)) actions.stopRecording(c) else actions.recordNow(c, nowOnAir?.end, nowOnAir?.title ?: c.name) }
                    RemoteAction.MULTIVIEW -> actions.openMultiview()
                    RemoteAction.PIP -> actions.pictureInPicture()
                    RemoteAction.SEARCH -> actions.openSearch()
                    RemoteAction.EXTERNAL_PLAYER -> actions.openExternal()
                    RemoteAction.HOME -> onExitFullscreen()
                }
            }
            val repeat = e.nativeKeyEvent.repeatCount
            when {
                long == null && e.type == KeyEventType.KeyDown -> { perform(key); true }
                long == null -> true
                e.type == KeyEventType.KeyDown && repeat == 0 -> { pendingKey = key; true }
                e.type == KeyEventType.KeyDown && repeat >= 1 && pendingKey == key -> { pendingKey = null; perform(long); true }
                e.type == KeyEventType.KeyUp && pendingKey == key -> { pendingKey = null; perform(key); true }
                else -> true
            }
        },
    ) {
        if (player != null) {
            val aspect = current?.let(actions.aspectOf) ?: com.titi.core.player.AspectMode.NORMAL
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { useController = false; isFocusable = false; descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS } },
                // `update` suit le lecteur (recréé quand les réglages changent) et le format d'image de la chaîne.
                update = { view -> view.player = player.exo; applyAspect(view, aspect) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (replaying) ReplayBadge(actions.watchedAt, Modifier.align(Alignment.TopEnd))
        StatusOverlay(status)
        typed?.let { NumberEntry(it) }
        if ((infoVisible || tilesOpen) && !listOpen && !guideOpen && current != null) {
            InfoPanel(
                channel = current,
                program = nowOnAir,
                tiles = tilesOpen,
                recents = recents.filter { it.rowId != current.rowId }.take(8),
                onGuide = { tilesOpen = false; guideOpen = programsOf != null },
                onOptions = { tilesOpen = false; optionsOpen = true },
                onRestart = nowOnAir?.takeIf { actions.canReplay(current, it.start) }?.let { p -> { tilesOpen = false; actions.replay(current, p.start) } },
                onHistory = { tilesOpen = false; listOpen = true },
                onRecent = { tilesOpen = false; zapper.select(it.rowId.toString()) },
                onClose = { tilesOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (listOpen) ChannelList(channels, currentId, onPick = { zapper.select(it.rowId.toString()); listOpen = false }, onClose = { listOpen = false })
        if (guideOpen && programsOf != null) {
            Guide(
                channels = channels,
                currentRow = channels.indexOfRowId(currentId).coerceAtLeast(0),
                programsOf = programsOf,
                onPick = { row, cell ->
                    channels.getOrNull(row)?.let { c -> pickFromGuide(c, cell, actions) { zapper.select(c.rowId.toString()) } }
                    guideOpen = false
                },
                onClose = { guideOpen = false },
            )
        }
        if (optionsOpen && current != null && player != null) {
            OptionsPanel(
                channel = current, program = nowOnAir, exo = player.exo, actions = actions, replaying = replaying,
                open = { choice = it }, close = { optionsOpen = false },
                modifier = Modifier.align(Alignment.CenterEnd), covered = choice != null,
            )
        }
        choice?.let { c -> com.titi.tv.ui.common.ChoicePanel(c, Modifier.align(Alignment.CenterEnd)) }
    }
}

/** Touche de la télécommande (réglable) correspondant à une touche reçue, ou null. */
private fun remoteKeyOf(key: Key): com.titi.core.player.RemoteKey? = when (key) {
    Key.DirectionUp -> com.titi.core.player.RemoteKey.UP
    Key.DirectionDown -> com.titi.core.player.RemoteKey.DOWN
    Key.DirectionLeft -> com.titi.core.player.RemoteKey.LEFT
    Key.DirectionRight -> com.titi.core.player.RemoteKey.RIGHT
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> com.titi.core.player.RemoteKey.OK
    Key.Menu -> com.titi.core.player.RemoteKey.MENU
    Key.Info -> com.titi.core.player.RemoteKey.INFO
    Key.Guide -> com.titi.core.player.RemoteKey.GUIDE
    Key.ChannelUp, Key.PageUp -> com.titi.core.player.RemoteKey.CH_UP
    Key.ChannelDown, Key.PageDown -> com.titi.core.player.RemoteKey.CH_DOWN
    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> com.titi.core.player.RemoteKey.PLAY_PAUSE
    Key.MediaStop -> com.titi.core.player.RemoteKey.STOP
    Key.MediaFastForward -> com.titi.core.player.RemoteKey.FF
    Key.MediaRewind -> com.titi.core.player.RemoteKey.RW
    Key.MediaRecord -> com.titi.core.player.RemoteKey.RECORD
    Key.ProgramRed -> com.titi.core.player.RemoteKey.RED
    Key.ProgramGreen -> com.titi.core.player.RemoteKey.GREEN
    Key.ProgramYellow -> com.titi.core.player.RemoteKey.YELLOW
    Key.ProgramBlue -> com.titi.core.player.RemoteKey.BLUE
    else -> null
}

/** Variante « appui long » d'une touche, s'il y en a une. */
private fun longVariant(k: com.titi.core.player.RemoteKey): com.titi.core.player.RemoteKey? = when (k) {
    com.titi.core.player.RemoteKey.OK -> com.titi.core.player.RemoteKey.OK_LONG
    com.titi.core.player.RemoteKey.MENU -> com.titi.core.player.RemoteKey.MENU_LONG
    com.titi.core.player.RemoteKey.PLAY_PAUSE -> com.titi.core.player.RemoteKey.PLAY_PAUSE_LONG
    else -> null
}

private fun digitOf(key: Key): Int? = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
    .indexOf(key).takeIf { it >= 0 }

/**
 * Guide TV plein écran (vue dessinée sur mesure EpgGridView), ouvert sur la chaîne en cours.
 * `programsOf(premièreLigne, redessiner)` fournit les programmes d'une ligne, chargés à la demande.
 */
@Composable
private fun Guide(
    channels: List<ChannelEntity>,
    currentRow: Int,
    programsOf: (Int, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>),
    onPick: (Int, com.titi.feature.epg.EpgCell?) -> Unit,
    onClose: () -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize().testTag("guide"),
        factory = { ctx ->
            com.titi.feature.epg.EpgGridView(ctx).apply {
                rows = channels.map { com.titi.feature.epg.EpgRow(if (TitiColors.showNumbers) "${it.number ?: it.position + 1}" else "", it.name) }
                this.programsOf = programsOf(currentRow) { postInvalidate() }
                this.onPick = { row, cell -> onPick(row, cell) }
                onBack = onClose
                focusOn(currentRow)
                post { requestFocus() }
            }
        },
    )
}

/**
 * Panneau du bas du plein écran :
 * - une case de chaîne (numéro), le titre du programme (ou le nom de la chaîne), ses horaires, son avancement et
 *   le temps restant, puis une barre d'avancement sur toute la largeur ;
 * - avec `tiles` (touche Bas), une rangée de tuiles : Guide, Historique, puis les chaînes récentes.
 */
@Composable
private fun InfoPanel(
    channel: ChannelEntity,
    program: com.titi.feature.epg.EpgCell?,
    tiles: Boolean,
    recents: List<ChannelEntity>,
    onGuide: () -> Unit,
    onHistory: () -> Unit,
    onRecent: (ChannelEntity) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    onOptions: () -> Unit = {},
    /** « Depuis le début » : seulement quand le programme en cours peut se revoir. */
    onRestart: (() -> Unit)? = null,
) = Column(
    modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF00E1116), Color(0xFA0E1116))))
        .padding(start = 40.dp, end = 40.dp, top = 48.dp, bottom = 24.dp).testTag("info")
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelTile(channel)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(program?.title ?: channel.name, color = TitiColors.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (program != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${clock(program.start)} – ${clock(program.end)}", color = TitiColors.TextMuted, fontSize = 14.sp)
                    MiniProgress(program)
                    Text(remaining(program), color = TitiColors.TextMuted, fontSize = 14.sp)
                    qualityOf(channel.name)?.let { Badge(it) }
                    Text(channel.name, color = TitiColors.TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(channel.groupName, color = TitiColors.TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (program != null) WideProgress(program)
    if (tiles) TilesRow(recents, onGuide, onHistory, onRecent, onOptions, onRestart)
}

/** Case de la chaîne : son logo s'il existe, sinon son numéro en grand. */
@Composable
private fun ChannelTile(channel: ChannelEntity) = Box(
    Modifier.size(width = 96.dp, height = 60.dp).background(TitiColors.Surface, RoundedCornerShape(10.dp)).padding(8.dp),
    contentAlignment = Alignment.Center,
) {
    Text("${channel.number ?: channel.position + 1}", color = TitiColors.Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    channel.logo?.let { coil3.compose.AsyncImage(model = it, contentDescription = channel.name, modifier = Modifier.fillMaxSize()) }
}

@Composable
private fun MiniProgress(program: com.titi.feature.epg.EpgCell) = Box(Modifier.width(48.dp).height(3.dp).background(TitiColors.Border, RoundedCornerShape(2.dp))) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(fractionOf(program)).background(TitiColors.Text, RoundedCornerShape(2.dp)))
}

@Composable
private fun WideProgress(program: com.titi.feature.epg.EpgCell) = Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(3.dp).background(TitiColors.Border, RoundedCornerShape(2.dp))) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(fractionOf(program)).background(TitiColors.Accent, RoundedCornerShape(2.dp)))
}

/** Rangée de tuiles : Guide, Historique, puis une tuile par chaîne récente. Gauche / Droite pour choisir, OK pour lancer. */
@Composable
private fun TilesRow(
    recents: List<ChannelEntity>,
    onGuide: () -> Unit,
    onHistory: () -> Unit,
    onRecent: (ChannelEntity) -> Unit,
    onOptions: () -> Unit,
    onRestart: (() -> Unit)?,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { com.titi.tv.ui.common.requestFocusSoon(first) }
    Row(Modifier.padding(top = 16.dp).testTag("tiles"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("Guide TV", Modifier.focusRequester(first), onGuide)
        Tile("Historique", Modifier, onHistory)
        onRestart?.let { Tile("Depuis le début", Modifier, it) }
        Tile("Options", Modifier, onOptions)
        recents.forEach { c -> Tile("${c.number ?: c.position + 1}  ${c.name}", Modifier, { onRecent(c) }) }
    }
}

@Composable
private fun Tile(label: String, modifier: Modifier, onClick: () -> Unit) = androidx.tv.material3.Surface(
    onClick = onClick,
    modifier = modifier.size(width = 130.dp, height = 72.dp),
    shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
        containerColor = TitiColors.Surface, focusedContainerColor = TitiColors.Text,
        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) {
    Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Qualité annoncée dans le nom de la chaîne (« 4K », « UHD », « FHD », « HD »), ou null. */
private fun qualityOf(name: String): String? {
    val n = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC).uppercase()
    return listOf("8K", "4K", "UHD", "FHD", "HD").firstOrNull { Regex("\\b$it\\b").containsMatchIn(n) }
}

/** Petit badge encadré (qualité de l'image). */
@Composable
private fun Badge(label: String) = Text(
    label,
    color = TitiColors.TextSoft,
    fontSize = 11.sp,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.background(TitiColors.SurfaceHigh, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
)

private fun fractionOf(p: com.titi.feature.epg.EpgCell): Float =
    ((System.currentTimeMillis() - p.start).toFloat() / (p.end - p.start).coerceAtLeast(1)).coerceIn(0f, 1f)

/** Temps restant du programme : « 35 min » ou « 1 h 10 min ». */
private fun remaining(p: com.titi.feature.epg.EpgCell): String {
    val min = ((p.end - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}


private fun clock(t: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(t))

/** Choix « toutes les chaînes » dans la colonne des groupes. */
private const val ALL_GROUPS = ""

/**
 * Liste des chaînes à gauche, par-dessus la vidéo, avec sa colonne de groupes (à la manière des lecteurs IPTV habituels) :
 * - la liste s'ouvre sur le groupe de la chaîne en cours, la chaîne en cours ayant le focus ;
 * - Gauche ouvre la colonne des groupes ; OK sur un groupe filtre la liste et revient aux chaînes ;
 * - Retour ferme la colonne des groupes, puis la liste.
 */
@Composable
private fun ChannelList(channels: List<ChannelEntity>, currentId: String?, onPick: (ChannelEntity) -> Unit, onClose: () -> Unit) {
    val groups = remember(channels) { listOf(ALL_GROUPS) + channels.map { it.groupName }.distinct() }
    val currentGroup = channels.byRowId(currentId)?.groupName ?: ALL_GROUPS
    var group by remember { mutableStateOf(currentGroup) }
    var groupsOpen by remember { mutableStateOf(false) }
    val shown = remember(channels, group) { if (group == ALL_GROUPS) channels else channels.filter { it.groupName == group } }

    // Retour : ferme la colonne des groupes, puis la liste (prioritaire sur le BackHandler du lecteur).
    BackHandler { if (groupsOpen) groupsOpen = false else onClose() }
    Row(Modifier.fillMaxHeight().background(Color(0xF00E1116))) {
        if (groupsOpen) GroupColumn(groups, group, onPick = { group = it; groupsOpen = false })
        ChannelColumn(
            channels = shown,
            title = if (group == ALL_GROUPS) "Toutes les chaînes" else group,
            currentId = currentId,
            focusFirst = !groupsOpen,
            onPick = onPick,
            onOpenGroups = { groupsOpen = true },
        )
    }
}

/** Colonne des groupes ; le groupe affiché a le focus en premier. */
@Composable
private fun GroupColumn(groups: List<String>, selected: String, onPick: (String) -> Unit) {
    val start = groups.indexOf(selected).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (start - 4).coerceAtLeast(0))
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { com.titi.tv.ui.common.requestFocusSoon(first) }
    LazyColumn(state = state, modifier = Modifier.fillMaxHeight().width(260.dp).padding(vertical = 18.dp).testTag("groups"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(groups) { i, g ->
            ListItem(
                text = if (g == ALL_GROUPS) "Toutes les chaînes" else g,
                highlighted = g == selected,
                modifier = if (i == start) Modifier.focusRequester(first) else Modifier,
                onClick = { onPick(g) },
            )
        }
    }
}

/** Colonne des chaînes d'un groupe, avec son titre ; Gauche sur une chaîne ouvre les groupes. */
@Composable
private fun ChannelColumn(
    channels: List<ChannelEntity>,
    title: String,
    currentId: String?,
    focusFirst: Boolean,
    onPick: (ChannelEntity) -> Unit,
    onOpenGroups: () -> Unit,
) {
    val startIndex = channels.indexOfRowId(currentId).coerceAtLeast(0)
    val currentRowId = currentId?.toLongOrNull()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 4).coerceAtLeast(0))
    val first = remember { FocusRequester() }
    LaunchedEffect(focusFirst, channels) { if (focusFirst && channels.isNotEmpty()) com.titi.tv.ui.common.requestFocusSoon(first) }
    Column(Modifier.fillMaxHeight().width(380.dp).padding(top = 18.dp)) {
        Text(title, color = TitiColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxHeight().testTag("channel-list").onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) { android.util.Log.i("TITI", "liste : Gauche → groupes"); onOpenGroups(); true } else false
            },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(channels, key = { _, c -> c.rowId }) { i, c ->
                ChannelRow(c, isCurrent = c.rowId == currentRowId, modifier = if (i == startIndex) Modifier.focusRequester(first) else Modifier, onClick = { onPick(c) })
            }
        }
    }
}

/** Une ligne de la colonne des groupes. */
@Composable
private fun ListItem(text: String, highlighted: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 9.dp).onFocusChanged { focused = it.hasFocus },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = TitiColors.SurfaceHigh),
    ) {
        com.titi.tv.ui.home.MarqueeText(text, 16, focused, Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
    }
}

@Composable
private fun ChannelRow(c: ChannelEntity, isCurrent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // Ligne choisie : son nom défile en entier s'il est trop long.
    var focused by remember { mutableStateOf(false) }
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 9.dp).onFocusChanged { focused = it.hasFocus },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        // Pas d'agrandissement au focus : la ligne sortirait de la liste (le numéro touchait le bord de l'écran).
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, focusedContainerColor = TitiColors.SurfaceHigh,
        ),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            // Logo de la chaîne (petit), s'il existe.
            Box(Modifier.size(width = 40.dp, height = 24.dp), contentAlignment = Alignment.Center) {
                c.logo?.let { coil3.compose.AsyncImage(model = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(10.dp))
            Text("${c.number ?: c.position + 1}", color = if (isCurrent) TitiColors.Accent else TitiColors.TextMuted, fontSize = 15.sp, modifier = Modifier.width(54.dp))
            com.titi.tv.ui.home.MarqueeText(c.name, 16, focused)
        }
    }
}

/** Saisie d'un numéro en cours, en haut à droite. */
@Composable
private fun NumberEntry(number: String) = Box(Modifier.fillMaxSize().padding(36.dp), contentAlignment = Alignment.TopEnd) {
    Text(number, color = TitiColors.Text, fontSize = 42.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color(0xCC0E1116), RoundedCornerShape(10.dp)).padding(horizontal = 18.dp, vertical = 6.dp).testTag("typed"))
}

/** Chargement, nouvel essai ou échec, au centre de l'écran. */
@Composable
private fun StatusOverlay(status: PlaybackStatus?) {
    val text = when (status) {
        is PlaybackStatus.Retrying -> "Flux interrompu, nouvel essai…"
        is PlaybackStatus.Failed -> "Cette chaîne ne répond pas."
        else -> null
    } ?: return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = TitiColors.Text, fontSize = 20.sp, modifier = Modifier.background(Color(0xCC0E1116), RoundedCornerShape(10.dp)).padding(18.dp))
    }
}
