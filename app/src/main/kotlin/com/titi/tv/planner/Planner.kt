package com.titi.tv.planner

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.titi.core.data.ChannelEntity
import com.titi.core.data.PlannerDatabase
import com.titi.core.data.PlannerRules
import com.titi.core.data.RecordingEntity
import com.titi.core.data.RecordingState
import com.titi.core.data.ReminderEntity
import com.titi.core.data.Repeat
import java.util.UUID

/**
 * Enregistrements et rappels : crée, programme (alarme exacte qui réveille la box), annule, reprogramme tout
 * (démarrage de la box, changement d'heure). Le travail lui-même est fait par RecordingService et ReminderActivity.
 */
class Planner(private val context: Context, val db: PlannerDatabase) {
    private val dao get() = db.planner()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("titi-planner", Context.MODE_PRIVATE)

    var settings: PlannerSettings
        get() = PlannerSettings.load(prefs)
        set(value) = value.save(prefs)

    // ---------- Enregistrements ----------

    /** Enregistrement immédiat : 1 h ou jusqu'à la fin du programme en cours. */
    suspend fun recordNow(c: ChannelEntity, title: String, programEnd: Long?, untilEnd: Boolean): RecordingEntity {
        val (start, end) = PlannerRules.instant(System.currentTimeMillis(), programEnd, untilEnd)
        val r = RecordingEntity(UUID.randomUUID().toString(), c.playlistId, c.name, title, start, end)
        dao.upsertRecording(r)
        RecordingService.start(context, r.id)
        return r
    }

    /** Programme l'enregistrement d'un programme futur (marges des réglages) ou personnalisé. */
    suspend fun schedule(c: ChannelEntity, title: String, start: Long, end: Long, repeat: Repeat = Repeat.NONE, withMargins: Boolean = true): RecordingEntity {
        val s = settings
        val (from, to) = if (withMargins) PlannerRules.scheduled(start, end, s.marginBeforeMin, s.marginAfterMin) else start to end
        val r = RecordingEntity(UUID.randomUUID().toString(), c.playlistId, c.name, title, from, to, repeat)
        dao.upsertRecording(r)
        arm(r)
        return r
    }

    /** Arrête un enregistrement en cours : ce qui est déjà écrit est gardé (état « terminé »). */
    fun stop(r: RecordingEntity) = RecordingService.stop(context, r.id)

    /** Arrête un enregistrement en cours, ou annule un enregistrement programmé. */
    suspend fun stopOrCancel(r: RecordingEntity) = if (r.state == RecordingState.RECORDING) stop(r) else cancel(r)

    suspend fun cancel(r: RecordingEntity) {
        alarms.cancel(recordingIntent(r.id))
        if (r.state == RecordingState.RECORDING) RecordingService.stop(context, r.id)
        dao.upsertRecording(r.copy(state = RecordingState.CANCELED))
    }

    suspend fun delete(r: RecordingEntity) {
        alarms.cancel(recordingIntent(r.id))
        if (r.state == RecordingState.RECORDING) RecordingService.stop(context, r.id)
        RecordingStorage.delete(r.file)
        dao.deleteRecording(r.id)
    }

    suspend fun recordings(): List<RecordingEntity> = dao.recordings()

    /** Après un enregistrement répété : programme la prochaine occurrence. */
    suspend fun scheduleNext(r: RecordingEntity) {
        val (start, end) = PlannerRules.next(r, System.currentTimeMillis()) ?: return
        val next = r.copy(id = UUID.randomUUID().toString(), start = start, end = end, state = RecordingState.SCHEDULED, file = null, bytes = 0, note = null)
        dao.upsertRecording(next)
        arm(next)
    }

    // ---------- Rappels ----------

    suspend fun remind(c: ChannelEntity, title: String, programStart: Long): ReminderEntity {
        val r = ReminderEntity(UUID.randomUUID().toString(), c.playlistId, c.name, title, programStart, PlannerRules.reminderAt(programStart, settings.remindBeforeMin))
        dao.upsertReminder(r)
        armReminder(r)
        return r
    }

    suspend fun deleteReminder(r: ReminderEntity) {
        alarms.cancel(reminderIntent(r.id))
        dao.deleteReminder(r.id)
    }

    suspend fun reminders(): List<ReminderEntity> {
        dao.deleteRemindersBefore(System.currentTimeMillis() - 3_600_000)
        return dao.reminders()
    }

    // ---------- Alarmes ----------

    /** Reprogramme tout (démarrage de la box, changement d'heure) ; un enregistrement manqué est marqué « échoué ». */
    suspend fun rescheduleAll() {
        val now = System.currentTimeMillis()
        for (r in dao.scheduled()) {
            when {
                r.end <= now -> { dao.upsertRecording(r.copy(state = RecordingState.FAILED, note = "Box éteinte à l'heure prévue")); scheduleNext(r) }
                // Au démarrage de la box, Android peut refuser un service de premier plan : l'enregistrement est alors marqué échoué.
                r.start <= now -> runCatching { RecordingService.start(context, r.id) }.onFailure {
                    dao.upsertRecording(r.copy(state = RecordingState.FAILED, note = "Android a refusé de démarrer l'enregistrement"))
                }
                else -> arm(r)
            }
        }
        for (r in dao.reminders()) if (r.remindAt > now) armReminder(r)
    }

    private fun arm(r: RecordingEntity) = setExact(r.start, recordingIntent(r.id))
    private fun armReminder(r: ReminderEntity) = setExact(r.remindAt, reminderIntent(r.id))

    /** Alarme exacte qui réveille la box ; sans autorisation d'alarme exacte (Android 12), une alarme approchée. */
    private fun setExact(at: Long, intent: PendingIntent) {
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exactAllowed && settings.wakeUp) alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, null), intent)
        else if (exactAllowed) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    private fun recordingIntent(id: String) = PendingIntent.getBroadcast(
        context, id.hashCode(), Intent(context, PlannerReceiver::class.java).setAction(PlannerReceiver.ACTION_RECORD).putExtra(PlannerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun reminderIntent(id: String) = PendingIntent.getBroadcast(
        context, id.hashCode() xor 0x5EED, Intent(context, PlannerReceiver::class.java).setAction(PlannerReceiver.ACTION_REMIND).putExtra(PlannerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
