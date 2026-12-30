package com.okecity.smscallgateway.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ActivityLogEntity::class,
        WebhookQueueEntity::class,
        SmsQueueEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class GatewayDatabase : RoomDatabase() {
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun webhookQueueDao(): WebhookQueueDao
    abstract fun smsQueueDao(): SmsQueueDao

    companion object {
        const val DATABASE_NAME = "sms_call_gateway.db"
    }
}
