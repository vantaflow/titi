package com.titi.tv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Horloge discrète dans un coin de l'écran (position et date réglées dans Réglages › Apparence). */
@Composable
fun Clock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000 - now % 1_000) } }
    val pattern = if (TitiColors.clockDate) "EEE d MMM  HH:mm" else "HH:mm"
    Box(Modifier.fillMaxSize()) {
        Text(
            SimpleDateFormat(pattern, Locale.FRANCE).format(Date(now)),
            color = Color.White,
            fontSize = 15.sp,
            modifier = Modifier
                .align(if (TitiColors.clockPosition == "En haut à gauche") Alignment.TopStart else Alignment.TopEnd)
                .padding(18.dp)
                .background(Color(0x66000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
