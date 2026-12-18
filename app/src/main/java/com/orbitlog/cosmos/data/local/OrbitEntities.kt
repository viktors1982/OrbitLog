package com.orbitlog.cosmos.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "observations",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["targetId"])
    ]
)
data class ObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetId: String,
    val targetName: String,
    val targetType: String,
    val timestampMs: Long,
    val observerLatDeg: Double,
    val observerLonDeg: Double,
    val locationLabel: String,
    val bortleClass: Int,
    val seeingRating: Int,
    val transparencyRating: Int,
    val opticEquipment: String,
    val notes: String,
    val isDemo: Boolean = false
)

@Entity(tableName = "cached_tles")
data class CachedTleEntity(
    @PrimaryKey val noradId: Int,
    val name: String,
    val line1: String,
    val line2: String,
    val epochMillis: Long,
    val fetchedAtMs: Long,
    val source: String
)

@Entity(
    tableName = "space_weather_snapshots",
    indices = [Index(value = ["timestampMs"])]
)
data class SpaceWeatherSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val kpIndex: Double,
    val gScale: String,
    val source: String,
    val isDemo: Boolean = false
)
