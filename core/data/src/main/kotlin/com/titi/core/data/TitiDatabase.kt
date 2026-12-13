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
    version = 2,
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
        /**
         * Base de la télé. Avant la version 1.0, un changement de structure efface la base (fallbackToDestructiveMigration) :
         * les listes reviennent toutes seules du site. À partir de la 1.0, chaque changement aura sa migration.
         */
        fun open(context: Context): TitiDatabase = Room.databaseBuilder(context, TitiDatabase::class.java, "titi.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}
