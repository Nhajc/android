package com.nhajc.android.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class AppDatabaseMigration {
    val all = arrayOf(
        Migration(1, 2) { addLibraryMetadata(it) },
        Migration(2, 3) { createMusicMapTables(it) },
        Migration(3, 4) { dropObsoleteMusicMapTables(it) },
        Migration(4, 5) { updateLibraryQueriesAndOutbox(it) },
        Migration(5, 6) { renameQueue(it) }
    )

    private fun addLibraryMetadata(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE Artists ADD COLUMN lastActivityAt INTEGER")
        connection.execSQL("UPDATE Artists SET lastActivityAt = followedAt")
        connection.execSQL("ALTER TABLE Songs ADD COLUMN lastActivityAt INTEGER")
        connection.execSQL("UPDATE Songs SET lastActivityAt = favoritedAt")
        for (table in listOf("Artists", "Releases", "Songs", "Playlists")) {
            connection.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER")
        }
        connection.execSQL("ALTER TABLE Releases ADD COLUMN songCount INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE QueueItems ADD COLUMN sourceType TEXT")
        connection.execSQL("ALTER TABLE QueueItems ADD COLUMN sourceId BLOB")
        for (table in listOf("Releases", "Playlists")) {
            connection.execSQL("ALTER TABLE $table ADD COLUMN savedAt INTEGER")
            connection.execSQL("UPDATE $table SET savedAt = lastActivityAt")
        }
    }

    private fun createMusicMapTables(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS MusicMapCache (owner TEXT NOT NULL, cacheKey TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(owner,cacheKey))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS MusicMapPreferences (owner TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(owner))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS MusicMapOutbox (id TEXT NOT NULL, owner TEXT NOT NULL, payload TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS MusicMapProgress (owner TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(owner))"
        )
    }

    private fun dropObsoleteMusicMapTables(connection: SQLiteConnection) {
        connection.execSQL("DROP TABLE MusicMapCache")
        connection.execSQL("DROP TABLE MusicMapPreferences")
        connection.execSQL("DROP TABLE MusicMapProgress")
    }

    private fun updateLibraryQueriesAndOutbox(connection: SQLiteConnection) {
        connection.execSQL("DROP VIEW WantedSongs")
        connection.execSQL("ALTER TABLE QueueItems RENAME TO QueueSongs")
        connection.execSQL("DROP INDEX index_QueueItems_songId")
        connection.execSQL("CREATE INDEX index_QueueSongs_songId ON QueueSongs(songId)")
        connection.execSQL("DROP INDEX index_Songs_releaseId")
        connection.execSQL("CREATE INDEX index_Songs_releaseId_trackNumber_id ON Songs(releaseId, trackNumber, id)")
        migrateOutbox(connection)
    }

    private fun renameQueue(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE QueueSongs RENAME TO QueuedSongs")
        connection.execSQL("ALTER TABLE QueuedSongs RENAME COLUMN sourceType TO collectionType")
        connection.execSQL("ALTER TABLE QueuedSongs RENAME COLUMN sourceId TO collectionId")
        connection.execSQL("DROP INDEX index_QueueSongs_songId")
        connection.execSQL("CREATE INDEX index_QueuedSongs_songId ON QueuedSongs(songId)")
    }

    private fun migrateOutbox(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE MusicMapOutbox5 (
                id BLOB NOT NULL PRIMARY KEY, ownerId BLOB NOT NULL, songId BLOB NOT NULL,
                confirmationId BLOB NOT NULL, epoch BLOB NOT NULL, startedAt INTEGER NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        connection.prepare("SELECT id, owner, payload, createdAt FROM MusicMapOutbox").use { rows ->
            connection.prepare("INSERT INTO MusicMapOutbox5 VALUES (?, ?, ?, ?, ?, ?, ?)").use { insert ->
                while (rows.step()) {
                    val event = json.decodeFromString<OutboxEventV4>(rows.getText(2))
                    val id = Uuid.parse(rows.getText(0))
                    check(id == Uuid.parse(event.id)) { "Mismatched Music Map event ID" }
                    insert.bindBlob(1, id.toByteArray())
                    insert.bindBlob(2, Uuid.parse(rows.getText(1)).toByteArray())
                    insert.bindBlob(3, Uuid.parse(event.songId).toByteArray())
                    insert.bindBlob(4, Uuid.parse(event.confirmationId).toByteArray())
                    insert.bindBlob(5, Uuid.parse(event.epoch).toByteArray())
                    insert.bindLong(6, Instant.parse(event.startedAt).toEpochMilliseconds())
                    insert.bindLong(7, rows.getLong(3))
                    insert.step()
                    insert.reset()
                }
            }
        }
        connection.execSQL("DROP TABLE MusicMapOutbox")
        connection.execSQL("ALTER TABLE MusicMapOutbox5 RENAME TO MusicMapOutbox")
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class OutboxEventV4(
        val id: String,
        val songId: String,
        val confirmationId: String,
        val epoch: String,
        val startedAt: String
    )
}
