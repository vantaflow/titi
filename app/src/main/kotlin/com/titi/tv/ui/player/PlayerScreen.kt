package com.titi.tv.ui.player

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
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
    play: (ChannelEntity) -> Unit,
) {
    val currentId by zapper.current.collectAsState()
    val typed by zapper.typedNumber.collectAsState()
    val status = player?.status?.collectAsState()?.value
    val current = channels.firstOrNull { it.rowId.toString() == currentId }
    var listOpen by remember { mutableStateOf(false) }
    var guideOpen by remember { mutableStateOf(false) }
    var nowOnAir by remember { mutableStateOf<com.titi.feature.epg.EpgCell?>(null) }
    var infoVisible by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }

    // Chaque changement de chaîne lance sa lecture et montre le panneau d'infos quelques secondes.
    LaunchedEffect(current?.rowId) {
        current?.let(play)
        nowOnAir = current?.let { programNow(it) }
        infoVisible = true
        delay(INFO_PANEL_MS)
        infoVisible = false
    }
    LaunchedEffect(listOpen, guideOpen) { if (!listOpen && !guideOpen) focus.requestFocus() }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || listOpen || guideOpen) return@onKeyEvent false
            when (e.key) {
                Key.DirectionUp, Key.ChannelUp -> { zapper.next(); true }
                Key.DirectionDown, Key.ChannelDown -> { zapper.previous(); true }
                Key.DirectionCenter, Key.Enter -> { android.util.Log.i("TITI", "lecteur : OK → liste des chaînes"); listOpen = true; true }
                Key.Guide, Key.DirectionLeft -> { android.util.Log.i("TITI", "lecteur : ${e.key} → guide"); guideOpen = programsOf != null; true }
                Key.Info -> { infoVisible = !infoVisible; true }
                Key.Back -> { onExitFullscreen(); true }
                else -> digitOf(e.key)?.let { zapper.digit(it); true } ?: false
            }
        },
    ) {
        if (player != null) AndroidView(factory = { ctx -> PlayerView(ctx).apply { useController = false; this.player = player.exo } }, modifier = Modifier.fillMaxSize())
        StatusOverlay(status)
        typed?.let { NumberEntry(it) }
        if (infoVisible && !listOpen && !guideOpen && current != null) InfoPanel(current, nowOnAir, Modifier.align(Alignment.BottomCenter))
        if (listOpen) ChannelList(channels, currentId, onPick = { zapper.select(it.rowId.toString()); listOpen = false }, onClose = { listOpen = false })
        if (guideOpen && programsOf != null) {
            Guide(
                channels = channels,
                currentRow = channels.indexOfFirst { it.rowId.toString() == currentId }.coerceAtLeast(0),
                programsOf = programsOf,
                onPick = { row -> channels.getOrNull(row)?.let { zapper.select(it.rowId.toString()) }; guideOpen = false },
                onClose = { guideOpen = false },
            )
        }
    }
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
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize().testTag("guide"),
        factory = { ctx ->
            com.titi.feature.epg.EpgGridView(ctx).apply {
                rows = channels.map { com.titi.feature.epg.EpgRow("${it.number ?: it.position + 1}", it.name) }
                this.programsOf = programsOf(currentRow) { postInvalidate() }
                this.onPick = { row, _ -> onPick(row) }
                onBack = onClose
                focusOn(currentRow)
                post { requestFocus() }
            }
        },
    )
}

/** Panneau du bas : numéro, nom et groupe de la chaîne ; programme en cours, horaires et avancement s'il est connu. */
@Composable
private fun InfoPanel(channel: ChannelEntity, program: com.titi.feature.epg.EpgCell?, modifier: Modifier) = Row(
    modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60E1116)))).padding(horizontal = 48.dp, vertical = 30.dp).testTag("info"),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text("${channel.number ?: channel.position + 1}", color = TitiColors.Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.width(21.dp))
    Column(Modifier.weight(1f)) {
        Text(channel.name, color = TitiColors.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (program == null) {
            Text(channel.groupName, color = TitiColors.TextMuted, fontSize = 15.sp, maxLines = 1)
        } else {
            Text("${clock(program.start)} – ${clock(program.end)}   ${program.title}", color = TitiColors.TextSoft, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressBar(program)
        }
    }
}

/** Barre d'avancement du programme en cours. */
@Composable
private fun ProgressBar(program: com.titi.feature.epg.EpgCell) {
    val now = System.currentTimeMillis()
    val fraction = ((now - program.start).toFloat() / (program.end - program.start).coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(Modifier.padding(top = 6.dp).width(320.dp).height(3.dp).background(TitiColors.Border, RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(TitiColors.Accent, RoundedCornerShape(2.dp)))
    }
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
    val currentGroup = channels.firstOrNull { it.rowId.toString() == currentId }?.groupName ?: ALL_GROUPS
    var group by remember { mutableStateOf(currentGroup) }
    var groupsOpen by remember { mutableStateOf(false) }
    val shown = remember(channels, group) { if (group == ALL_GROUPS) channels else channels.filter { it.groupName == group } }

    val back = Modifier.onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.key != Key.Back) return@onKeyEvent false
        if (groupsOpen) groupsOpen = false else onClose()
        true
    }
    Row(Modifier.fillMaxHeight().background(Color(0xF00E1116)).then(back)) {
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
    LaunchedEffect(Unit) { first.requestFocus() }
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
    val startIndex = channels.indexOfFirst { it.rowId.toString() == currentId }.coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 4).coerceAtLeast(0))
    val first = remember { FocusRequester() }
    LaunchedEffect(focusFirst, channels) { if (focusFirst && channels.isNotEmpty()) first.requestFocus() }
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
                ChannelRow(c, isCurrent = c.rowId.toString() == currentId, modifier = if (i == startIndex) Modifier.focusRequester(first) else Modifier, onClick = { onPick(c) })
            }
        }
    }
}

/** Une ligne de la colonne des groupes. */
@Composable
private fun ListItem(text: String, highlighted: Boolean, modifier: Modifier, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 9.dp),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = TitiColors.SurfaceHigh),
    ) {
        Text(text, color = if (highlighted) TitiColors.Accent else TitiColors.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
    }
}

@Composable
private fun ChannelRow(c: ChannelEntity, isCurrent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 9.dp),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        // Pas d'agrandissement au focus : la ligne sortirait de la liste (le numéro touchait le bord de l'écran).
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, focusedContainerColor = TitiColors.SurfaceHigh,
        ),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${c.number ?: c.position + 1}", color = if (isCurrent) TitiColors.Accent else TitiColors.TextMuted, fontSize = 15.sp, modifier = Modifier.width(54.dp))
            Text(c.name, color = TitiColors.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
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
