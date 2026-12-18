package com.orbitlog.cosmos.domain

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager

/**
 * Executes the actual Room 2.7.1 exported schema DDL (`1.json`) and DAO SQL queries
 * against real SQLite via sqlite-jdbc to verify schema integrity, indices, upserts,
 * Messier GLOB filtering, and demo-mode isolation without requiring an emulator.
 */
class RoomSchemaSqlTest {

    private fun schemaFile(): File {
        val direct = File("schemas/com.orbitlog.cosmos.data.local.OrbitLogDatabase/1.json")
        if (direct.exists()) return direct
        val fromRoot = File("app/schemas/com.orbitlog.cosmos.data.local.OrbitLogDatabase/1.json")
        if (fromRoot.exists()) return fromRoot
        error("Room schema 1.json not found (cwd=${File(".").absolutePath})")
    }

    @Test
    fun exportedRoomSchemaExecutesAndDaoQueriesFilterMessierAndDemoCorrectly() {
        val schemaJson = JSONObject(schemaFile().readText(Charsets.UTF_8))
        val dbObj = schemaJson.getJSONObject("database")
        assertEquals(1, dbObj.getInt("version"))

        val entities = dbObj.getJSONArray("entities")
        assertEquals(3, entities.length())

        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            conn.createStatement().use { st ->
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i)
                    val tableName = entity.getString("tableName")
                    val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
                    st.execute(createSql)
                    val indices = entity.optJSONArray("indices")
                    if (indices != null) {
                        for (j in 0 until indices.length()) {
                            val idxSql = indices.getJSONObject(j)
                                .getString("createSql")
                                .replace("\${TABLE_NAME}", tableName)
                            st.execute(idxSql)
                        }
                    }
                }
            }

            // Insert Messier targets, planets starting with 'M', NGC objects, and demo entries
            val insertObs = conn.prepareStatement(
                """
                INSERT INTO observations
                (targetId, targetName, targetType, timestampMs, observerLatDeg, observerLonDeg,
                 locationLabel, bortleClass, seeingRating, transparencyRating, opticEquipment, notes, isDemo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            val rows = listOf(
                Triple("M31", "Andromeda Galaxy", 0),
                Triple("M42", "Orion Nebula", 1),
                Triple("M110", "Andromeda Satellite", 0),
                Triple("MARS", "Mars", 0),
                Triple("MERCURY", "Mercury", 0),
                Triple("MOON", "Moon", 0),
                Triple("NGC7000", "North America Nebula", 0)
            )
            rows.forEachIndexed { idx, (tid, name, demo) ->
                insertObs.setString(1, tid)
                insertObs.setString(2, name)
                insertObs.setString(3, "OBJECT")
                insertObs.setLong(4, 1_700_000_000_000L + idx * 1000L)
                insertObs.setDouble(5, 56.9496)
                insertObs.setDouble(6, 24.1052)
                insertObs.setString(7, "Riga, LV")
                insertObs.setInt(8, 5)
                insertObs.setInt(9, 4)
                insertObs.setInt(10, 4)
                insertObs.setString(11, "10x50")
                insertObs.setString(12, "")
                insertObs.setInt(13, demo)
                insertObs.executeUpdate()
            }

            // Execute exact ObservationDao.observeObservedMessierIds() SQL query
            val messierIds = mutableSetOf<String>()
            conn.createStatement().use { st ->
                st.executeQuery("SELECT DISTINCT targetId FROM observations WHERE targetId GLOB 'M[0-9]*'").use { rs ->
                    while (rs.next()) messierIds.add(rs.getString(1))
                }
            }
            assertEquals(setOf("M31", "M42", "M110"), messierIds)

            // Verify demo deletion keeps user entries intact
            conn.createStatement().use { st ->
                st.executeUpdate("DELETE FROM observations WHERE isDemo = 1")
                st.executeQuery("SELECT COUNT(*) FROM observations").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(6, rs.getInt(1))
                }
            }

            // Verify cached_tles UPSERT and space_weather_snapshots latest query
            conn.createStatement().use { st ->
                st.executeUpdate(
                    "INSERT OR REPLACE INTO cached_tles (noradId, name, line1, line2, epochMillis, fetchedAtMs, source) " +
                        "VALUES (25544, 'ISS (ZARYA)', '1...', '2...', 1700000000000, 1700000001000, 'BUNDLED')"
                )
                st.executeUpdate(
                    "INSERT OR REPLACE INTO cached_tles (noradId, name, line1, line2, epochMillis, fetchedAtMs, source) " +
                        "VALUES (25544, 'ISS (ZARYA)', '1new', '2new', 1700086400000, 1700086401000, 'CELESTRAK')"
                )
                st.executeQuery("SELECT COUNT(*), source FROM cached_tles WHERE noradId = 25544").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(1, rs.getInt(1))
                    assertEquals("CELESTRAK", rs.getString(2))
                }

                st.executeUpdate(
                    "INSERT INTO space_weather_snapshots (timestampMs, kpIndex, gScale, source, isDemo) VALUES (1000, 3.0, 'G0', 'NOAA_SWPC', 0)"
                )
                st.executeUpdate(
                    "INSERT INTO space_weather_snapshots (timestampMs, kpIndex, gScale, source, isDemo) VALUES (2000, 6.3, 'G2', 'DEMO', 1)"
                )
                st.executeQuery("SELECT kpIndex, source FROM space_weather_snapshots ORDER BY timestampMs DESC LIMIT 1").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(6.3, rs.getDouble(1), 1e-6)
                    assertEquals("DEMO", rs.getString(2))
                }
            }
        }
    }
}
