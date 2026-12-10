package com.afkanerd.deku.DefaultSMS.receivers

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.afkanerd.deku.DefaultSMS.R

class CopyOtpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COPY_OTP) return

        val code = intent.getStringExtra(EXTRA_OTP_CODE)
            ?: throw IllegalArgumentException("The copy OTP action requires an OTP code.")
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("OTP", code))
        Toast.makeText(context, R.string.sms_classifier_copied, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_COPY_OTP = "com.afkanerd.deku.action.COPY_OTP"
        const val EXTRA_OTP_CODE = "otp_code"
    }
}
