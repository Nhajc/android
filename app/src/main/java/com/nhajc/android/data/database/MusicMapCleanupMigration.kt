package com.nhajc.android.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.nhajc.android.data.datastore.MusicMapDataStore

internal class MusicMapCleanupMigration(private val store: MusicMapDataStore) : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.prepare("SELECT owner,payload FROM MusicMapPreferences").use { rows ->
            while (rows.step()) store.importPreferences(rows.getText(0), rows.getText(1))
        }
        // Outbox events and every Library table remain intact.
        connection.execSQL("DROP TABLE MusicMapCache")
        connection.execSQL("DROP TABLE MusicMapPreferences")
        connection.execSQL("DROP TABLE MusicMapProgress")
    }
}
