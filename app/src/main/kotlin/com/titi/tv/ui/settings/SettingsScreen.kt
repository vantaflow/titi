package com.titi.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.ACCENTS
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.launch

/** Ouverture de TITI : sur l'écran principal (guide) ou directement en plein écran sur la dernière chaîne. */
enum class StartScreen(val label: String) { HOME("Écran principal"), FULLSCREEN("Dernière chaîne en plein écran") }

/** Une ligne de réglage : titre, valeur actuelle en dessous, et ce que fait OK. */
private class SettingRow(val title: String, val value: String?, val onClick: () -> Unit)

/** Un choix ouvert dans le panneau de droite (ex. couleur d'accent) : options, option cochée, couleur de pastille. */
private class Choice(val title: String, val options: List<String>, val checked: String, val dot: (String) -> Color?, val onPick: (String) -> Unit)

/**
 * Réglages, présentés comme dans les lecteurs IPTV habituels :
 * - à gauche, les rubriques (icône + nom) ;
 * - à droite, les réglages de la rubrique : titre et valeur actuelle en dessous ;
 * - un choix s'ouvre dans un panneau à droite, option cochée, l'élément visé en pastille blanche.
 * Seuls des réglages qui agissent vraiment sont proposés (aucun bouton sans effet).
 * `newCode()` rend le code à taper sur le site ; `refresh()` réimporte les listes et rend un bilan d'une ligne.
 */
@Composable
fun SettingsScreen(
    siteUrl: String,
    version: String,
    listSummary: String,
    startScreen: StartScreen,
    newCode: suspend () -> String?,
    refresh: suspend () -> String,
    onAccent: (String) -> Unit,
    onStartScreen: (StartScreen) -> Unit,
    onBack: () -> Unit,
) {
    var section by remember { mutableStateOf(0) }
    var code by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var choice by remember { mutableStateOf<Choice?>(null) }
    var start by remember { mutableStateOf(startScreen) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    // Retour ferme d'abord le panneau de choix, puis les réglages.
    BackHandler { if (choice != null) choice = null else onBack() }

    val sections: List<Pair<Pair<String, ImageVector>, List<SettingRow>>> = listOf(
        ("Listes" to Icons.AutoMirrored.Filled.List) to listOf(
            SettingRow("Gérer mes listes en ligne", code?.let { "Code : $it  ·  à taper sur ${siteUrl.removePrefix("https://")} (10 min)" } ?: "Afficher un code pour ${siteUrl.removePrefix("https://")}") {
                scope.launch { code = newCode() ?: "indisponible (pas de réseau ?)" }
            },
            SettingRow("Mettre à jour les listes maintenant", message ?: listSummary) {
                message = "Mise à jour en cours…"
                scope.launch { message = refresh() }
            },
        ),
        ("Apparence" to Icons.Filled.Star) to listOf(
            SettingRow("Couleur d'accent", TitiColors.accentName) {
                choice = Choice("Couleur d'accent", ACCENTS.map { it.first }, TitiColors.accentName, { n -> ACCENTS.firstOrNull { it.first == n }?.second }) {
                    onAccent(it); choice = null
                }
            },
        ),
        ("Général" to Icons.Filled.Settings) to listOf(
            SettingRow("Au démarrage", start.label) {
                choice = Choice("Au démarrage", StartScreen.entries.map { it.label }, start.label, { null }) { picked ->
                    StartScreen.entries.first { it.label == picked }.let { start = it; onStartScreen(it) }
                    choice = null
                }
            },
        ),
        ("À propos" to Icons.Filled.Info) to listOf(
            SettingRow("TITI $version", "Lecteur IPTV pour Android TV  ·  listes synchronisées avec ${siteUrl.removePrefix("https://")}") {},
        ),
    )

    Row(Modifier.fillMaxSize().background(TitiColors.Background)) {
        // Rubriques
        Column(Modifier.fillMaxHeight().width(260.dp).background(TitiColors.Rail).padding(vertical = 28.dp, horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Réglages", color = TitiColors.Text, fontSize = 22.sp, modifier = Modifier.padding(start = 14.dp, bottom = 18.dp))
            sections.forEachIndexed { i, (head, _) ->
                Line(head.first, null, head.second, selected = i == section, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier) { section = i }
            }
        }
        // Réglages de la rubrique
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 28.dp, horizontal = 28.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(sections[section].first.first, color = TitiColors.TextMuted, fontSize = 16.sp, modifier = Modifier.padding(start = 14.dp, bottom = 18.dp))
            sections[section].second.forEach { row -> Line(row.title, row.value, null, selected = false, modifier = Modifier, onClick = row.onClick) }
        }
        // Panneau de choix
        choice?.let { c -> ChoicePanel(c) }
    }
}

@Composable
private fun ChoicePanel(c: Choice) {
    val focus = remember(c) { FocusRequester() }
    LaunchedEffect(c) { focus.requestFocus() }
    Column(Modifier.fillMaxHeight().width(360.dp).background(TitiColors.Surface).padding(vertical = 28.dp, horizontal = 14.dp)) {
        Text(c.title, color = TitiColors.Text, fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp, bottom = 18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(c.options) { _, option ->
                val checked = option == c.checked
                Surface(
                    onClick = { c.onPick(option) },
                    modifier = Modifier.fillMaxWidth().then(if (checked) Modifier.focusRequester(focus) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent, focusedContainerColor = TitiColors.Text,
                        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
                    ),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Coche (accent) sur l'option en cours, sinon la pastille de couleur s'il y en a une.
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            when {
                                checked -> Box(Modifier.size(20.dp).background(TitiColors.Accent, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                                c.dot(option) != null -> Box(Modifier.size(18.dp).background(c.dot(option)!!, CircleShape))
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Text(option, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

/** Ligne cliquable : icône facultative, titre, valeur en dessous ; visée = pastille blanche, texte foncé. */
@Composable
private fun Line(title: String, value: String?, icon: ImageVector?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        containerColor = if (selected) TitiColors.SurfaceHigh else Color.Transparent, focusedContainerColor = TitiColors.Text,
        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let {
            Icon(it, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column {
            Text(title, fontSize = 16.sp)
            // Valeur grisée ; elle suit la couleur du texte (foncée sur la pastille blanche).
            value?.let { Text(it, fontSize = 13.sp, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.65f)) }
        }
    }
}
