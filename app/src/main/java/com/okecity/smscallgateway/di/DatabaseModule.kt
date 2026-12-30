package com.okecity.smscallgateway.di

import android.content.Context
import androidx.room.Room
import com.okecity.smscallgateway.data.local.db.ActivityLogDao
import com.okecity.smscallgateway.data.local.db.GatewayDatabase
import com.okecity.smscallgateway.data.local.db.SmsQueueDao
import com.okecity.smscallgateway.data.local.db.WebhookQueueDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideGatewayDatabase(
        @ApplicationContext context: Context
    ): GatewayDatabase = Room.databaseBuilder(
        context,
        GatewayDatabase::class.java,
        GatewayDatabase.DATABASE_NAME
    ).fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun provideActivityLogDao(db: GatewayDatabase): ActivityLogDao = db.activityLogDao()

    @Provides
    fun provideWebhookQueueDao(db: GatewayDatabase): WebhookQueueDao = db.webhookQueueDao()

    @Provides
    fun provideSmsQueueDao(db: GatewayDatabase): SmsQueueDao = db.smsQueueDao()
}
