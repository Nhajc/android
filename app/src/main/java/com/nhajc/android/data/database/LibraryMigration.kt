package com.nhajc.android.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

internal object LibraryMigration : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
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
}
