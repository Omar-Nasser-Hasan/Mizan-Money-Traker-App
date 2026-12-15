// Copyright (c) 2026 Mizan contributors
package app.mizan.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import app.mizan.R

object NotificationChannels {
    const val WEEKLY = "weekly_summary"
    const val REMINDERS = "reminders"
    const val BUDGETS = "budget_alerts"
    const val DAILY_LOG = "daily_log"
    const val DEBTS = "debt_alerts"
    const val CREDIT_CARDS = "credit_card_alerts"

    fun create(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(WEEKLY, context.getString(R.string.notif_channel_weekly), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.createNotificationChannel(
                NotificationChannel(REMINDERS, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.createNotificationChannel(
                NotificationChannel(BUDGETS, context.getString(R.string.notif_channel_budgets), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.createNotificationChannel(
                NotificationChannel(DAILY_LOG, context.getString(R.string.notif_channel_daily_log), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.createNotificationChannel(
                NotificationChannel(DEBTS, context.getString(R.string.notif_channel_debts), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CREDIT_CARDS,
                    context.getString(R.string.notif_channel_credit_cards),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
    }
}
