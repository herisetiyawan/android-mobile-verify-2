package com.okecity.smscallgateway.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SmsQueueEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<SmsQueueEntity>): List<Long>

    @Query("SELECT * FROM sms_queue ORDER BY created_at_ms ASC")
    fun observeAll(): Flow<List<SmsQueueEntity>>

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'QUEUED'")
    fun observeQueuedCount(): Flow<Int>

    @Query("SELECT * FROM sms_queue WHERE status = 'QUEUED' ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getPending(limit: Int): List<SmsQueueEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM sms_queue WHERE remote_id = :remoteId)")
    suspend fun existsByRemoteId(remoteId: String): Boolean

    @Query(
        """
        UPDATE sms_queue
        SET status = :status,
            retry_count = :retryCount,
            error_message = :errorMessage,
            updated_at_ms = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        retryCount: Int,
        errorMessage: String?,
        updatedAtMs: Long
    )

    @Query("DELETE FROM sms_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sms_queue WHERE status = 'SUCCESS'")
    suspend fun deleteCompleted()

    @Query("DELETE FROM sms_queue")
    suspend fun deleteAll()
}
