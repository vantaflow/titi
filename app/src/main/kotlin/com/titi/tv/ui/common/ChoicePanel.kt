package com.titi.tv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.TitiColors

/**
 * Un choix ouvert dans un panneau à droite (réglages, panneau du lecteur) : titre, options, option cochée,
 * pastille de couleur facultative par option, et ce que fait le choix.
 */
class Choice(
    val title: String,
    val options: List<String>,
    val checked: String?,
    val dot: (String) -> Color? = { null },
    val onPick: (String) -> Unit,
)

/** Panneau de choix : l'option cochée porte une coche dans un rond d'accent, l'élément visé est une pastille blanche. */
@Composable
fun ChoicePanel(c: Choice, modifier: Modifier = Modifier) {
    val focus = remember(c) { FocusRequester() }
    LaunchedEffect(c) { requestFocusSoon(focus) }
    Column(modifier.fillMaxHeight().width(360.dp).background(TitiColors.Surface).padding(vertical = 28.dp, horizontal = 14.dp)) {
        Text(c.title, color = TitiColors.Text, fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp, bottom = 18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(c.options) { _, option ->
                val checked = option == c.checked
                Surface(
                    onClick = { c.onPick(option) },
                    modifier = Modifier.fillMaxWidth().then(if (checked || (c.checked !in c.options && option == c.options.firstOrNull())) Modifier.focusRequester(focus) else Modifier),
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
