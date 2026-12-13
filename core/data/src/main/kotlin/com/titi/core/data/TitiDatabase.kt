package com.titi.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaylistEntity::class, ChannelEntity::class, EpgSourceEntity::class, ProgramEntity::class, EpgOverrideEntity::class,
        FavoriteEntity::class, CustomGroupEntity::class, CustomGroupMemberEntity::class,
        ChannelPrefEntity::class, GroupPrefEntity::class, ChannelStatsEntity::class,
        RecentEntity::class, HistoryEntity::class,
        ChannelFts::class, ProgramFts::class, SearchHistoryEntity::class,
        VodEntity::class, PlaybackPositionEntity::class, MyListEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class TitiDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun channels(): ChannelDao
    abstract fun epg(): EpgDao
    abstract fun library(): LibraryDao
    abstract fun organize(): OrganizeDao
    abstract fun history(): HistoryDao
    abstract fun search(): SearchDao
    abstract fun vod(): VodDao

    companion object {
        fun open(context: Context): TitiDatabase = Room.databaseBuilder(context, TitiDatabase::class.java, "titi.db").build()
    }
}
