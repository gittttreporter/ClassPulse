package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.Assignment
import com.example.data.model.Evaluation

object NotificationHelper {
    const val CHANNEL_DEADLINES = "classpulse_deadlines"
    const val CHANNEL_UPDATES = "classpulse_updates"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_NOTIF_ID = "extra_notif_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val deadlineChannel = NotificationChannel(
                CHANNEL_DEADLINES,
                "Upcoming Deadlines & Evaluations",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts for homework due dates and scheduled classroom evaluations."
            }
            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES,
                "New Homework & Exam Samples",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications when teachers post new homework attachments or exam samples."
            }
            manager.createNotificationChannel(deadlineChannel)
            manager.createNotificationChannel(updatesChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showDeadlineNotification(context: Context, id: Int, title: String, message: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_DEADLINES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showUpdateNotification(context: Context, id: Int, title: String, message: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    fun scheduleDeadlineReminders(
        context: Context,
        assignments: List<Assignment>,
        evaluations: List<Evaluation>
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val twoHoursMs = 2L * 60L * 60L * 1000L
        val oneDayMs = 24L * 60L * 60L * 1000L

        assignments.take(15).forEach { assignment ->
            val reminderTime = assignment.dueDateMillis - oneDayMs
            val fallbackTime = assignment.dueDateMillis - twoHoursMs
            val triggerAt = when {
                reminderTime > now -> reminderTime
                fallbackTime > now -> fallbackTime
                else -> -1L
            }
            if (triggerAt > now) {
                scheduleSingleAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = ("asg_" + assignment.id).hashCode(),
                    triggerAtMillis = triggerAt,
                    title = "Upcoming Homework: ${assignment.title}",
                    body = "${assignment.subject} • ${assignment.classroomName} is due soon."
                )
            }
        }

        evaluations.take(15).forEach { eval ->
            val reminderTime = eval.scheduledDateMillis - oneDayMs
            val triggerAt = if (reminderTime > now) reminderTime else -1L
            if (triggerAt > now) {
                scheduleSingleAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = ("eval_" + eval.id).hashCode(),
                    triggerAtMillis = triggerAt,
                    title = "Evaluation Tomorrow: ${eval.title}",
                    body = "${eval.typeEnum().label} in ${eval.subject} (${eval.durationMinutes} min)."
                )
            }
        }
    }

    private fun scheduleSingleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String
    ) {
        val intent = Intent(context, DeadlineReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } catch (_: Exception) {
        }
    }
}
