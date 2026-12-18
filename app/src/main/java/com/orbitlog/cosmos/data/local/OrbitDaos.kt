package com.orbitlog.cosmos.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ObservationDao {
    @Query("SELECT * FROM observations ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM observations ORDER BY timestampMs DESC")
    suspend fun getAllDesc(): List<ObservationEntity>

    @Query("SELECT DISTINCT targetId FROM observations WHERE targetId GLOB 'M[0-9]*'")
    fun observeObservedMessierIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ObservationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ObservationEntity>)

    @Query("DELETE FROM observations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM observations WHERE isDemo = 1")
    suspend fun deleteDemoEntries()
}

@Dao
interface CachedTleDao {
    @Query("SELECT * FROM cached_tles ORDER BY name ASC")
    fun observeAll(): Flow<List<CachedTleEntity>>

    @Query("SELECT * FROM cached_tles ORDER BY name ASC")
    suspend fun getAll(): List<CachedTleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedTleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedTleEntity>)

    @Query("SELECT COUNT(*) FROM cached_tles")
    suspend fun count(): Int
}

@Dao
interface SpaceWeatherDao {
    @Query("SELECT * FROM space_weather_snapshots ORDER BY timestampMs DESC LIMIT 1")
    fun observeLatest(): Flow<SpaceWeatherSnapshotEntity?>

    @Query("SELECT * FROM space_weather_snapshots ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatest(): SpaceWeatherSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SpaceWeatherSnapshotEntity): Long

    @Query("DELETE FROM space_weather_snapshots WHERE isDemo = 1")
    suspend fun deleteDemoSnapshots()
}
