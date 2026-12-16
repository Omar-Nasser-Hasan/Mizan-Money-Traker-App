// Copyright (c) 2026 Mizan contributors
package app.mizan.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@AndroidEntryPoint
class BankSmsReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: app.mizan.data.repository.MizanRepository

    @Inject lateinit var capture: InboxCapture

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!repository.observeSmsInboxEnabled().first()) return@launch
                // A long message arrives as several parts; they are one message, so join them before reading it.
                Telephony.Sms.Intents
                    .getMessagesFromIntent(intent)
                    .groupBy { it.originatingAddress.orEmpty() to it.timestampMillis }
                    .forEach { (key, parts) ->
                        capture.capture(
                            "SMS",
                            key.first,
                            parts.joinToString("") { it.messageBody.orEmpty() },
                            Instant.ofEpochMilli(key.second),
                        )
                    }
            } catch (failure: Exception) {
                // A message that cannot be read must never take the process down; it is simply not drafted.
                if (failure is kotlinx.coroutines.CancellationException) throw failure
            } finally {
                pending.finish()
            }
        }
    }
}
