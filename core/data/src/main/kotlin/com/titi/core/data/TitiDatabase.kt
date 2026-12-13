package com.titi.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaylistEntity::class, ChannelEntity::class, EpgSourceEntity::class, ProgramEntity::class, EpgOverrideEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class TitiDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun channels(): ChannelDao
    abstract fun epg(): EpgDao

    companion object {
        fun open(context: Context): TitiDatabase = Room.databaseBuilder(context, TitiDatabase::class.java, "titi.db").build()
    }
}
