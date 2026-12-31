package com.personalsmsorganizer.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.provider.Telephony
import android.util.Log
import com.personalsmsorganizer.core.MessageCategory
import com.personalsmsorganizer.core.MessageDirection
import com.personalsmsorganizer.core.MessageFingerprint
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.MessageSource
import com.personalsmsorganizer.data.MessageRepository
import com.personalsmsorganizer.data.OrganizerDatabase
import com.personalsmsorganizer.notify.OtpNotificationPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmsDeliveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isNullOrEmpty()) {
            Log.w(TAG, "Received an SMS broadcast without message parts.")
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val address = parts.first().originatingAddress.orEmpty()
                val body = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
                if (address.isBlank() || body.isBlank()) {
                    Log.w(TAG, "Received an SMS broadcast without a sender or body.")
                    return@launch
                }

                val timestamp = parts.first().timestampMillis.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                val database = OrganizerDatabase.create(appContext)
                val repository = MessageRepository(database)
                val gateway = SmsGateway(appContext, repository)
                val fingerprint = MessageFingerprint.create(
                    address,
                    timestamp,
                    MessageDirection.INCOMING,
                    body
                )
                val summary = repository.ingestMessages(
                    listOf(
                        MessageRecord(
                            id = "incoming:$fingerprint",
                            threadId = address.trim().lowercase(),
                            address = address,
                            contactName = gateway.findContactName(address),
                            body = body,
                            timestamp = timestamp,
                            isRead = false,
                            direction = MessageDirection.INCOMING,
                            dedupKey = fingerprint,
                            sender = address,
                            source = MessageSource.DEVICE
                        )
                    )
                )
                if (summary.added > 0) {
                    val stored = repository.findByDedupKey(fingerprint)
                    if (stored?.category == MessageCategory.OTP) {
                        OtpNotificationPublisher(appContext).notify(stored)
                    }
                }
            } catch (exception: SecurityException) {
                Log.e(TAG, "Could not read the received SMS permission state.", exception)
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Could not save an incoming SMS to the app database.", exception)
            } catch (exception: IllegalStateException) {
                Log.e(TAG, "Could not process an incoming SMS.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SmsDeliveryReceiver"
    }
}
