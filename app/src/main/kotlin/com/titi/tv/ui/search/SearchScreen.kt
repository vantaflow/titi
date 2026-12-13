package com.titi.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.core.data.ChannelEntity
import com.titi.core.data.ProgramEntity
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.delay

/** Résultats d'une recherche, prêts à afficher : chaînes, puis programmes avec le nom de leur chaîne. */
data class SearchHits(val channels: List<ChannelEntity>, val programs: List<Pair<ProgramEntity, ChannelEntity?>>)

/**
 * Recherche : un champ en haut (clavier de la télé, ou recherche vocale du clavier), puis les résultats par rubrique,
 * « Chaînes » et « Programmes ». La recherche part 300 ms après la dernière lettre tapée.
 * OK sur une chaîne ou un programme lance la chaîne ; Retour revient à l'écran précédent.
 * Tailles pensées pour l'écran d'une box Full HD (960 × 540 dp).
 */
@Composable
fun SearchScreen(search: suspend (String) -> SearchHits, history: List<String>, onWatch: (ChannelEntity) -> Unit, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf(SearchHits(emptyList(), emptyList())) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    LaunchedEffect(query) {
        delay(300)
        hits = if (query.isBlank()) SearchHits(emptyList(), emptyList()) else search(query)
    }

    Column(
        Modifier.fillMaxSize().background(TitiColors.Background).padding(horizontal = 48.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = TitiColors.Accent, modifier = Modifier.size(30.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = TitiColors.Text, fontSize = 20.sp),
                cursorBrush = SolidColor(TitiColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                modifier = Modifier.padding(start = 16.dp).fillMaxWidth().height(48.dp).focusRequester(field).testTag("search-field")
                    .background(TitiColors.Surface, RoundedCornerShape(12.dp)).border(1.dp, TitiColors.Border, RoundedCornerShape(12.dp)),
                decorationBox = { inner ->
                    Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("Chaîne, programme…", color = TitiColors.TextMuted, fontSize = 20.sp)
                        inner()
                    }
                },
            )
        }
        when {
            query.isBlank() && history.isNotEmpty() -> Section("Recherches récentes") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(history) { h -> Chip(h) { query = h } } }
            }
            query.isNotBlank() && hits.channels.isEmpty() && hits.programs.isEmpty() ->
                Text("Aucun résultat pour « $query ».", color = TitiColors.TextMuted, fontSize = 16.sp)
        }
        if (hits.channels.isNotEmpty()) Section("Chaînes") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("search-channels")) {
                items(hits.channels, key = { it.rowId }) { c -> ChannelCard(c) { onWatch(c) } }
            }
        }
        if (hits.programs.isNotEmpty()) Section("Programmes") {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("search-programs")) {
                items(hits.programs) { (p, c) -> ProgramRow(p, c) { c?.let(onWatch) } }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, color = TitiColors.TextSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    content()
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) = Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(containerColor = TitiColors.Surface, focusedContainerColor = TitiColors.Text,
        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background),
) { Text(text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }

/** Carte d'une chaîne trouvée : numéro et nom. */
@Composable
private fun ChannelCard(c: ChannelEntity, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.size(width = 150.dp, height = 84.dp),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(containerColor = TitiColors.Surface, focusedContainerColor = TitiColors.Text,
        contentColor = TitiColors.Text, focusedContentColor = TitiColors.Background),
) {
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${c.number ?: c.position + 1}", color = TitiColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            c.logo?.let { coil3.compose.AsyncImage(model = it, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(width = 44.dp, height = 22.dp)) }
        }
        Text(c.name, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Ligne d'un programme trouvé : heure, titre et chaîne. */
@Composable
private fun ProgramRow(p: ProgramEntity, c: ChannelEntity?, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = TitiColors.SurfaceHigh,
        contentColor = TitiColors.Text, focusedContentColor = TitiColors.Text),
) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(clock(p.start), color = TitiColors.TextMuted, fontSize = 15.sp)
        Text(p.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(c?.name.orEmpty(), color = TitiColors.TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun clock(t: Long): String = java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.FRANCE).format(java.util.Date(t))
