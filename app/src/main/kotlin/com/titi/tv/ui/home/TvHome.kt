package com.titi.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.core.data.ChannelEntity
import com.titi.feature.epg.EpgCell
import com.titi.feature.epg.EpgGridView
import com.titi.feature.epg.EpgRow
import com.titi.tv.ui.theme.TitiColors


/**
 * Écran principal (chaînes et guide), affiché quand on quitte le plein écran avec Retour :
 * - à gauche, une barre d'icônes (recherche, TV, films, enregistrements, ma liste, réglages) ;
 * - puis la colonne des groupes de la liste ;
 * - en haut à droite, l'aperçu vidéo de la chaîne en cours et son programme ;
 * - en bas à droite, le guide en grille des chaînes du groupe choisi.
 * OK sur une chaîne ou un programme du guide la lance en plein écran.
 * Tailles pensées pour l'écran d'une box Full HD, qui fait 960 × 540 dp.
 */
@Composable
fun TvHome(
    playlistName: String,
    channels: List<ChannelEntity>,
    currentId: String?,
    player: Player?,
    nowOnAir: EpgCell?,
    programsOf: (List<ChannelEntity>, () -> Unit) -> ((Int) -> List<EpgCell>),
    onWatch: (ChannelEntity) -> Unit,
    /** Choix d'un programme dans le guide : replay s'il est passé et revoyable, sinon la chaîne en direct. */
    onPickProgram: (ChannelEntity, EpgCell?) -> Unit = { c, _ -> onWatch(c) },
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onVod: () -> Unit,
    /** Chaînes telles que la personne les a organisées (favoris, groupes perso, masquage, noms, tris). */
    catalog: com.titi.core.data.ChannelCatalog,
    organize: OrganizeActions,
    planner: GuidePlanner? = null,
    onRecordings: () -> Unit = {},
) {
    val current = channels.firstOrNull { it.rowId.toString() == currentId }
    // Les chaînes masquées se montrent seulement en mode « Gérer la visibilité ».
    var hiddenShown by remember { mutableStateOf(false) }
    val groups = remember(catalog, hiddenShown) { catalog.groups(includeHidden = hiddenShown) }
    var groupKey by remember { mutableStateOf(current?.let { "group:${it.playlistId}|${it.groupName}" } ?: "all") }
    val group = groups.firstOrNull { it.key == groupKey } ?: groups.first()
    var overlay by remember { mutableStateOf<OrganizeOverlay?>(null) }
    val groupsFocus = remember { FocusRequester() }
    // Programme choisi dans le guide : affiché en entier en haut (le guide, lui, coupe les titres longs).
    var focusedChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var focusedProgram by remember { mutableStateOf<EpgCell?>(null) }
    val shown = remember(catalog, group, hiddenShown) { catalog.channelsIn(group, includeHidden = hiddenShown) }

    // Retour est géré par l'activité (BackHandler) : il marche même quand aucun élément n'a le focus.
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().background(TitiColors.Background)) {
        Rail(onSearch, onSettings, onVod, onRecordings)
        GroupColumn(
            playlistName, groups, group.key, groupsFocus,
            onPick = { groupKey = it.key },
            onLongPick = { g -> overlay = groupMenu(g, catalog.channelsIn(g, hiddenShown), hiddenShown, { hiddenShown = !hiddenShown }, organize) { overlay = it } },
        )
        Column(Modifier.fillMaxHeight().weight(1f).padding(start = 12.dp, top = 18.dp, end = 0.dp)) {
            PreviewAndInfo(focusedChannel ?: current, player, if (focusedChannel != null) focusedProgram else nowOnAir)
            Spacer(Modifier.height(12.dp))
            GuideGrid(
                shown, currentId, programsOf, onPickProgram, onBack,
                onExitLeft = { groupsFocus.requestFocus() },
                onFocusMoved = { channel, program -> focusedChannel = channel; focusedProgram = program },
                modifier = Modifier.weight(1f),
                nameOf = catalog::nameOf,
                onLongPick = { c, cell -> overlay = channelMenu(c, group, catalog, organize, { overlay = it }, cell, planner) },
            )
        }
    }
    OrganizeLayer(overlay, catalog, organize) { overlay = null }
    }
}

/**
 * Barre d'icônes : chaque destination a son icône ; la TV est la destination en cours.
 * Enregistrements et ma liste apparaîtront avec leurs écrans (aucun bouton sans effet).
 */
@Composable
private fun Rail(onSearch: () -> Unit, onSettings: () -> Unit, onVod: () -> Unit, onRecordings: () -> Unit) = Column(
    Modifier.fillMaxHeight().width(56.dp).background(TitiColors.Rail).padding(vertical = 18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
) {
    RailIcon(Icons.Filled.Search, "Recherche", selected = false, onSearch)
    RailIcon(Icons.Filled.Home, "TV", selected = true) {}
    RailIcon(Icons.Filled.PlayArrow, "Films et séries", selected = false, onVod)
    RailIcon(Icons.Filled.DateRange, "Enregistrements et rappels", selected = false, onRecordings)
    Spacer(Modifier.height(24.dp))
    RailIcon(Icons.Filled.Settings, "Réglages", selected = false, onSettings)
}

@Composable
private fun RailIcon(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.size(40.dp),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        // Comme partout : choisi = pastille blanche, icône foncée ; destination en cours = icône blanche.
        containerColor = Color.Transparent,
        focusedContainerColor = TitiColors.Text,
        contentColor = if (selected) TitiColors.Text else TitiColors.TextMuted,
        focusedContentColor = TitiColors.Background,
    ),
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) }
}

/** Colonne des groupes : nom de la liste en tête, « Toutes les chaînes », puis les groupes du fournisseur. */
@Composable
private fun GroupColumn(
    playlistName: String,
    groups: List<com.titi.core.data.CatalogGroup>,
    selected: String,
    focus: FocusRequester,
    onPick: (com.titi.core.data.CatalogGroup) -> Unit,
    /** OK long : menu du groupe (renommer, masquer, trier, réorganiser…). */
    onLongPick: (com.titi.core.data.CatalogGroup) -> Unit,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (groups.indexOfFirst { it.key == selected } - 4).coerceAtLeast(0))
    Column(Modifier.fillMaxHeight().width(200.dp).padding(top = 18.dp)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(playlistName, color = TitiColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("⌃", color = TitiColors.TextMuted, fontSize = 14.sp)
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxHeight().testTag("home-groups"), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            itemsIndexed(groups) { _, g ->
                var focused by remember { mutableStateOf(false) }
                Surface(
                    onClick = { onPick(g) },
                    onLongClick = { onLongPick(g) },
                    // Le groupe affiché reçoit le focus quand on arrive du guide avec Gauche.
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).onFocusChanged { focused = it.hasFocus }
                        .then(if (g.key == selected) Modifier.focusRequester(focus) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = TitiColors.Text,
                        contentColor = if (g.key == selected) TitiColors.Accent else if (g.hidden) TitiColors.TextMuted else TitiColors.TextSoft, focusedContentColor = TitiColors.Background),
                ) {
                    MarqueeText(if (g.hidden) "${g.label}  (masqué)" else g.label, 13, focused, Modifier.padding(start = 22.dp, end = 12.dp, top = 6.dp, bottom = 6.dp))
                }
            }
        }
    }
}

/** Aperçu vidéo de la chaîne en cours, et à côté son programme (titre, horaires, avancement). */
@Composable
private fun PreviewAndInfo(current: ChannelEntity?, player: Player?, program: EpgCell?) = Row(Modifier.fillMaxWidth().height(150.dp)) {
    Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
        if (player != null) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { useController = false; isFocusable = false; descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS } },
                // Le lecteur peut être recréé (réglages de lecture) : la vue suit toujours le lecteur en cours.
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    Spacer(Modifier.width(18.dp))
    Column(Modifier.weight(1f).padding(top = 4.dp, end = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(program?.title ?: current?.name.orEmpty(), color = TitiColors.Text, fontSize = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (program != null) {
            val remaining = ((program.end - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${clock(program.start)} – ${clock(program.end)}", color = TitiColors.TextMuted, fontSize = 14.sp)
                Progress(program, Modifier.width(60.dp))
                Text(if (remaining >= 60) "${remaining / 60} h ${remaining % 60} min" else "$remaining min", color = TitiColors.TextMuted, fontSize = 14.sp)
            }
        }
        // Résumé du programme (comme le panneau d'infos), sur trois lignes au plus.
        program?.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = TitiColors.TextMuted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        current?.let { Text("${it.number ?: it.position + 1}  ·  ${it.name}", color = TitiColors.TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun Progress(program: EpgCell, modifier: Modifier) {
    val f = ((System.currentTimeMillis() - program.start).toFloat() / (program.end - program.start).coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(modifier.height(3.dp).background(TitiColors.Border, RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(TitiColors.Text, RoundedCornerShape(2.dp)))
    }
}

/** Le guide en grille des chaînes du groupe ; il a le focus à l'ouverture de l'écran. */
@Composable
private fun GuideGrid(
    channels: List<ChannelEntity>,
    currentId: String?,
    programsOf: (List<ChannelEntity>, () -> Unit) -> ((Int) -> List<EpgCell>),
    onPick: (ChannelEntity, EpgCell?) -> Unit,
    onBack: () -> Unit,
    onExitLeft: () -> Unit,
    onFocusMoved: (ChannelEntity?, EpgCell?) -> Unit,
    modifier: Modifier,
    nameOf: (ChannelEntity) -> String = { it.name },
    onLongPick: (ChannelEntity, EpgCell?) -> Unit = { _, _ -> },
) {
    val accent = TitiColors.Accent
    val focus = remember { FocusRequester() }
    LaunchedEffect(channels) { focus.requestFocus() }
    val context = androidx.compose.ui.platform.LocalContext.current
    AndroidView(
        modifier = modifier.fillMaxWidth().focusRequester(focus).testTag("home-guide"),
        factory = { ctx -> EpgGridView(ctx) },
        update = { view ->
            view.accentColor = android.graphics.Color.argb((accent.alpha * 255).toInt(), (accent.red * 255).toInt(), (accent.green * 255).toInt(), (accent.blue * 255).toInt())
            view.playingRow = channels.indexOfFirst { it.rowId.toString() == currentId }
            if (view.tag !== channels) {
                view.tag = channels
                view.rows = channels.map { EpgRow(if (TitiColors.showNumbers) "${it.number ?: it.position + 1}" else "", nameOf(it)) }
                view.programsOf = programsOf(channels) { view.postInvalidate() }
                val logos = com.titi.tv.app.LogoCache(context) { view.postInvalidate() }
                view.logoOf = { row -> logos.logoOf(channels.getOrNull(row)?.logo) }
                view.onPick = { row, cell -> channels.getOrNull(row)?.let { onPick(it, cell) } }
                view.onLongPick = { row, cell -> channels.getOrNull(row)?.let { onLongPick(it, cell) } }
                view.onBack = onBack
                view.onExitLeft = onExitLeft
                view.onFocusMoved = { row, cell -> onFocusMoved(channels.getOrNull(row), cell) }
                view.focusOn(channels.indexOfFirst { it.rowId.toString() == currentId }.coerceAtLeast(0))
            }
        },
    )
}

private fun clock(t: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(t))

/**
 * Texte sur une ligne : coupé par « … » au repos, et qui défile en entier quand son élément est choisi (`focused`) :
 * rien n'est jamais illisible, même un nom très long. Le focus se lit sur l'élément (la case), pas sur le texte.
 */
@Composable
fun MarqueeText(text: String, fontSize: Int, focused: Boolean, modifier: Modifier = Modifier) = Text(
    text,
    fontSize = fontSize.sp,
    maxLines = 1,
    overflow = if (focused) TextOverflow.Clip else TextOverflow.Ellipsis,
    modifier = modifier.then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
)
