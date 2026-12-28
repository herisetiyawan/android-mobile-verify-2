package com.okecity.smscallgateway.server

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.okecity.smscallgateway.data.model.ApiErrorResponse
import com.okecity.smscallgateway.data.model.HealthResponse
import com.okecity.smscallgateway.data.model.SendSmsRequest
import com.okecity.smscallgateway.data.model.SendSmsResponse
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.GatewayStateHolder
import com.okecity.smscallgateway.domain.util.IsoTimestamp
import com.okecity.smscallgateway.domain.util.NetworkUtils
import com.okecity.smscallgateway.domain.util.SimUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalApiServer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
    private val preferencesRepository: GatewayPreferencesRepository,
    private val smsSender: SmsSender,
    private val stateHolder: GatewayStateHolder
) {
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var currentPort: Int? = null
    private var startedAtMs: Long = 0L

    @Synchronized
    fun start(port: Int) {
        if (server != null && currentPort == port) {
            return
        }
        stop()

        val validPort = port.coerceIn(1024, 65535)
        try {
            val engine = embeddedServer(
                factory = CIO,
                port = validPort,
                host = "0.0.0.0"
            ) {
                install(ContentNegotiation) {
                    json(json)
                }

                install(StatusPages) {
                    exception<BadRequestException> { call, cause ->
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ApiErrorResponse(
                                error = cause.message ?: "Invalid request body",
                                timestamp = IsoTimestamp.nowIsoUtc()
                            )
                        )
                    }
                    exception<Throwable> { call, cause ->
                        Log.e(TAG, "Unhandled API error", cause)
                        call.respond(
                            HttpStatusCode.InternalServerError,
                            ApiErrorResponse(
                                error = cause.localizedMessage ?: "Internal server error",
                                timestamp = IsoTimestamp.nowIsoUtc()
                            )
                        )
                    }
                    status(HttpStatusCode.Unauthorized) { call, status ->
                        call.respond(
                            status,
                            ApiErrorResponse(
                                error = "Unauthorized: Invalid or missing Bearer token",
                                timestamp = IsoTimestamp.nowIsoUtc()
                            )
                        )
                    }
                }

                install(Authentication) {
                    bearer(AUTH_PROVIDER_NAME) {
                        realm = "SMS & Call Gateway"
                        authenticate { tokenCredential ->
                            val expectedKey = preferencesRepository.getSnapshot().apiKey
                            if (expectedKey.isNotBlank() &&
                                constantTimeEquals(tokenCredential.token, expectedKey)
                            ) {
                                UserIdPrincipal("gateway-api-client")
                            } else {
                                null
                            }
                        }
                    }
                }

                routing {
                    get("/health") {
                        val settings = preferencesRepository.getSnapshot()
                        val uptimeSeconds = if (startedAtMs > 0L) {
                            (SystemClock.elapsedRealtime() - startedAtMs) / 1000L
                        } else {
                            0L
                        }
                        val simCards = SimUtils.getActiveSims(context).map {
                            com.okecity.smscallgateway.data.model.SimHealthInfo(
                                simSlot = it.simSlot,
                                carrierName = it.carrierName,
                                displayName = it.displayName,
                                phoneNumber = it.phoneNumber
                            )
                        }
                        call.respond(
                            HttpStatusCode.OK,
                            HealthResponse(
                                uptimeSeconds = uptimeSeconds,
                                localIp = NetworkUtils.getLocalIpAddress(),
                                outgoingApiEnabled = settings.outgoingApiEnabled,
                                batteryLevelPct = SimUtils.getBatteryLevel(context),
                                signalStrengthDbm = SimUtils.getSignalStrengthDbm(context),
                                simCards = simCards,
                                timestamp = IsoTimestamp.nowIsoUtc()
                            )
                        )
                    }

                    get("/healthcheck") {
                        val settings = preferencesRepository.getSnapshot()
                        val uptimeSeconds = if (startedAtMs > 0L) {
                            (SystemClock.elapsedRealtime() - startedAtMs) / 1000L
                        } else {
                            0L
                        }
                        val simCards = SimUtils.getActiveSims(context).map {
                            com.okecity.smscallgateway.data.model.SimHealthInfo(
                                simSlot = it.simSlot,
                                carrierName = it.carrierName,
                                displayName = it.displayName,
                                phoneNumber = it.phoneNumber
                            )
                        }
                        call.respond(
                            HttpStatusCode.OK,
                            HealthResponse(
                                status = "healthy",
                                uptimeSeconds = uptimeSeconds,
                                localIp = NetworkUtils.getLocalIpAddress(),
                                outgoingApiEnabled = settings.outgoingApiEnabled,
                                batteryLevelPct = SimUtils.getBatteryLevel(context),
                                signalStrengthDbm = SimUtils.getSignalStrengthDbm(context),
                                simCards = simCards,
                                timestamp = IsoTimestamp.nowIsoUtc()
                            )
                        )
                    }

                    authenticate(AUTH_PROVIDER_NAME) {
                        post("/api/send-sms") {
                            val settings = preferencesRepository.getSnapshot()
                            if (!settings.outgoingApiEnabled) {
                                call.respond(
                                    HttpStatusCode.Forbidden,
                                    SendSmsResponse(
                                        success = false,
                                        error = "Outgoing SMS API is currently disabled in app settings",
                                        timestamp = IsoTimestamp.nowIsoUtc()
                                    )
                                )
                                return@post
                            }

                            val request = call.receive<SendSmsRequest>()
                            if (request.to.isBlank() || request.message.isBlank()) {
                                call.respond(
                                    HttpStatusCode.BadRequest,
                                    SendSmsResponse(
                                        success = false,
                                        error = "'to' and 'message' fields are required",
                                        timestamp = IsoTimestamp.nowIsoUtc()
                                    )
                                )
                                return@post
                            }

                            val result = smsSender.sendSms(
                                to = request.to,
                                message = request.message,
                                simSlot = request.simSlot
                            )

                            val status = if (result.success) {
                                HttpStatusCode.Accepted
                            } else {
                                HttpStatusCode.InternalServerError
                            }
                            call.respond(
                                status,
                                SendSmsResponse(
                                    success = result.success,
                                    messageId = result.messageId,
                                    parts = result.parts,
                                    simSlot = result.simSlot,
                                    error = result.error,
                                    timestamp = IsoTimestamp.nowIsoUtc()
                                )
                            )
                        }
                    }
                }
            }

            engine.start(wait = false)
            server = engine
            currentPort = validPort
            startedAtMs = SystemClock.elapsedRealtime()
            stateHolder.update {
                it.copy(
                    isServerRunning = true,
                    serverPort = validPort,
                    localIpAddress = NetworkUtils.getLocalIpAddress(),
                    lastError = null
                )
            }
            Log.i(TAG, "Embedded Ktor CIO server started on 0.0.0.0:$validPort")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Ktor server on port $validPort", e)
            server = null
            currentPort = null
            stateHolder.update {
                it.copy(
                    isServerRunning = false,
                    lastError = "API server error (port $validPort): ${e.localizedMessage}"
                )
            }
        }
    }

    @Synchronized
    fun stop() {
        try {
            server?.stop(gracePeriodMillis = 500L, timeoutMillis = 2_000L)
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping Ktor server", e)
        } finally {
            server = null
            currentPort = null
            startedAtMs = 0L
            stateHolder.update { it.copy(isServerRunning = false) }
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    companion object {
        private const val TAG = "LocalApiServer"
        private const val AUTH_PROVIDER_NAME = "api-key-auth"
    }
}
