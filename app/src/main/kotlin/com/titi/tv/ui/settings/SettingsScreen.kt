package com.titi.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.launch

/**
 * Réglages (premiers choix) : à gauche les rubriques, à droite ce que fait la rubrique choisie.
 * - « Mes listes » : un nouveau code pour gérer les listes de cette télé sur le site, et la mise à jour immédiate ;
 * - « Apparence » : couleur d'accent (bleu par défaut) ;
 * - « À propos » : version de TITI.
 * `newCode()` rend le code à taper sur le site ; `refresh()` réimporte les listes et rend un bilan d'une ligne.
 */
@Composable
fun SettingsScreen(
    siteUrl: String,
    version: String,
    newCode: suspend () -> String?,
    refresh: suspend () -> String,
    onAccent: (String) -> Unit,
    onBack: () -> Unit,
) {
    var section by remember { mutableStateOf("lists") }
    var code by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    Row(
        Modifier.fillMaxSize().background(TitiColors.Background).padding(horizontal = 40.dp, vertical = 30.dp),
    ) {
        Column(Modifier.fillMaxHeight().width(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Réglages", color = TitiColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
            Item("Mes listes", section == "lists", Modifier.focusRequester(first)) { section = "lists" }
            Item("Apparence", section == "look", Modifier) { section = "look" }
            Item("À propos", section == "about", Modifier) { section = "about" }
        }
        Spacer(Modifier.width(40.dp))
        Column(Modifier.weight(1f).padding(top = 48.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (section) {
                "lists" -> {
                    Text("Vos listes se gèrent depuis votre téléphone, sur ${siteUrl.removePrefix("https://")}.", color = TitiColors.TextSoft, fontSize = 16.sp)
                    Item("Afficher un code pour gérer mes listes", false, Modifier) { scope.launch { code = newCode() ?: "indisponible (pas de réseau ?)" } }
                    code?.let { Text("Code à taper sur le site : $it   (valable 10 minutes)", color = TitiColors.Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    Item("Mettre à jour mes listes maintenant", false, Modifier) {
                        message = "Mise à jour en cours…"
                        scope.launch { message = refresh() }
                    }
                    message?.let { Text(it, color = TitiColors.TextMuted, fontSize = 15.sp) }
                }
                "look" -> {
                    Text("Couleur d'accent", color = TitiColors.TextSoft, fontSize = 16.sp)
                    androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(com.titi.tv.ui.theme.ACCENTS.size) { i ->
                            val (name, color) = com.titi.tv.ui.theme.ACCENTS[i]
                            Item((if (name == TitiColors.accentName) "✓  " else "     ") + name, false, Modifier) { onAccent(name) }
                            androidx.compose.foundation.layout.Box(Modifier.padding(start = 14.dp).width(60.dp).height(4.dp).background(color))
                        }
                    }
                }
                "about" -> {
                    Text("TITI $version", color = TitiColors.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("Lecteur IPTV pour Android TV. Listes synchronisées avec $siteUrl.", color = TitiColors.TextSoft, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun Item(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    colors = ClickableSurfaceDefaults.colors(
        containerColor = if (selected) TitiColors.SurfaceHigh else Color.Transparent, focusedContainerColor = TitiColors.Text,
        contentColor = if (selected) TitiColors.Accent else TitiColors.TextSoft, focusedContentColor = TitiColors.Background,
    ),
) { Text(label, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
