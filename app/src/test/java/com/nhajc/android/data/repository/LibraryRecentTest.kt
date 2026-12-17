package com.nhajc.android.data.repository

import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryRecentTest {
    private val saved = Instant.fromEpochMilliseconds(100)
    private val localSave = Instant.fromEpochMilliseconds(200)
    private val offlinePlay = Instant.fromEpochMilliseconds(300)
    private val laterActivity = Instant.fromEpochMilliseconds(400)

    @Test
    fun keepsOfflinePlaybackWhenTheServerConfirmsASave() {
        assertEquals(offlinePlay, recent(saved, saved, localSave, offlinePlay))
    }

    @Test
    fun replacesTheProvisionalSaveTimeWithTheServerTime() {
        assertEquals(saved, recent(saved, null, localSave, localSave))
    }

    @Test
    fun usesNewerServerActivity() {
        assertEquals(laterActivity, recent(saved, laterActivity, localSave, offlinePlay))
    }

    @Test
    fun clearsRecentOnRemovalAndUsesTheNewTimeOnResave() {
        assertNull(recent(null, null, saved, offlinePlay))
        assertEquals(laterActivity, recent(laterActivity, null, saved, offlinePlay))
    }
}
