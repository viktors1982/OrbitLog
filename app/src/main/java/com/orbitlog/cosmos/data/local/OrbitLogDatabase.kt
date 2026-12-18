package com.orbitlog.cosmos.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ObservationEntity::class,
        CachedTleEntity::class,
        SpaceWeatherSnapshotEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class OrbitLogDatabase : RoomDatabase() {
    abstract fun observationDao(): ObservationDao
    abstract fun cachedTleDao(): CachedTleDao
    abstract fun spaceWeatherDao(): SpaceWeatherDao

    companion object {
        private const val DB_NAME = "orbitlog.db"

        fun create(context: Context): OrbitLogDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OrbitLogDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
