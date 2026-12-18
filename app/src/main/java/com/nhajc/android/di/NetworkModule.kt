package com.nhajc.android.di

import com.nhajc.android.BuildConfig
import com.nhajc.android.data.network.AdminApi
import com.nhajc.android.data.network.AuthApi
import com.nhajc.android.data.network.CatalogApi
import com.nhajc.android.data.network.CommentApi
import com.nhajc.android.data.network.LibraryApi
import com.nhajc.android.data.network.MusicMapApi
import com.nhajc.android.data.network.PlaylistApi
import com.nhajc.android.data.network.SearchApi
import com.nhajc.android.data.network.TokenAuthenticator
import com.nhajc.android.data.network.TokenInterceptor
import com.nhajc.android.data.network.UserApi
import com.nhajc.android.data.network.networkJson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    @Named("base")
    fun baseClient(): OkHttpClient = OkHttpClient()

    @Provides @Singleton
    fun apiClient(
        @Named("base") base: OkHttpClient,
        interceptor: TokenInterceptor,
        authenticator: TokenAuthenticator
    ): OkHttpClient = base.newBuilder()
        // Refresh/login must have request slots even when authenticated calls are waiting on 401.
        .dispatcher(Dispatcher())
        .addInterceptor(interceptor)
        .authenticator(authenticator)
        .build()

    @Provides @Singleton
    fun authApi(@Named("base") client: OkHttpClient): AuthApi = retrofit(client).create()

    @Provides @Singleton
    fun apiRetrofit(client: OkHttpClient): Retrofit = retrofit(client)

    @Provides @Singleton
    fun userApi(retrofit: Retrofit): UserApi = retrofit.create()

    @Provides @Singleton
    fun catalogApi(retrofit: Retrofit): CatalogApi = retrofit.create()

    @Provides @Singleton
    fun libraryApi(retrofit: Retrofit): LibraryApi = retrofit.create()

    @Provides @Singleton
    fun searchApi(retrofit: Retrofit): SearchApi = retrofit.create()

    @Provides @Singleton
    fun musicMapApi(retrofit: Retrofit): MusicMapApi = retrofit.create()

    @Provides @Singleton
    fun commentApi(retrofit: Retrofit): CommentApi = retrofit.create()

    @Provides @Singleton
    fun playlistApi(retrofit: Retrofit): PlaylistApi = retrofit.create()

    @Provides @Singleton
    @Named("admin")
    fun adminRetrofit(client: OkHttpClient): Retrofit = retrofit(
        client.newBuilder()
            .readTimeout(10, TimeUnit.MINUTES)
            .writeTimeout(10, TimeUnit.MINUTES)
            .callTimeout(15, TimeUnit.MINUTES)
            .retryOnConnectionFailure(false)
            .build()
    )

    @Provides @Singleton
    fun adminApi(@Named("admin") retrofit: Retrofit): AdminApi = retrofit.create()
}

private fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
    .baseUrl(BuildConfig.BASE_URL)
    .client(client)
    .addConverterFactory(networkJson.asConverterFactory("application/json".toMediaType()))
    .build()
