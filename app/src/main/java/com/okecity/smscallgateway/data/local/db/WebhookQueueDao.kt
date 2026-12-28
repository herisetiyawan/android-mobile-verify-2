package com.okecity.smscallgateway.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WebhookQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WebhookQueueEntity): Long

    @Query("SELECT * FROM webhook_queue ORDER BY created_at_ms ASC")
    fun observeAll(): Flow<List<WebhookQueueEntity>>

    @Query("SELECT COUNT(*) FROM webhook_queue")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM webhook_queue ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getPending(limit: Int): List<WebhookQueueEntity>

    @Query(
        """
        UPDATE webhook_queue
        SET retry_count = :retryCount,
            last_http_code = :httpCode,
            last_error = :errorMessage,
            next_retry_at_ms = :nextRetryAtMs
        WHERE id = :id
        """
    )
    suspend fun updateAttempt(
        id: Long,
        retryCount: Int,
        httpCode: Int?,
        errorMessage: String?,
        nextRetryAtMs: Long
    )

    @Query("DELETE FROM webhook_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM webhook_queue")
    suspend fun deleteAll()
}
