package com.example.smscallgateway.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ActivityLogEntity::class,
        WebhookQueueEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class GatewayDatabase : RoomDatabase() {
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun webhookQueueDao(): WebhookQueueDao

    companion object {
        const val DATABASE_NAME = "sms_call_gateway.db"
    }
}
