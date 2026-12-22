package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DeadlineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TITLE) ?: "Upcoming ClassPulse Deadline"
        val body = intent.getStringExtra(NotificationHelper.EXTRA_BODY) ?: "Check your assignments and calendar."
        val id = intent.getIntExtra(NotificationHelper.EXTRA_NOTIF_ID, (System.currentTimeMillis() % Int.MAX_VALUE).toInt())
        NotificationHelper.showDeadlineNotification(context, id, title, body)
    }
}
