package com.nhajc.android.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

internal object MusicMapMigration : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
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
}
