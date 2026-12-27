package com.example.smscallgateway.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class IncomingSmsWebhookPayload(
    @SerialName("event") val event: String = "sms.received",
    @SerialName("message_id") val messageId: String,
    @SerialName("from") val from: String,
    @SerialName("body") val body: String,
    @SerialName("sim_slot") val simSlot: Int? = null,
    @SerialName("subscription_id") val subscriptionId: Int? = null,
    @SerialName("timestamp") val timestamp: String,
    @SerialName("device_model") val deviceModel: String
)

@Serializable
data class IncomingCallWebhookPayload(
    @SerialName("event") val event: String = "call.state_changed",
    @SerialName("call_id") val callId: String,
    @SerialName("from") val from: String,
    @SerialName("state") val state: String, // RINGING, OFFHOOK, IDLE, MISSED, ENDED
    @SerialName("duration_seconds") val durationSeconds: Long? = null,
    @SerialName("sim_slot") val simSlot: Int? = null,
    @SerialName("timestamp") val timestamp: String,
    @SerialName("device_model") val deviceModel: String
)

@Serializable
data class WebhookPingPayload(
    @SerialName("event") val event: String = "gateway.ping",
    @SerialName("status") val status: String = "ok",
    @SerialName("message") val message: String = "Test webhook from SMS & Call Gateway",
    @SerialName("timestamp") val timestamp: String,
    @SerialName("device_model") val deviceModel: String
)

@Serializable
data class SendSmsRequest(
    @SerialName("to") val to: String,
    @SerialName("message") val message: String,
    @SerialName("sim_slot") val simSlot: Int? = null
)

@Serializable
data class SendSmsResponse(
    @SerialName("success") val success: Boolean,
    @SerialName("message_id") val messageId: String? = null,
    @SerialName("parts") val parts: Int = 0,
    @SerialName("sim_slot") val simSlot: Int? = null,
    @SerialName("error") val error: String? = null,
    @SerialName("timestamp") val timestamp: String
)

@Serializable
data class HealthResponse(
    @SerialName("status") val status: String = "ok",
    @SerialName("service") val service: String = "sms-call-gateway",
    @SerialName("uptime_seconds") val uptimeSeconds: Long,
    @SerialName("local_ip") val localIp: String,
    @SerialName("outgoing_api_enabled") val outgoingApiEnabled: Boolean,
    @SerialName("timestamp") val timestamp: String
)

@Serializable
data class ApiErrorResponse(
    @SerialName("success") val success: Boolean = false,
    @SerialName("error") val error: String,
    @SerialName("timestamp") val timestamp: String
)
