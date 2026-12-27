package com.example.smscallgateway.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ActivityLogEntity): Long

    @Query(
        """
        UPDATE activity_logs
        SET status = :status,
            http_code = COALESCE(:httpCode, http_code),
            latency_ms = COALESCE(:latencyMs, latency_ms),
            error_message = :errorMessage
        WHERE id = :logId
        """
    )
    suspend fun updateStatus(
        logId: Long,
        status: String,
        httpCode: Int?,
        latencyMs: Long?,
        errorMessage: String?
    )

    @Query("SELECT * FROM activity_logs ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityLogEntity>>

    @Query("SELECT COUNT(*) FROM activity_logs WHERE event_type = :eventType AND created_at_ms >= :sinceMs")
    fun observeCountByTypeSince(eventType: String, sinceMs: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM activity_logs
        WHERE status IN ('FAILED', 'QUEUED') AND created_at_ms >= :sinceMs
        """
    )
    fun observeFailedOrQueuedSince(sinceMs: Long): Flow<Int>

    @Query("DELETE FROM activity_logs")
    suspend fun deleteAll()
}
