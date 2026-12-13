package com.titi.tv.planner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.titi.tv.TitiApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reçoit les alarmes (début d'enregistrement, rappel) et les événements de la box (démarrage, changement d'heure),
 * qui obligent à tout reprogrammer.
 */
class PlannerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TitiApp
        when (intent.action) {
            ACTION_RECORD -> intent.getStringExtra(EXTRA_ID)?.let { RecordingService.start(context, it) }
            ACTION_REMIND -> intent.getStringExtra(EXTRA_ID)?.let { ReminderActivity.show(context, it) }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, "android.intent.action.QUICKBOOT_POWERON" -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try { app.graph.planner.rescheduleAll() } finally { pending.finish() }
                }
                // Démarrage automatique de TITI au lancement de la box (Réglages › Général).
                if (intent.action == Intent.ACTION_BOOT_COMPLETED && context.getSharedPreferences("titi-look", Context.MODE_PRIVATE).getBoolean("autostart", false)) {
                    runCatching { context.startActivity(Intent(context, com.titi.tv.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
    }

    companion object {
        const val ACTION_RECORD = "com.titi.tv.RECORD"
        const val ACTION_REMIND = "com.titi.tv.REMIND"
        const val EXTRA_ID = "id"
    }
}
