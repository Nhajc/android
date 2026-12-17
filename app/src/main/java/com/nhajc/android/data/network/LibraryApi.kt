package com.nhajc.android.data.network

import com.nhajc.android.data.network.model.SyncRequest
import com.nhajc.android.data.network.model.SyncResponse
import kotlin.uuid.Uuid
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface LibraryApi {
    @POST("library/sync")
    suspend fun sync(@Body request: SyncRequest): SyncResponse

    @PUT("library/releases/{id}")
    suspend fun saveRelease(@Path("id") id: Uuid)

    @DELETE("library/releases/{id}")
    suspend fun unsaveRelease(@Path("id") id: Uuid)

    @PUT("library/playlists/{id}")
    suspend fun savePlaylist(@Path("id") id: Uuid)

    @DELETE("library/playlists/{id}")
    suspend fun removePlaylist(@Path("id") id: Uuid)

    @PUT("library/artists/{id}")
    suspend fun followArtist(@Path("id") id: Uuid)

    @DELETE("library/artists/{id}")
    suspend fun unfollowArtist(@Path("id") id: Uuid)

    @PUT("library/songs/{id}")
    suspend fun favoriteSong(@Path("id") id: Uuid)

    @DELETE("library/songs/{id}")
    suspend fun unfavoriteSong(@Path("id") id: Uuid)
}
