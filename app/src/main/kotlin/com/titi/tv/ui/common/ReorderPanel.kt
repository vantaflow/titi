package com.titi.tv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.TitiColors

/**
 * Réorganiser une liste à la télécommande : OK prend l'élément visé, Haut / Bas le déplacent, OK le pose ;
 * « Enregistrer l'ordre » en bas rend le nouvel ordre (`onSave`). Retour est géré par l'appelant (abandon).
 */
@Composable
fun <T> ReorderPanel(title: String, items: List<T>, labelOf: (T) -> String, onSave: (List<T>) -> Unit, modifier: Modifier = Modifier) {
    var order by remember(items) { mutableStateOf(items) }
    var held by remember { mutableStateOf<Int?>(null) }
    var focused by remember { mutableIntStateOf(0) }
    val state = rememberLazyListState()
    val focusers = remember(items.size) { List(items.size + 1) { FocusRequester() } }
    LaunchedEffect(Unit) { focusers.firstOrNull()?.let { com.titi.tv.ui.common.requestFocusSoon(it) } }
    Column(modifier.fillMaxHeight().width(420.dp).background(TitiColors.Surface).padding(vertical = 28.dp, horizontal = 14.dp)) {
        Text(title, color = TitiColors.Text, fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp))
        Text("OK : prendre / poser  ·  Haut et Bas : déplacer", color = TitiColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 14.dp))
        LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            items(order.size + 1) { i ->
                if (i == order.size) {
                    Surface(
                        onClick = { onSave(order) },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).focusRequester(focusers[i]),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                        colors = ClickableSurfaceDefaults.colors(containerColor = TitiColors.SurfaceHigh, focusedContainerColor = TitiColors.Text, contentColor = TitiColors.Text, focusedContentColor = TitiColors.Background),
                    ) { Text("Enregistrer l'ordre", fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) }
                    return@items
                }
                val isHeld = held == i
                Surface(
                    onClick = { held = if (isHeld) null else i },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusers[i]).onFocusChanged { if (it.isFocused) focused = i }
                        .onPreviewKeyEvent { e ->
                            val h = held
                            if (h == null || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val target = when (e.key) { Key.DirectionUp -> h - 1; Key.DirectionDown -> h + 1; else -> return@onPreviewKeyEvent false }
                            if (target !in order.indices) return@onPreviewKeyEvent true
                            // L'élément tenu change de place ; le focus le suit.
                            order = order.toMutableList().apply { add(target, removeAt(h)) }
                            held = target
                            focusers[target].requestFocus()
                            true
                        },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isHeld) TitiColors.Accent.copy(alpha = 0.25f) else Color.Transparent,
                        focusedContainerColor = if (isHeld) TitiColors.Accent else TitiColors.Text,
                        contentColor = TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
                    ),
                ) { Text((if (isHeld) "⇅  " else "") + labelOf(order[i]), fontSize = 16.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
            }
        }
    }
}
