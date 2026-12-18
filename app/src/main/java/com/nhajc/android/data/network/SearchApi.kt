package com.nhajc.android.data.network

import com.nhajc.android.data.network.model.ArtistSummaryResponse
import com.nhajc.android.data.network.model.GenreResponse
import com.nhajc.android.data.network.model.PlaylistSummaryResponse
import com.nhajc.android.data.network.model.ReleaseSummaryResponse
import com.nhajc.android.data.network.model.Slice
import com.nhajc.android.data.network.model.SongResponse
import com.nhajc.android.data.network.model.TypedItemResponse
import retrofit2.http.GET
import retrofit2.http.Query

interface SearchApi {
    @GET("search")
    suspend fun search(
        @Query("q") q: String,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<TypedItemResponse>

    @GET("search/songs")
    suspend fun searchSongs(
        @Query("q") q: String,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<SongResponse>

    @GET("search/releases")
    suspend fun searchReleases(
        @Query("q") q: String?,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<ReleaseSummaryResponse>

    @GET("search/playlists")
    suspend fun searchPlaylists(
        @Query("q") q: String,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<PlaylistSummaryResponse>

    @GET("search/artists")
    suspend fun searchArtists(
        @Query("q") q: String?,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<ArtistSummaryResponse>

    @GET("search/genres")
    suspend fun searchGenres(
        @Query("q") q: String?,
        @Query("page") page: Int,
        @Query("size") size: Int
    ): Slice<GenreResponse>
}
