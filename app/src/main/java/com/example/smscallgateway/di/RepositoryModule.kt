package com.example.smscallgateway.di

import com.example.smscallgateway.data.local.prefs.GatewayPreferencesRepositoryImpl
import com.example.smscallgateway.data.repository.GatewayLogRepositoryImpl
import com.example.smscallgateway.domain.repository.GatewayLogRepository
import com.example.smscallgateway.domain.repository.GatewayPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(
        impl: GatewayPreferencesRepositoryImpl
    ): GatewayPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindLogRepository(
        impl: GatewayLogRepositoryImpl
    ): GatewayLogRepository
}
