package com.nhajc.android.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

object LibraryQueryMigration : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("DROP VIEW WantedSongs")
        connection.execSQL("ALTER TABLE QueueItems RENAME TO QueueSongs")
        connection.execSQL("DROP INDEX index_QueueItems_songId")
        connection.execSQL("CREATE INDEX index_QueueSongs_songId ON QueueSongs(songId)")
        connection.execSQL("DROP INDEX index_Songs_releaseId")
        connection.execSQL("CREATE INDEX index_Songs_releaseId_trackNumber_id ON Songs(releaseId, trackNumber, id)")
    }
}
