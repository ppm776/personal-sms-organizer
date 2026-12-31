package com.personalsmsorganizer.notify

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

class OtpNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_COPY_CODE -> copyCode(context, intent)
            ACTION_REPLY -> sendReply(context, intent)
        }
    }

    private fun copyCode(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Verification code", code))
    }

    private fun sendReply(context: Context, intent: Intent) {
        val reply = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(REMOTE_REPLY_KEY)
            ?.toString()
            ?.trim()
            .orEmpty()
        val destination = intent.getStringExtra(EXTRA_DESTINATION).orEmpty()
        if (reply.isBlank() || destination.isBlank()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(context, "Grant SMS permission in the app to reply.", Toast.LENGTH_SHORT).show()
            return
        }
        val smsManager = context.getSystemService(SmsManager::class.java)
        if (smsManager == null) {
            Toast.makeText(context, "SMS sending is unavailable on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val parts = smsManager.divideMessage(reply)
            if (parts.size == 1) {
                smsManager.sendTextMessage(destination, null, reply, null, null)
            } else {
                smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
            }
        } catch (exception: SecurityException) {
            Toast.makeText(context, "SMS permission is needed to reply.", Toast.LENGTH_SHORT).show()
        } catch (exception: IllegalArgumentException) {
            Toast.makeText(context, "The reply could not be sent.", Toast.LENGTH_SHORT).show()
        } catch (exception: IllegalStateException) {
            Toast.makeText(context, "SMS sending is unavailable right now.", Toast.LENGTH_SHORT).show()
        } catch (exception: UnsupportedOperationException) {
            Toast.makeText(context, "SMS sending is unavailable on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_COPY_CODE = "com.personalsmsorganizer.COPY_OTP"
        const val ACTION_REPLY = "com.personalsmsorganizer.REPLY"
        const val EXTRA_CODE = "otp_code"
        const val EXTRA_DESTINATION = "reply_destination"
        const val REMOTE_REPLY_KEY = "otp_notification_reply"
    }
}
