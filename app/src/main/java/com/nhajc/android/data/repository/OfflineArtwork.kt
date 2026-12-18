package com.nhajc.android.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Log
import coil3.SingletonImageLoader
import com.nhajc.android.data.datastore.SessionDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

private const val MAX_COVER_BYTES = 5 * 1024 * 1024L
private const val TAG = "OfflineArtwork"

@Singleton
class OfflineArtwork @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("base") private val client: OkHttpClient,
    private val session: SessionDataStore
) {
    internal val account = session.activeAccountId
    private val updates = MutableStateFlow(0)
    internal val revision = updates.asStateFlow()

    internal suspend fun resolve(accountId: Uuid, url: String): File? = withContext(Dispatchers.IO) {
        cachedFile(accountId, url)?.file
    }

    internal suspend fun fetch(accountId: Uuid, url: String) {
        try {
            val image = withContext(Dispatchers.IO) {
                if (cachedFile(accountId, url) != null) return@withContext null

                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    val body = response.body ?: return@use null
                    if (!response.isSuccessful || body.contentLength() > MAX_COVER_BYTES) {
                        return@use null
                    }
                    val source = body.source()
                    if (source.request(MAX_COVER_BYTES + 1)) return@use null
                    val bytes = source.readByteArray()
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    val format = CoverFormat.entries.firstOrNull { it.mime == options.outMimeType }
                    if (format == null || options.outWidth <= 0 || options.outHeight <= 0) {
                        return@use null
                    }
                    CoverBytes(bytes, format)
                }
            } ?: return

            session.accountMutex.withLock {
                if (account.first() == accountId) {
                    withContext(Dispatchers.IO) {
                        write(fileFor(accountId, url, image.format), image.bytes)
                    }
                }
            }
        } catch (exception: IOException) {
            Log.d(TAG, "Could not store offline artwork", exception)
        }
    }

    internal suspend fun cachedCover(accountId: Uuid, url: String?): CachedCover? =
        withContext(Dispatchers.IO) { url?.let { cachedFile(accountId, it) } }

    // The caller holds the account lock while it creates and replaces the playlist.
    internal suspend fun storeCopy(accountId: Uuid, url: String, cover: CachedCover) {
        try {
            withContext(Dispatchers.IO) {
                write(fileFor(accountId, url, cover.format), cover.file.readBytes())
            }
        } catch (exception: IOException) {
            Log.d(TAG, "Could not store the copied artwork locally", exception)
        }
    }

    internal suspend fun clear(accountId: Uuid) = withContext(Dispatchers.IO) {
        if (!directory(accountId).deleteRecursively()) {
            throw IOException("Could not clear offline artwork for the previous account")
        }
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
        updates.update { it + 1 }
    }

    private fun directory(accountId: Uuid): File = File(context.noBackupFilesDir, "offline-artwork/$accountId")

    private fun fileFor(accountId: Uuid, url: String, format: CoverFormat): File {
        val path = url.substringBefore('?')
        val key = MessageDigest.getInstance("SHA-256").digest(path.encodeToByteArray()).toHexString()
        return File(directory(accountId), "$key.${format.extension}")
    }

    private fun cachedFile(accountId: Uuid, url: String): CachedCover? {
        for (format in CoverFormat.entries) {
            val file = fileFor(accountId, url, format)
            if (file.isFile) return CachedCover(file, format)
        }
        return null
    }

    private fun write(file: File, bytes: ByteArray) {
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(bytes)
            atomic.finishWrite(output)
        } catch (exception: IOException) {
            atomic.failWrite(output)
            throw exception
        }
        updates.update { it + 1 }
    }
}

internal enum class CoverFormat(val extension: String, val mime: String) {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png")
}

private data class CoverBytes(val bytes: ByteArray, val format: CoverFormat)

internal data class CachedCover(val file: File, val format: CoverFormat) {
    fun asPart(): MultipartBody.Part = MultipartBody.Part.createFormData(
        "file",
        "cover.${format.extension}",
        file.asRequestBody(format.mime.toMediaType())
    )
}
