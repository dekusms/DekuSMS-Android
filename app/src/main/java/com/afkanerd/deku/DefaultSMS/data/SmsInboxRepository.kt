package com.afkanerd.deku.DefaultSMS.data

import android.content.Context
import android.provider.Telephony

data class ClassifiedSms(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val isRead: Boolean,
    val classification: SmsClassification,
)

data class SmsPageKey(
    val date: Long,
    val id: Long,
)

data class ClassifiedSmsPage(
    val messages: List<ClassifiedSms>,
    val hasMore: Boolean,
) {
    val nextKey: SmsPageKey?
        get() = messages.lastOrNull()?.let { SmsPageKey(it.date, it.id) }
}

object SmsInboxRepository {
    private const val PAGE_SIZE = 250

    fun loadPage(context: Context, before: SmsPageKey? = null): ClassifiedSmsPage {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
        )
        val selection = before?.let {
            "(${Telephony.Sms.DATE} < ? OR " +
                "(${Telephony.Sms.DATE} = ? AND ${Telephony.Sms._ID} < ?))"
        }
        val selectionArgs = before?.let {
            arrayOf(it.date.toString(), it.date.toString(), it.id.toString())
        }

        val messages = ArrayList<ClassifiedSms>(PAGE_SIZE)
        var hasMore = false
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
        ) ?: throw IllegalStateException("The SMS inbox provider returned no cursor.")

        cursor.use {
            val idColumn = it.getColumnIndexOrThrow(Telephony.Sms._ID)
            val threadColumn = it.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val addressColumn = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyColumn = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateColumn = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val readColumn = it.getColumnIndexOrThrow(Telephony.Sms.READ)

            while (it.moveToNext()) {
                if (messages.size == PAGE_SIZE) {
                    hasMore = true
                    break
                }

                val body = it.getString(bodyColumn).orEmpty()
                messages += ClassifiedSms(
                    id = it.getLong(idColumn),
                    threadId = it.getLong(threadColumn),
                    address = it.getString(addressColumn).orEmpty(),
                    body = body,
                    date = it.getLong(dateColumn),
                    isRead = it.getInt(readColumn) != 0,
                    classification = SmsClassifier.classify(body),
                )
            }
        }

        return ClassifiedSmsPage(messages, hasMore)
    }
}
