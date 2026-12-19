package com.nhajc.android.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nhajc.android.data.model.MusicMapError
import com.nhajc.android.data.model.MusicMapException
import com.nhajc.android.data.repository.MusicMapRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MusicMapWorkerAccess {
    fun musicMapRepository(): MusicMapRepository
}

class MusicMapSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val owner = inputData.getString("owner") ?: return Result.success()
        return try {
            val graph = EntryPointAccessors.fromApplication(applicationContext, MusicMapWorkerAccess::class.java)
            graph.musicMapRepository().sync(owner)
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: MusicMapException) {
            when (error.error) {
                MusicMapError.NETWORK, MusicMapError.SERVER, MusicMapError.INVALID_RESPONSE -> Result.retry()
                else -> Result.success()
            }
        } catch (error: Exception) {
            Log.e("MusicMapSync", "Could not synchronize listening contributions", error)
            Result.retry()
        }
    }
}
