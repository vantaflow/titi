package com.titi.tv.ui.pairing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.titi.core.cloud.PairingState
import com.titi.tv.ui.theme.TitiColors

/**
 * Tailles pensées pour l'écran d'une box Full HD, qui fait 960 × 540 dp.
 *
 * Premier lancement : comment ajouter sa liste depuis le téléphone, le code à taper, le QR code.
 * Suit la maquette « Télé : premier lancement » (canevas TITI).
 */
@Composable
fun PairingScreen(state: PairingState, siteUrl: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().background(TitiColors.Background).padding(horizontal = 72.dp, vertical = 48.dp)) {
        Column(Modifier.fillMaxSize()) {
            Brand()
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                when (state) {
                    is PairingState.ShowingCode -> CodeAndQr(state.code, siteUrl)
                    PairingState.Offline -> Offline(onRetry)
                    PairingState.Starting -> Text("Connexion à ${siteHost(siteUrl)}…", color = TitiColors.TextMuted, fontSize = 16.sp)
                    is PairingState.ListsReady -> Text("Liste reçue. Chargement…", color = TitiColors.Text, fontSize = 21.sp)
                }
            }
            }
        }
    }
}

@Composable
private fun Brand() = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(33.dp).background(TitiColors.Accent, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Text("T", color = TitiColors.Background, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.width(10.dp))
    Text("TITI", color = TitiColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun CodeAndQr(code: String, siteUrl: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(21.dp)) {
        Text("Ajoutez votre liste depuis votre téléphone", color = TitiColors.Text, fontSize = 33.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Step(1, "Scannez le QR code, ou allez sur ${siteHost(siteUrl)}")
            Step(2, "Tapez le code ci-dessous")
            Step(3, "Ajoutez votre liste : la télé la reçoit toute seule")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(
                spacedCode(code),
                modifier = Modifier.testTag("code").background(TitiColors.Surface, RoundedCornerShape(14.dp))
                    .border(2.dp, TitiColors.Accent, RoundedCornerShape(14.dp)).padding(horizontal = 24.dp, vertical = 14.dp),
                color = TitiColors.Text, fontSize = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Valable 10 minutes", color = TitiColors.TextMuted, fontSize = 14.sp)
                Text("Un nouveau code s'affiche ensuite", color = TitiColors.TextMuted, fontSize = 14.sp)
            }
        }
        WaitingLine()
    }
    Spacer(Modifier.width(72.dp))
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Qr(pairingUrl(siteUrl, code))
        Text("Scannez avec l'appareil photo", color = TitiColors.TextMuted, fontSize = 12.sp)
    }
}

/** Rappel discret que la télé attend la liste (elle la reçoit toute seule). */
@Composable
private fun WaitingLine() = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).background(TitiColors.Accent, CircleShape))
    Spacer(Modifier.width(8.dp))
    Text("En attente de votre liste…", color = TitiColors.TextMuted, fontSize = 14.sp, maxLines = 1)
}

@Composable
private fun Step(number: Int, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(27.dp).background(TitiColors.SurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
        Text("$number", color = TitiColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.width(12.dp))
    Text(text, color = TitiColors.TextSoft, fontSize = 16.sp)
}

/** QR code dessiné case par case sur fond blanc. */
@Composable
private fun Qr(content: String) {
    val matrix = remember(content) { qrMatrix(content) }
    Box(Modifier.size(210.dp).background(Color.White, RoundedCornerShape(15.dp)).padding(16.dp).testTag("qr")) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / matrix.size
            for (y in matrix.indices) for (x in matrix[y].indices) {
                if (matrix[y][x]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

@Composable
private fun Offline(onRetry: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
    Text("Pas de connexion à Internet", color = TitiColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Text("Vérifiez le câble ou le Wi-Fi de la box, puis réessayez.", color = TitiColors.TextMuted, fontSize = 16.sp)
    Button(onClick = onRetry, modifier = Modifier.testTag("retry")) { Text("Réessayer") }
}

private fun siteHost(url: String) = url.removePrefix("https://").removePrefix("http://")
