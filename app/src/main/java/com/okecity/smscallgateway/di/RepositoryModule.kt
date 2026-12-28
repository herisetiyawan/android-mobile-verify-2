package com.okecity.smscallgateway.di

import com.okecity.smscallgateway.data.local.prefs.GatewayPreferencesRepositoryImpl
import com.okecity.smscallgateway.data.repository.GatewayLogRepositoryImpl
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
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
