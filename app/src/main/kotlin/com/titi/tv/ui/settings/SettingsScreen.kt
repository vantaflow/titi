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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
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
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.common.ChoicePanel
import com.titi.tv.ui.theme.ACCENTS
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.launch

/** Ouverture de TITI : sur l'écran principal (guide) ou directement en plein écran sur la dernière chaîne. */
enum class StartScreen(val label: String) { HOME("Écran principal"), FULLSCREEN("Dernière chaîne en plein écran") }

/** Une ligne de réglage : titre, valeur actuelle en dessous, et ce que fait OK. */
internal class SettingRow(val title: String, val value: String?, val onClick: () -> Unit)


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
    player: com.titi.core.player.PlayerSettings,
    onPlayer: (com.titi.core.player.PlayerSettings) -> Unit,
    /** Rubrique « Chaînes » : tri général, groupes masqués à réafficher, remise à zéro du temps de visionnage. */
    channels: ChannelsSettings = ChannelsSettings(),
    planner: com.titi.tv.planner.PlannerSettings = com.titi.tv.planner.PlannerSettings(),
    onPlanner: (com.titi.tv.planner.PlannerSettings) -> Unit = {},
    remote: RemoteSettings = RemoteSettings(),
    parental: ParentalSettings = ParentalSettings(),
    /** Sauvegarde, restauration et mise à jour (rubrique Général / À propos). */
    general: GeneralSettings = GeneralSettings(),
    lists: ListsSettings = ListsSettings(),
    onBack: () -> Unit,
) {
    var reorderRequest by remember { mutableStateOf<ReorderRequest?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Court message en bas de l'écran (code enregistré, sauvegarde faite…).
    val say: (String) -> Unit = { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
    var plannerNow by remember { mutableStateOf(planner) }
    // Options simples gardées dans les préférences « titi-look » (lues aussi par l'activité et le démarrage de la box).
    val look = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("titi-look", android.content.Context.MODE_PRIVATE)
    var lookVersion by remember { mutableStateOf(0) }
    lookVersion.let { } // relu : une option changée redessine la rubrique
    var textRequest by remember { mutableStateOf<TextRequest?>(null) }
    var playerNow by remember { mutableStateOf(player) }
    var section by remember { mutableStateOf(0) }
    var code by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var choice by remember { mutableStateOf<Choice?>(null) }
    var start by remember { mutableStateOf(startScreen) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { com.titi.tv.ui.common.requestFocusSoon(first) }
    // Retour ferme d'abord le panneau de choix, puis les réglages.
    BackHandler {
        when {
            reorderRequest != null -> reorderRequest = null
            textRequest != null -> textRequest = null
            choice != null -> choice = null
            else -> onBack()
        }
    }

    val sections: List<Pair<Pair<String, ImageVector>, List<SettingRow>>> = listOf(
        ("Listes" to Icons.AutoMirrored.Filled.List) to listOf(
            SettingRow("Gérer mes listes en ligne", code?.let { "Code : $it  ·  à taper sur ${siteUrl.removePrefix("https://")} (10 min)" } ?: "Afficher un code pour ${siteUrl.removePrefix("https://")}") {
                scope.launch { code = newCode() ?: "indisponible (pas de réseau ?)" }
            },
            SettingRow("Mettre à jour les listes maintenant", message ?: listSummary) {
                message = "Mise à jour en cours…"
                scope.launch { message = refresh() }
            },
        ) + listsRows(lists, { choice = it }, { textRequest = it }),
        ("Lecture" to Icons.Filled.PlayArrow) to playerRows(playerNow, { playerNow = it; onPlayer(it) }, { choice = it }),
        ("Chaînes" to Icons.Filled.Menu) to channelsRows(channels, { choice = it }, say),
        ("Enregistrements et rappels" to Icons.Filled.DateRange) to plannerRows(plannerNow, { plannerNow = it; onPlanner(it) }, { choice = it }, { textRequest = it }),
        ("Télécommande" to Icons.Filled.Build) to remoteRows(remote, { choice = it }, { reorderRequest = it }),
        ("Contrôle parental" to Icons.Filled.Lock) to parentalRows(parental, { choice = it }, { textRequest = it }, say),
        ("Apparence" to Icons.Filled.Star) to appearanceRows(look) { choice = it },
        ("Général" to Icons.Filled.Settings) to listOf(
            lookToggle("Image dans l'image au bouton Accueil", "pipOnHome", look, { lookVersion++ }) { choice = it },
            lookToggle("Lancer TITI au démarrage de la box", "autostart", look, { lookVersion++ }) { choice = it },
            // Fenêtre de rappel et démarrage automatique : Android demande d'autoriser TITI à s'afficher par-dessus.
            SettingRow(
                "Afficher par-dessus les autres applis",
                if (android.provider.Settings.canDrawOverlays(context)) "Autorisé (rappels et démarrage auto)" else "Non autorisé : OK pour ouvrir le réglage d'Android",
            ) {
                val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.onFailure {
                    say("Cette box n'a pas ce réglage : adb shell appops set com.titi.tv SYSTEM_ALERT_WINDOW allow")
                }
            },
            SettingRow("Sauvegarder mes réglages", "Favoris, groupes, noms, réglages : fichier sur la box") { scope.launch { say(general.backup()) } },
            SettingRow("Restaurer une sauvegarde", "${general.backups().size} sauvegarde(s) sur la box") {
                val files = general.backups()
                if (files.isEmpty()) say("Aucune sauvegarde sur la box")
                else choice = Choice("Restaurer une sauvegarde", files, null) { f -> choice = null; scope.launch { say(general.restore(f)) } }
            },
            SettingRow("Au démarrage", start.label) {
                choice = Choice("Au démarrage", StartScreen.entries.map { it.label }, start.label, { null }) { picked ->
                    StartScreen.entries.first { it.label == picked }.let { start = it; onStartScreen(it) }
                    choice = null
                }
            },
        ),
        ("À propos" to Icons.Filled.Info) to listOf(
            SettingRow("TITI $version", "Lecteur IPTV pour Android TV  ·  listes synchronisées avec ${siteUrl.removePrefix("https://")}") {},
            SettingRow("Rechercher une mise à jour", "Vérifiée (empreinte SHA-256) avant l'installation") { scope.launch { say(general.checkUpdate()) } },
            SettingRow("Licences", LICENCES) {},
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
            // Liste défilante : une rubrique peut avoir plus de réglages que l'écran n'en montre.
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(sections[section].second.size) { i ->
                    val row = sections[section].second[i]
                    Line(row.title, row.value, null, selected = false, modifier = Modifier, onClick = row.onClick)
                }
            }
        }
        // Panneau de choix
        choice?.let { c -> ChoicePanel(c) }
        reorderRequest?.let { r -> com.titi.tv.ui.common.ReorderPanel(r.title, r.items, r.labelOf, r.onSave) }
        textRequest?.let { t -> com.titi.tv.ui.common.TextInputPanel(t.title, t.initial, t.onDone, password = t.password, numeric = t.numeric) }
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

/** Ligne Oui / Non pour une option des préférences « titi-look ». */
private fun lookToggle(title: String, key: String, prefs: android.content.SharedPreferences, changed: () -> Unit, open: (Choice?) -> Unit): SettingRow {
    val on = prefs.getBoolean(key, false)
    return SettingRow(title, if (on) "Oui" else "Non") {
        open(Choice(title, listOf("Oui", "Non"), if (on) "Oui" else "Non") { prefs.edit().putBoolean(key, it == "Oui").apply(); changed(); open(null) })
    }
}
