@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.titi.tv.ui.vod

import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.titi.core.data.VodEntity
import com.titi.tv.ui.theme.TitiColors

/** Fiche d'un titre, chargée à la demande chez le fournisseur. `episodes` : vide pour un film. */
data class VodDetails(val plot: String?, val cast: String?, val director: String?, val episodes: List<VodEpisode>)

data class VodEpisode(val key: String, val season: Int, val number: Int, val title: String, val urlTemplate: String)

/** Ce qu'on peut lancer : un film ou un épisode (adresse avec {u}/{p}), avec le titre affiché et la clé de reprise. */
data class VodPlayable(val playlistId: String, val itemKey: String, val title: String, val urlTemplate: String)

/**
 * Films et séries : onglets en haut, catégories à gauche, affiches en grille à droite (les 400 premiers titres de la
 * catégorie choisie : les catalogues comptent des centaines de milliers de titres).
 * OK sur une affiche ouvre sa fiche (résumé, acteurs, Lecture / Reprendre ; épisodes d'une série).
 * Retour : fiche → grille → écran précédent.
 * Tailles pensées pour l'écran d'une box Full HD (960 × 540 dp).
 */
/** Catégorie « Ma liste » en tête de la colonne. */
private const val MY_LIST = "Ma liste"

@Composable
fun VodScreen(
    categories: suspend (kind: String) -> List<String>,
    page: suspend (kind: String, category: String, offset: Int) -> List<VodEntity>,
    details: suspend (VodEntity) -> VodDetails,
    resumeAt: suspend (playlistId: String, itemKey: String) -> Long,
    /** Lecture d'un film ou d'un épisode ; `next` : épisodes qui suivent (lecture enchaînée). */
    onPlay: (VodPlayable, startMs: Long, next: List<VodPlayable>) -> Unit,
    onBack: () -> Unit,
    /** « Ma liste » : titres mis de côté (films, séries), présence d'un titre, ajout / retrait. */
    myList: suspend (kind: String) -> List<VodEntity> = { emptyList() },
    inMyList: suspend (VodEntity) -> Boolean = { false },
    toggleMyList: suspend (VodEntity) -> Boolean = { false },
    /** Programmes TV mis de côté depuis le guide (titre, détail) et ce que fait OK sur l'un d'eux. */
    programs: suspend () -> List<Pair<String, String>> = { emptyList() },
    onProgram: (Int) -> Unit = {},
) {
    var kind by remember { mutableStateOf("MOVIE") }
    var programList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(kind) { if (kind == "PROGRAM") programList = programs() }
    var cats by remember { mutableStateOf<List<String>?>(null) }
    var category by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<VodEntity>?>(null) }
    var opened by remember { mutableStateOf<VodEntity?>(null) }
    // Catégories d'abord, puis seulement les titres de la catégorie choisie (une page à la fois).
    // « Ma liste » : une catégorie de plus en tête, avec les titres mis de côté.
    LaunchedEffect(kind) {
        cats = null; category = null; items = null
        if (kind == "PROGRAM") { cats = emptyList(); return@LaunchedEffect }
        cats = (listOf(MY_LIST) + categories(kind)).also { category = it.getOrNull(1) ?: it.first() }
    }
    LaunchedEffect(kind, category) {
        items = null
        items = when (val c = category) { null -> emptyList(); MY_LIST -> myList(kind); else -> page(kind, c, 0) }
    }
    val shown = items.orEmpty()
    // À l'ouverture, le focus va sur la première affiche (et non sur les onglets).
    val firstPoster = remember { FocusRequester() }
    var focusedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(shown) {
        if (!focusedOnce && shown.isNotEmpty()) {
            kotlinx.coroutines.delay(100)
            runCatching { firstPoster.requestFocus() }
            focusedOnce = true
        }
    }

    // Retour : ferme la fiche ouverte, sinon revient à l'écran précédent.
    BackHandler { if (opened != null) opened = null else onBack() }
    Box(Modifier.fillMaxSize().background(TitiColors.Background)) {
        val item = opened
        if (item != null) {
            DetailsPanel(item, details, resumeAt, onPlay, inMyList, toggleMyList)
        } else {
            Row(Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp)) {
                Column(Modifier.fillMaxHeight().width(200.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Les trois onglets ne tiennent pas sur une ligne de 200 dp : le dernier passe à la ligne.
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("Films", kind == "MOVIE") { kind = "MOVIE" }
                        Pill("Séries", kind == "SERIES") { kind = "SERIES" }
                        Pill("Programmes", kind == "PROGRAM") { kind = "PROGRAM" }
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("vod-categories")) {
                        items(cats.orEmpty()) { c -> Line(c, category == c) { category = c } }
                    }
                }
                when {
                    kind == "PROGRAM" && programList.isEmpty() -> Message("Aucun programme mis de côté : « Regarder plus tard » par OK long dans le guide.")
                    kind == "PROGRAM" -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                        items(programList.size) { i -> Line("${programList[i].first}  ·  ${programList[i].second}", false) { onProgram(i) } }
                    }
                    cats == null || (items == null && category != null) -> Message("Chargement…")
                    shown.isEmpty() && category == MY_LIST -> Message("Ma liste est vide : « Ajouter à Ma liste » dans la fiche d'un titre.")
                    shown.isEmpty() -> Message(if (kind == "MOVIE") "Aucun film pour l'instant : ils se chargent après les chaînes." else "Aucune série pour l'instant : elles se chargent après les chaînes.")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(118.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("vod-grid"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(shown, key = { it.rowId }) { v ->
                            Poster(v, if (v == shown.first()) Modifier.focusRequester(firstPoster) else Modifier) { opened = v }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopStart) {
    Text(text, color = TitiColors.TextMuted, fontSize = 16.sp)
}

/** Affiche et titre d'un film ou d'une série. */
@Composable
private fun Poster(v: VodEntity, modifier: Modifier, onClick: () -> Unit) = Column {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().aspectRatio(2f / 3f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        // Cadre ambre sur l'affiche choisie : on voit toujours où l'on est.
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(3.dp, TitiColors.Accent), shape = RoundedCornerShape(8.dp)),
        ),
        colors = ClickableSurfaceDefaults.colors(containerColor = TitiColors.Surface, focusedContainerColor = TitiColors.Surface),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(v.name, color = TitiColors.TextMuted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
            if (v.poster != null) AsyncImage(model = v.poster, contentDescription = v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
    Text(v.name, color = TitiColors.TextSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
}

/** Fiche : affiche, titre, année, résumé, acteurs ; boutons Lecture / Reprendre ; épisodes pour une série. */
@Composable
private fun DetailsPanel(
    v: VodEntity,
    details: suspend (VodEntity) -> VodDetails,
    resumeAt: suspend (String, String) -> Long,
    onPlay: (VodPlayable, Long, List<VodPlayable>) -> Unit,
    inMyList: suspend (VodEntity) -> Boolean,
    toggleMyList: suspend (VodEntity) -> Boolean,
) {
    var listed by remember(v) { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(v) { listed = inMyList(v) }
    var d by remember(v) { mutableStateOf<VodDetails?>(null) }
    var resume by remember(v) { mutableStateOf(0L) }
    val first = remember { FocusRequester() }
    LaunchedEffect(v) {
        d = details(v)
        if (v.kind == "MOVIE") resume = resumeAt(v.playlistId, v.itemId)
        first.requestFocus()
    }
    Row(Modifier.fillMaxSize().padding(36.dp)) {
        Box(Modifier.width(200.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(TitiColors.Surface)) {
            if (v.poster != null) AsyncImage(model = v.poster, contentDescription = v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(30.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(v.name, color = TitiColors.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(v.year?.toString(), v.rating?.let { "★ %.1f".format(it) }, v.category).joinToString("  ·  "), color = TitiColors.TextMuted, fontSize = 14.sp)
            val info = d
            if (info == null) Text("Chargement de la fiche…", color = TitiColors.TextMuted, fontSize = 14.sp)
            info?.plot?.let { Text(it, color = TitiColors.TextSoft, fontSize = 14.sp, maxLines = 5, overflow = TextOverflow.Ellipsis) }
            info?.cast?.let { Text("Avec : $it", color = TitiColors.TextMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            info?.director?.let { Text("Réalisation : $it", color = TitiColors.TextMuted, fontSize = 13.sp, maxLines = 1) }
            if (v.kind == "MOVIE") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val movie = VodPlayable(v.playlistId, v.itemId, v.name, v.urlTemplate)
                    if (resume > 0) {
                        Pill("Reprendre", false, Modifier.focusRequester(first)) { onPlay(movie, resume, emptyList()) }
                        Pill("Depuis le début", false) { onPlay(movie, 0, emptyList()) }
                    } else {
                        Pill("Lecture", false, Modifier.focusRequester(first)) { onPlay(movie, 0, emptyList()) }
                    }
                    Pill(if (listed) "Retirer de Ma liste" else "Ajouter à Ma liste", false) { scope.launch { listed = toggleMyList(v) } }
                }
            } else if (info != null) {
                Pill(if (listed) "Retirer de Ma liste" else "Ajouter à Ma liste", false) { scope.launch { listed = toggleMyList(v) } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("episodes")) {
                    items(info.episodes, key = { it.key }) { e ->
                        Line("S${e.season} · E${e.number}  ${e.title}", false, if (e == info.episodes.first()) Modifier.focusRequester(first) else Modifier) {
                            val all = info.episodes.map { x -> VodPlayable(v.playlistId, x.key, "${v.name} · S${x.season}E${x.number}", x.urlTemplate) }
                            val i = info.episodes.indexOf(e)
                            onPlay(all[i], 0, all.drop(i + 1))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        containerColor = if (selected) TitiColors.SurfaceHigh else TitiColors.Surface, focusedContainerColor = TitiColors.Text,
        contentColor = if (selected) TitiColors.Accent else TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) { Text(label, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) }

@Composable
private fun Line(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        containerColor = Color.Transparent, focusedContainerColor = TitiColors.Text,
        contentColor = if (selected) TitiColors.Accent else TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) { Text(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) }
