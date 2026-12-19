package com.nhajc.android.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.nhajc.android.data.model.QueueState
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QueueDataStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("queue.preferences_pb") }
    }

    @After
    fun closeStore() {
        scope.cancel()
    }

    @Test
    fun persistsBothKeysAndResetsForAnotherAccount() = runBlocking {
        val store = QueueDataStore(preferences)
        assertEquals(QueueState(), store.getState())

        val state = QueueState(4, 12345L)
        store.setState(state)
        assertEquals(
            preferencesOf(intPreferencesKey("position") to 4, longPreferencesKey("song_elapsed_ms") to 12345L),
            preferences.data.first()
        )
        assertEquals(state, store.getState())

        store.setState(QueueState())
        assertEquals(QueueState(), store.getState())
    }

    @Test
    fun readsBothKeysFromOneSnapshot() = runBlocking {
        var reads = 0
        val snapshots = object : DataStore<Preferences> by preferences {
            override val data = flow {
                reads++
                emit(
                    preferencesOf(
                        intPreferencesKey("position") to reads,
                        longPreferencesKey("song_elapsed_ms") to reads * 1000L
                    )
                )
            }
        }
        assertEquals(QueueState(1, 1000L), QueueDataStore(snapshots).getState())
        assertEquals(1, reads)
    }

    @Test
    fun onlyReadIoErrorsFallBackToDefaults() = runBlocking {
        var failure: Exception = IOException()
        val failing = object : DataStore<Preferences> by preferences {
            override val data = flow<Preferences> { throw failure }
        }
        val store = QueueDataStore(failing)
        assertEquals(QueueState(), store.getState())
        failure = IllegalStateException()
        assertSame(failure, runCatching { store.getState() }.exceptionOrNull())
    }
}
