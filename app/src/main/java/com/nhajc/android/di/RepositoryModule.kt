package com.nhajc.android.di

import com.nhajc.android.data.repository.ApiSearchRepository
import com.nhajc.android.data.repository.SearchRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface RepositoryModule {
    @Binds
    @Singleton
    fun bindSearchRepository(repository: ApiSearchRepository): SearchRepository
}
