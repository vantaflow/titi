package com.titi.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert

@Dao
interface PlannerDao {
    @Upsert suspend fun upsertRecording(r: RecordingEntity)
    @Query("SELECT * FROM recordings WHERE id = :id") suspend fun recording(id: String): RecordingEntity?
    @Query("SELECT * FROM recordings ORDER BY start DESC") suspend fun recordings(): List<RecordingEntity>
    @Query("SELECT * FROM recordings WHERE state = 'SCHEDULED' ORDER BY start") suspend fun scheduled(): List<RecordingEntity>
    @Query("DELETE FROM recordings WHERE id = :id") suspend fun deleteRecording(id: String)

    @Upsert suspend fun upsertReminder(r: ReminderEntity)
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun reminder(id: String): ReminderEntity?
    @Query("SELECT * FROM reminders ORDER BY programStart") suspend fun reminders(): List<ReminderEntity>
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun deleteReminder(id: String)
    @Query("DELETE FROM reminders WHERE programStart < :before") suspend fun deleteRemindersBefore(before: Long)
}

/** Conversion des énumérations en texte pour Room. */
class PlannerConverters {
    @TypeConverter fun repeatToText(r: Repeat): String = r.name
    @TypeConverter fun textToRepeat(t: String): Repeat = Repeat.entries.firstOrNull { it.name == t } ?: Repeat.NONE
    @TypeConverter fun stateToText(s: RecordingState): String = s.name
    @TypeConverter fun textToState(t: String): RecordingState = RecordingState.entries.firstOrNull { it.name == t } ?: RecordingState.FAILED
}

/**
 * Base à part pour les enregistrements et les rappels : elle ne dépend pas des listes (rangée par liste + nom de
 * chaîne) et n'est jamais effacée quand la base des chaînes change de structure.
 */
@Database(entities = [RecordingEntity::class, ReminderEntity::class], version = 1, exportSchema = false)
@TypeConverters(PlannerConverters::class)
abstract class PlannerDatabase : RoomDatabase() {
    abstract fun planner(): PlannerDao

    companion object {
        fun open(context: Context): PlannerDatabase = Room.databaseBuilder(context, PlannerDatabase::class.java, "titi-planner.db").build()
    }
}
