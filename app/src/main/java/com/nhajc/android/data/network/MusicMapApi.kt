package com.nhajc.android.data.network

import com.nhajc.android.data.network.model.MusicArtistAssignment
import com.nhajc.android.data.network.model.MusicBatchResponse
import com.nhajc.android.data.network.model.MusicCandidateResponse
import com.nhajc.android.data.network.model.MusicCatalogResponse
import com.nhajc.android.data.network.model.MusicDetailResponse
import com.nhajc.android.data.network.model.MusicListenBatch
import com.nhajc.android.data.network.model.MusicOverviewResponse
import com.nhajc.android.data.network.model.MusicPlaylistAssignments
import com.nhajc.android.data.network.model.MusicPreferencesRequest
import com.nhajc.android.data.network.model.MusicPreferencesResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MusicMapApi {
    @GET("music-map/regions")
    suspend fun catalog(): MusicCatalogResponse

    @GET("music-map/overview")
    suspend fun overview(@Query("period") period: String): MusicOverviewResponse

    @GET("music-map/regions/{code}")
    suspend fun detail(
        @Path("code") code: String,
        @Query("period") period: String,
        @Query("snapshotId") snapshotId: String?
    ): MusicDetailResponse

    @GET("users/me/music-map-preferences")
    suspend fun preferences(): MusicPreferencesResponse

    @PUT("users/me/music-map-preferences")
    suspend fun preferences(@Body request: MusicPreferencesRequest): MusicPreferencesResponse

    @POST("music-map/listening-events")
    suspend fun listen(@Body batch: MusicListenBatch): MusicBatchResponse

    @GET("admin/music-map/catalog")
    suspend fun candidates(@Query("type") type: String, @Query("q") query: String): List<MusicCandidateResponse>

    @POST("admin/music-map/regions/{code}/artists")
    suspend fun assignArtist(@Path("code") code: String, @Body body: MusicArtistAssignment)

    @PUT("admin/music-map/regions/{code}/artists/{id}")
    suspend fun editArtist(@Path("code") code: String, @Path("id") id: String, @Body body: MusicArtistAssignment)

    @DELETE("admin/music-map/artist-regions/{id}")
    suspend fun removeArtist(@Path("id") id: String)

    @PUT("admin/music-map/regions/{code}/playlists")
    suspend fun playlists(@Path("code") code: String, @Body body: MusicPlaylistAssignments)

    @POST("admin/music-map/rebuild")
    suspend fun rebuild(): Map<String, String>
}
