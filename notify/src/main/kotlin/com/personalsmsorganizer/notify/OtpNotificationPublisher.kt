package com.personalsmsorganizer.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.MessageDirection

class OtpNotificationPublisher(private val context: Context) {
    fun notify(message: MessageRecord) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Verification codes",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val openAppIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { intent ->
                PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        val inCall = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED &&
            context.getSystemService(TelephonyManager::class.java)?.callState ==
            TelephonyManager.CALL_STATE_OFFHOOK
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (inCall) "Don't share this OTP" else "Verification code detected")
            .setContentText(
                if (inCall) "You're on a call. Never share a verification code."
                else "Open Personal SMS organizer to view the message."
            )
            .setAutoCancel(true)
        if (openAppIntent != null) builder.setContentIntent(openAppIntent)

        if (!inCall && message.otp != null) {
            val copyIntent = Intent(context, OtpNotificationActionReceiver::class.java)
                .setAction(OtpNotificationActionReceiver.ACTION_COPY_CODE)
                .putExtra(OtpNotificationActionReceiver.EXTRA_CODE, message.otp)
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                message.id.hashCode(),
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_save,
                "Copy OTP",
                copyPendingIntent
            )

            if (message.direction == MessageDirection.INCOMING &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                val replyIntent = Intent(context, OtpNotificationActionReceiver::class.java)
                    .setAction(OtpNotificationActionReceiver.ACTION_REPLY)
                    .putExtra(OtpNotificationActionReceiver.EXTRA_DESTINATION, message.address)
                val replyPendingIntent = PendingIntent.getBroadcast(
                    context,
                    message.id.hashCode() xor 1,
                    replyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                val remoteInput = androidx.core.app.RemoteInput.Builder(
                    OtpNotificationActionReceiver.REMOTE_REPLY_KEY
                ).setLabel("Reply").build()
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_send,
                        "Reply",
                        replyPendingIntent
                    ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()
                )
            }
        }

        NotificationManagerCompat.from(context).notify(message.id.hashCode(), builder.build())
    }

    private companion object {
        const val CHANNEL_ID = "otp_alerts"
    }
}
