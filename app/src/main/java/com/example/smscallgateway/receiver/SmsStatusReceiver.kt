package com.example.smscallgateway.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log
import com.example.smscallgateway.di.ApplicationScope
import com.example.smscallgateway.domain.model.DeliveryStatus
import com.example.smscallgateway.domain.repository.GatewayLogRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsStatusReceiver : BroadcastReceiver() {

    @Inject lateinit var logRepository: GatewayLogRepository
    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val logId = intent.getLongExtra(EXTRA_LOG_ID, -1L)
        if (logId <= 0L) return

        // Ambil semua data dari BroadcastReceiver & Intent SEBELUM masuk ke coroutine
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0) + 1
        val totalParts = intent.getIntExtra(EXTRA_TOTAL_PARTS, 1)
        val currentResultCode = resultCode
        val radioErrorCode = intent.getIntExtra("errorCode", -1) // Optional: info tambahan dari modem
        val pendingResult = goAsync()

        applicationScope.launch {
            try {
                when (action) {
                    ACTION_SMS_SENT -> {
                        when (currentResultCode) {
                            Activity.RESULT_OK -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.SUCCESS,
                                    httpCode = 200,
                                    errorMessage = if (totalParts > 1) "Part $partIndex/$totalParts sent" else null
                                )
                            }

                            Activity.RESULT_CANCELED -> {
                                // resultCode == 0. Sering terjadi pada beberapa ROM Android / dual-SIM
                                // padahal SMS sebenarnya tetap terkirim oleh modem.
                                // Jangan langsung tandai FAILED jika tidak ada error modem yang jelas.
                                val msg = if (radioErrorCode > 0) {
                                    "Canceled/Unknown (code 0, modemErr=$radioErrorCode)"
                                } else {
                                    "Result code 0 (sent status unconfirmed by OS)"
                                }
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.SUCCESS, // atau buat status baru: DeliveryStatus.UNCONFIRMED
                                    errorMessage = if (totalParts > 1) "Part $partIndex/$totalParts: $msg" else msg
                                )
                            }

                            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "Generic SMS failure (modemErr=$radioErrorCode)"
                                )
                            }

                            SmsManager.RESULT_ERROR_NO_SERVICE -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "No cellular service"
                                )
                            }

                            SmsManager.RESULT_ERROR_NULL_PDU -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "Null PDU"
                                )
                            }

                            SmsManager.RESULT_ERROR_RADIO_OFF -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "Radio is turned off"
                                )
                            }

                            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "SMS limit exceeded"
                                )
                            }

                            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
                            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "Short code not allowed ($currentResultCode)"
                                )
                            }

                            else -> {
                                logRepository.updateLogStatus(
                                    logId = logId,
                                    status = DeliveryStatus.FAILED,
                                    errorMessage = "SMS send error code $currentResultCode (modemErr=$radioErrorCode)"
                                )
                            }
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (currentResultCode == Activity.RESULT_OK) {
                            logRepository.updateLogStatus(
                                logId = logId,
                                status = DeliveryStatus.SUCCESS,
                                errorMessage = "Delivered ($partIndex/$totalParts)"
                            )
                        } else if (currentResultCode == Activity.RESULT_CANCELED) {
                            // Delivery report gagal diterima atau tidak didukung operator
                            logRepository.updateLogStatus(
                                logId = logId,
                                status = DeliveryStatus.SUCCESS, // SMS tetap sudah terkirim
                                errorMessage = "Delivery report canceled/unsupported ($partIndex/$totalParts)"
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                // Mencegah crash pada applicationScope jika operasi DB/network gagal
                Log.e("SmsReceiver", "Error updating SMS logId=$logId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.smscallgateway.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.smscallgateway.ACTION_SMS_DELIVERED"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_LOG_ID = "extra_log_id"
        const val EXTRA_DESTINATION = "extra_destination"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_TOTAL_PARTS = "extra_total_parts"
    }
}
