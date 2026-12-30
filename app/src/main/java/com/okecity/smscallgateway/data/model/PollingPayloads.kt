package com.okecity.smscallgateway.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PendingMessageDto(
    @SerialName("id") val id: String,
    @SerialName("type") val type: String, // "SMS" or "CALL"
    @SerialName("recipient") val recipient: String,
    @SerialName("message_body") val messageBody: String? = null,
    @SerialName("sim_slot") val simSlot: Int? = null
)

@Serializable
data class MessageStatusUpdateDto(
    @SerialName("id") val id: String,
    @SerialName("status") val status: String, // "SUCCESS" or "FAILED"
    @SerialName("details") val details: String? = null,
    @SerialName("processed_at") val processedAt: String
)
