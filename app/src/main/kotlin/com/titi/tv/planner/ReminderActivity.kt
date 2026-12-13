package com.titi.tv.planner

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.titi.core.data.ReminderEntity
import com.titi.tv.MainActivity
import com.titi.tv.TitiApp
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fenêtre de rappel, par-dessus ce qui est à l'écran (et la box réveillée si besoin) : programme, chaîne,
 * compte à rebours ; à la fin du délai, l'action par défaut (regarder ou ignorer) s'applique.
 */
class ReminderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true) }
        val graph = (application as TitiApp).graph
        val id = intent.getStringExtra(EXTRA_ID) ?: return finish()
        var reminder by mutableStateOf<ReminderEntity?>(null)
        lifecycleScope.launch { reminder = withContext(Dispatchers.IO) { graph.planner.db.planner().reminder(id) } ?: run { finish(); null } }
        val settings = graph.planner.settings
        setContent {
            val r = reminder ?: return@setContent
            var left by remember { mutableIntStateOf(settings.popupSec) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                while (left > 0) { delay(1_000); left-- }
                if (settings.watchByDefault) watch(r) else dismiss(r)
            }
            Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(520.dp).background(TitiColors.Surface, RoundedCornerShape(16.dp)).padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Rappel", color = TitiColors.Accent, fontSize = 16.sp)
                    Text(r.title, color = TitiColors.Text, fontSize = 24.sp)
                    Text("${r.channelName}  ·  ${clock(r.programStart)}", color = TitiColors.TextMuted, fontSize = 16.sp)
                    Text((if (settings.watchByDefault) "Lecture" else "Fermeture") + " dans $left s", color = TitiColors.TextMuted, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { watch(r) }, modifier = Modifier.focusRequester(focus)) { Text("Regarder") }
                        Button(onClick = { dismiss(r) }) { Text("Ignorer") }
                    }
                }
            }
        }
    }

    private fun watch(r: ReminderEntity) {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_WATCH, "${r.playlistId}|${r.channelName}"))
        dismiss(r)
    }

    private fun dismiss(r: ReminderEntity) {
        val graph = (application as TitiApp).graph
        lifecycleScope.launch { withContext(Dispatchers.IO) { graph.planner.db.planner().deleteReminder(r.id) }; finish() }
    }

    private fun clock(t: Long) = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(t))

    companion object {
        private const val EXTRA_ID = "id"
        fun show(context: Context, id: String) {
            runCatching { context.startActivity(Intent(context, ReminderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_ID, id)) }
        }
    }
}
