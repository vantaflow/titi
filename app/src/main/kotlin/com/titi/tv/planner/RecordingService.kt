package com.titi.tv.planner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.titi.core.data.RecordingState
import com.titi.core.player.StreamRecorder
import com.titi.core.data.PlannerRules
import com.titi.tv.TitiApp
import com.titi.tv.app.StreamUrls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Service de premier plan qui fait les enregistrements (plusieurs à la fois si le fournisseur le permet) :
 * il retrouve la chaîne, ouvre le fichier (partage SMB ou box), copie le flux jusqu'à l'heure de fin, puis note le
 * résultat et programme la répétition suivante. La box ne se met pas en veille pendant ce temps (WakeLock).
 */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        val id = intent?.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY
        when (intent.action) {
            ACTION_STOP -> jobs.remove(id)?.cancel()
            else -> if (!jobs.containsKey(id)) jobs[id] = scope.launch { record(id) }.also { it.invokeOnCompletion { jobs.remove(id); stopIfIdle() } }
        }
        return START_NOT_STICKY
    }

    private suspend fun record(id: String) {
        val graph = (application as TitiApp).graph
        val dao = graph.planner.db.planner()
        val r = dao.recording(id) ?: return
        if (r.state == RecordingState.CANCELED) return
        val playlist = graph.db.playlists().byId(r.playlistId)
        val channel = graph.db.channels().visible(r.playlistId).firstOrNull { it.name == r.channelName }
        if (playlist == null || channel == null) {
            dao.upsertRecording(r.copy(state = RecordingState.FAILED, note = "Chaîne introuvable dans la liste"))
            return
        }
        val target = runCatching { RecordingStorage.open(this, graph.planner.settings.smb, PlannerRules.fileName(r.title, r.start)) }.getOrElse {
            dao.upsertRecording(r.copy(state = RecordingState.FAILED, note = "Impossible d'écrire le fichier"))
            return
        }
        dao.upsertRecording(r.copy(state = RecordingState.RECORDING, file = target.location, note = target.note))
        Log.i("TITI", "enregistrement : début (${r.title})")
        val result = runCatching { target.use { StreamRecorder(graph.http).record(StreamUrls(graph.secretBox).playable(channel, playlist, graph.http), it.out, until = r.end) } }
        val latest = dao.recording(id) ?: return
        val state = when {
            latest.state == RecordingState.CANCELED -> RecordingState.CANCELED
            result.isSuccess -> RecordingState.DONE
            // Arrêté à la main avant la fin : ce qui est écrit est gardé.
            result.exceptionOrNull() is kotlinx.coroutines.CancellationException -> RecordingState.DONE
            else -> RecordingState.FAILED
        }
        dao.upsertRecording(latest.copy(state = state, bytes = result.getOrNull() ?: java.io.File(target.location).takeIf { it.exists() }?.length() ?: 0,
            note = latest.note ?: result.exceptionOrNull()?.takeIf { it !is kotlinx.coroutines.CancellationException }?.let { "Flux interrompu : ${it.message}" }))
        Log.i("TITI", "enregistrement : fin ($state)")
        graph.planner.scheduleNext(latest)
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Enregistrements", NotificationManager.IMPORTANCE_LOW))
        val notification = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this))
            .setContentTitle("TITI enregistre")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIFICATION_ID, notification)
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "titi:enregistrement").apply { acquire(12 * 3_600_000L) }
        }
    }

    private fun stopIfIdle() {
        if (jobs.isEmpty()) {
            wakeLock?.takeIf { it.isHeld }?.release()
            wakeLock = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "recordings"
        private const val NOTIFICATION_ID = 7
        private const val EXTRA_ID = "id"
        private const val ACTION_STOP = "stop"

        fun start(context: Context, id: String) {
            val i = Intent(context, RecordingService::class.java).putExtra(EXTRA_ID, id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
        }

        fun stop(context: Context, id: String) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, id))
        }
    }
}
