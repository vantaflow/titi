package com.titi.tv.ui.planner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.core.data.RecordingEntity
import com.titi.core.data.RecordingState
import com.titi.core.data.ReminderEntity
import com.titi.core.data.Repeat
import com.titi.tv.ui.common.Choice
import com.titi.tv.ui.common.ChoicePanel
import com.titi.tv.ui.theme.TitiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ce que l'écran des enregistrements demande à l'hôte. */
class RecordingsActions(
    val load: suspend () -> Pair<List<RecordingEntity>, List<ReminderEntity>>,
    val play: (RecordingEntity) -> Unit,
    val stop: suspend (RecordingEntity) -> Unit,
    val delete: suspend (RecordingEntity) -> Unit,
    val deleteReminder: suspend (ReminderEntity) -> Unit,
    /** Enregistrement personnalisé sur la chaîne en cours : début, durée (min), répétition. */
    val custom: suspend (start: Long, minutes: Int, repeat: Repeat) -> Unit,
    /** Nom de la chaîne en cours (pour l'enregistrement personnalisé), ou null. */
    val currentChannel: String?,
)

private enum class Tab(val label: String) { ONGOING("En cours"), SCHEDULED("Programmés"), ALL("Tous"), REMINDERS("Mes rappels") }

/**
 * Enregistrements et rappels : onglets En cours, Programmés, Tous, Mes rappels ; OK sur un élément ouvre ses actions
 * (lire, arrêter, annuler, supprimer) ; « Nouvel enregistrement » programme la chaîne en cours (date, heure, durée,
 * répétition). Retour revient à l'écran principal.
 */
@Composable
fun RecordingsScreen(a: RecordingsActions, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.ONGOING) }
    var recordings by remember { mutableStateOf<List<RecordingEntity>>(emptyList()) }
    var reminders by remember { mutableStateOf<List<ReminderEntity>>(emptyList()) }
    var version by remember { mutableIntStateOf(0) }
    var choice by remember { mutableStateOf<Choice?>(null) }
    var action by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    LaunchedEffect(version) { a.load().let { recordings = it.first; reminders = it.second } }
    // Les actions choisies tournent ici, puis la liste se recharge.
    LaunchedEffect(action) { action?.let { it(); action = null; version++ } }
    // Un enregistrement en cours avance : la liste se rafraîchit toutes les 10 s.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(10_000); version++ } }
    BackHandler { if (choice != null) choice = null else onBack() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { com.titi.tv.ui.common.requestFocusSoon(first) }

    Box(Modifier.fillMaxSize().background(TitiColors.Background)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Enregistrements", color = TitiColors.Text, fontSize = 22.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tab.entries.forEachIndexed { i, t -> Pill(t.label, t == tab, if (i == 0) Modifier.focusRequester(first) else Modifier) { tab = t } }
                a.currentChannel?.let { name ->
                    Pill("Nouvel enregistrement", false, Modifier) {
                        choice = customChoice(name, a, show = { c -> choice = c }, run = { job -> action = job })
                    }
                }
            }
            val rows: List<Pair<String, String>> = when (tab) {
                Tab.REMINDERS -> reminders.map { "${it.title}" to "${it.channelName}  ·  ${date(it.programStart)}" }
                else -> filtered(recordings, tab).map { it.title to details(it) }
            }
            if (rows.isEmpty()) Text(if (tab == Tab.REMINDERS) "Aucun rappel" else "Aucun enregistrement", color = TitiColors.TextMuted, fontSize = 16.sp)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(rows.size) { i ->
                    val (title, sub) = rows[i]
                    Line(title, sub) {
                        if (tab == Tab.REMINDERS) {
                            val r = reminders[i]
                            choice = Choice(r.title, listOf("Supprimer le rappel"), null) { choice = null; action = { a.deleteReminder(r) } }
                        } else {
                            val r = filtered(recordings, tab)[i]
                            choice = recordingChoice(r, a, close = { choice = null }) { job -> action = job }
                        }
                    }
                }
            }
        }
        choice?.let { ChoicePanel(it, Modifier.align(Alignment.CenterEnd)) }
    }
}

private fun filtered(all: List<RecordingEntity>, tab: Tab) = when (tab) {
    Tab.ONGOING -> all.filter { it.state == RecordingState.RECORDING }
    Tab.SCHEDULED -> all.filter { it.state == RecordingState.SCHEDULED }.sortedBy { it.start }
    else -> all
}

private fun recordingChoice(r: RecordingEntity, a: RecordingsActions, close: () -> Unit, run: (suspend () -> Unit) -> Unit): Choice {
    val entries = linkedMapOf<String, () -> Unit>()
    val file = r.file
    if (r.state == RecordingState.DONE && file != null && !file.startsWith("smb://")) entries["Lire"] = { close(); a.play(r) }
    if (r.state == RecordingState.RECORDING) entries["Arrêter l'enregistrement"] = { close(); run { a.stop(r) } }
    if (r.state == RecordingState.SCHEDULED) entries["Annuler"] = { close(); run { a.stop(r) } }
    entries["Supprimer"] = { close(); run { a.delete(r) } }
    return Choice(r.title, entries.keys.toList(), null) { entries[it]?.invoke() }
}

/** Enregistrement personnalisé, en trois choix successifs : jour et heure, durée, répétition. */
private fun customChoice(channel: String, a: RecordingsActions, show: (Choice?) -> Unit, run: (suspend () -> Unit) -> Unit): Choice {
    val now = System.currentTimeMillis()
    val halfHour = 30 * 60_000L
    val firstSlot = now - now % halfHour + halfHour
    val starts = (0 until 7 * 48).map { firstSlot + it * halfHour }
    val labels = starts.map { date(it) }
    return Choice("Début — $channel", labels, null) { l ->
        val start = starts[labels.indexOf(l)]
        val durations = listOf(30, 60, 90, 120, 180, 240)
        show(Choice("Durée", durations.map { "${it / 60} h ${"%02d".format(it % 60)}" }, null) { d ->
            val minutes = durations[durations.map { "${it / 60} h ${"%02d".format(it % 60)}" }.indexOf(d)]
            show(Choice("Répétition", Repeat.entries.map { it.label }, Repeat.NONE.label) { rl ->
                show(null)
                run { a.custom(start, minutes, Repeat.entries.first { it.label == rl }) }
            })
        })
    }
}

private fun details(r: RecordingEntity): String {
    val state = when (r.state) {
        RecordingState.SCHEDULED -> "programmé"
        RecordingState.RECORDING -> "en cours"
        RecordingState.DONE -> "terminé"
        RecordingState.FAILED -> "échoué"
        RecordingState.CANCELED -> "annulé"
    }
    val size = if (r.bytes > 0) "  ·  ${r.bytes / 1_048_576} Mo" else ""
    val repeat = if (r.repeat != Repeat.NONE) "  ·  ${r.repeat.label.lowercase()}" else ""
    return "${r.channelName}  ·  ${date(r.start)} – ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(r.end))}  ·  $state$size$repeat" + (r.note?.let { "  ·  $it" } ?: "")
}

private fun date(t: Long) = SimpleDateFormat("EEE d MMM, HH:mm", Locale.FRANCE).format(Date(t))

@Composable
private fun Pill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        containerColor = if (selected) TitiColors.SurfaceHigh else Color.Transparent, focusedContainerColor = TitiColors.Text,
        contentColor = if (selected) TitiColors.Accent else TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) { Text(label, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }

@Composable
private fun Line(title: String, sub: String, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(containerColor = TitiColors.Surface, focusedContainerColor = TitiColors.Text, contentColor = TitiColors.Text, focusedContentColor = TitiColors.Background),
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, fontSize = 16.sp, maxLines = 1)
        Text(sub, fontSize = 13.sp, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.65f), maxLines = 1)
    }
}
