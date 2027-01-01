package com.personalsmsorganizer.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import android.net.Uri
import androidx.core.content.ContextCompat
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.IngestionSummary
import com.personalsmsorganizer.core.MessageDirection
import com.personalsmsorganizer.core.MessageFingerprint
import com.personalsmsorganizer.core.MessageSource
import com.personalsmsorganizer.core.MessageTransport
import com.personalsmsorganizer.core.MessageTransportProvider
import com.personalsmsorganizer.core.TransportAvailability
import com.personalsmsorganizer.data.MessageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsGateway(
    private val context: Context,
    private val repository: MessageRepository
) : MessageTransportProvider {
    override val transport = MessageTransport.SMS

    override suspend fun availability(): TransportAvailability {
        val hasTelephony = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val canSend = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        return when {
            !hasTelephony -> TransportAvailability(false, "This device does not support cellular SMS.")
            !canSend -> TransportAvailability(false, "SMS permission is not granted.")
            else -> TransportAvailability(true)
        }
    }

    suspend fun refreshFromDevice(): IngestionSummary = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("SMS read permission is required to sync the inbox.")
        }

        val groupThreads = try {
            findGroupThreads()
        } catch (exception: SQLiteException) {
            Log.w(TAG, "SMS thread metadata is unavailable; continuing without group detection.", exception)
            emptySet()
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "SMS thread metadata is unavailable; continuing without group detection.", exception)
            emptySet()
        }
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )
        val cursor = context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        ) ?: throw IllegalStateException("Android did not return the SMS inbox.")

        var summary = IngestionSummary()
        val batch = mutableListOf<MessageRecord>()
        val contactNames = mutableMapOf<String, String?>()

        suspend fun persistBatch() {
            if (batch.isEmpty()) return
            val currentBatch = batch.toList()
            batch.clear()
            try {
                summary += repository.ingestMessages(currentBatch)
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Could not save an SMS batch.", exception)
                summary += IngestionSummary(
                    read = currentBatch.size,
                    errors = currentBatch.size,
                    errorDetails = listOf("Could not save an SMS batch.")
                )
            } catch (exception: IllegalStateException) {
                Log.e(TAG, "Could not save an SMS batch.", exception)
                summary += IngestionSummary(
                    read = currentBatch.size,
                    errors = currentBatch.size,
                    errorDetails = listOf("Could not save an SMS batch.")
                )
            }
        }

        cursor.use { result ->
            val idColumn = result.getColumnIndexOrThrow(Telephony.Sms._ID)
            val threadColumn = result.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val addressColumn = result.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyColumn = result.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateColumn = result.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val sentColumn = result.getColumnIndexOrThrow(Telephony.Sms.DATE_SENT)
            val readColumn = result.getColumnIndexOrThrow(Telephony.Sms.READ)
            val typeColumn = result.getColumnIndexOrThrow(Telephony.Sms.TYPE)
            val subscriptionColumn = result.getColumnIndexOrThrow(Telephony.Sms.SUBSCRIPTION_ID)

            while (result.moveToNext()) {
                try {
                    val address = result.getString(addressColumn).orEmpty()
                    val body = result.getString(bodyColumn).orEmpty()
                    val timestamp = result.getLong(dateColumn)
                    val direction = when (result.getInt(typeColumn)) {
                        Telephony.Sms.MESSAGE_TYPE_SENT,
                        Telephony.Sms.MESSAGE_TYPE_OUTBOX -> MessageDirection.OUTGOING
                        else -> MessageDirection.INCOMING
                    }
                    val systemThreadId = result.getLong(threadColumn).toString()
                    val isGroupChat = systemThreadId in groupThreads
                    val contactName = if (address !in contactNames) {
                        contactNames[address] = findContactName(address)
                        contactNames[address]
                    } else {
                        contactNames[address]
                    }
                    batch += MessageRecord(
                        id = "sms:${result.getLong(idColumn)}",
                        threadId = if (isGroupChat) "group:$systemThreadId" else address.trim().lowercase(),
                        address = address,
                        contactName = contactName,
                        body = body,
                        timestamp = timestamp,
                        isRead = result.getInt(readColumn) != 0,
                        isGroupChat = isGroupChat,
                        direction = direction,
                        dateSent = result.getLong(sentColumn).takeUnless { result.isNull(sentColumn) },
                        subscriptionId = result.getInt(subscriptionColumn).takeUnless {
                            result.isNull(subscriptionColumn)
                        },
                        systemId = result.getLong(idColumn),
                        sender = address,
                        dedupKey = MessageFingerprint.create(address, timestamp, direction, body),
                        source = MessageSource.DEVICE
                    )
                } catch (exception: IllegalArgumentException) {
                    summary += IngestionSummary(
                        read = 1,
                        errors = 1,
                        errorDetails = listOf("An SMS row could not be read.")
                    )
                } catch (exception: IllegalStateException) {
                    summary += IngestionSummary(
                        read = 1,
                        errors = 1,
                        errorDetails = listOf("An SMS row could not be read.")
                    )
                } catch (exception: SQLiteException) {
                    summary += IngestionSummary(
                        read = 1,
                        errors = 1,
                        errorDetails = listOf("An SMS row could not be read.")
                    )
                }
                if (batch.size == BATCH_SIZE) persistBatch()
            }
        }
        persistBatch()
        summary
    }

    private fun findGroupThreads(): Set<String> {
        val cursor = context.contentResolver.query(
            Telephony.Threads.CONTENT_URI,
            arrayOf(Telephony.Threads._ID, Telephony.Threads.RECIPIENT_IDS),
            null,
            null,
            null
        ) ?: throw IllegalStateException("Android did not return SMS conversation metadata.")
        return cursor.use { result ->
            val idColumn = result.getColumnIndexOrThrow(Telephony.Threads._ID)
            val recipientsColumn = result.getColumnIndexOrThrow(Telephony.Threads.RECIPIENT_IDS)
            buildSet {
                while (result.moveToNext()) {
                    val recipientIds = result.getString(recipientsColumn).orEmpty()
                        .split(Regex("[,\\s]+"))
                        .filter(String::isNotBlank)
                    if (recipientIds.size > 1) add(result.getLong(idColumn).toString())
                }
            }
        }
    }

    override suspend fun send(destination: String, body: String) = withContext(Dispatchers.IO) {
        require(destination.isNotBlank()) { "A recipient is required." }
        require(body.isNotBlank()) { "A message cannot be empty." }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("SMS send permission is required.")
        }
        val smsManager = context.getSystemService(SmsManager::class.java)
            ?: throw IllegalStateException("SMS sending is not available on this device.")
        val parts = smsManager.divideMessage(body)
        if (parts.size == 1) {
            smsManager.sendTextMessage(destination, null, body, null, null)
        } else {
            smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
        }
    }

    fun findContactName(address: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val contactUri: Uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address)
        )
        return try {
            context.contentResolver.query(
                contactUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor -> cursor.getStringFirstOrNull() }
        } catch (exception: SecurityException) {
            Log.w(TAG, "Contact lookup permission was revoked during sync.", exception)
            null
        }
    }

    private fun Cursor.getStringFirstOrNull(): String? =
        if (moveToFirst()) getString(0) else null

    private companion object {
        const val TAG = "SmsGateway"
        const val BATCH_SIZE = 500
    }
}
