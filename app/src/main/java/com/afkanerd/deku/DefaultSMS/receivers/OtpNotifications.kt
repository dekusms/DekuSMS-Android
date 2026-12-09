package com.afkanerd.deku.DefaultSMS.receivers

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.deku.MainActivity
import com.afkanerd.smswithoutborders_libsmsmms.data.entities.Conversations
import com.afkanerd.smswithoutborders_libsmsmms.activities.NotificationsInitializer
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.getNotificationBuilder
import com.afkanerd.smswithoutborders_libsmsmms.extensions.context.retrieveContactName

fun Context.notifyOtp(conversation: Conversations, otpCode: String) {
    if (ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }

    val address = conversation.sms?.address ?: return
    val threadId = conversation.sms?.thread_id ?: return
    val sender = retrieveContactName(address) ?: address
    val body = conversation.sms?.body.orEmpty()
    NotificationsInitializer.create(this)
    val copyIntent = PendingIntent.getBroadcast(
        this,
        conversation.sms?._id?.hashCode() ?: threadId,
        Intent(this, CopyOtpReceiver::class.java).apply {
            action = CopyOtpReceiver.ACTION_COPY_OTP
            putExtra(CopyOtpReceiver.EXTRA_OTP_CODE, otpCode)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val collapsedView = RemoteViews(packageName, R.layout.notification_otp_collapsed).apply {
        setTextViewText(R.id.otp_notification_sender, getString(R.string.otp_notification_from, sender))
        setTextViewText(R.id.otp_notification_code, otpCode)
        setOnClickPendingIntent(R.id.otp_notification_copy, copyIntent)
    }
    val expandedView = RemoteViews(packageName, R.layout.notification_otp_expanded).apply {
        setTextViewText(R.id.otp_notification_sender, getString(R.string.otp_notification_from, sender))
        setTextViewText(R.id.otp_notification_code, otpCode)
        setTextViewText(R.id.otp_notification_body, body)
        setOnClickPendingIntent(R.id.otp_notification_copy, copyIntent)
    }
    val notification = getNotificationBuilder(
        conversation = conversation,
        actions = false,
        cls = MainActivity::class.java,
    )
        .setContentTitle(getString(R.string.otp_notification_from, sender))
        .setContentText(otpCode)
        .setSubText(getString(R.string.otp_notification_never_share))
        .setWhen(conversation.sms?.date ?: System.currentTimeMillis())
        .setColor(ContextCompat.getColor(this, R.color.otp_notification_blue))
        .setCustomContentView(collapsedView)
        .setCustomBigContentView(expandedView)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .build()

    NotificationManagerCompat.from(this).notify(threadId, notification)
}
