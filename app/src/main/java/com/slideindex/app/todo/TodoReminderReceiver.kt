package com.slideindex.app.todo

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.slideindex.app.R
import java.util.Calendar

class TodoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val item = TodoStore.loadItems(context).firstOrNull { it.id == itemId } ?: return
        if (item.completed) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launch?.let {
            PendingIntent.getActivity(
                context,
                itemId.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(item.title.ifBlank { context.getString(R.string.todo_title) })
            .setContentText(item.notes.ifBlank { context.getString(R.string.todo_reminder_body) })
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    item.notes.ifBlank { context.getString(R.string.todo_reminder_body) },
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        runCatching { manager.notify(itemId.hashCode(), notification) }

        val next = nextReminderAt(item)
        if (next != null) {
            val updated = item.copy(remindAtEpochMs = next)
            TodoStore.upsert(context, updated)
            TodoReminderScheduler.schedule(context, updated)
        } else {
            TodoReminderScheduler.cancel(context, item.id)
        }
    }

    private fun nextReminderAt(item: TodoItem): Long? {
        val base = item.remindAtEpochMs ?: return null
        val calendar = Calendar.getInstance().apply { timeInMillis = base }
        return when (item.repeat) {
            TodoRepeat.NONE -> null
            TodoRepeat.DAILY -> {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
                calendar.timeInMillis
            }
            TodoRepeat.WEEKDAYS -> {
                do {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                } while (calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY)
                calendar.timeInMillis
            }
            TodoRepeat.WEEKLY -> {
                calendar.add(Calendar.WEEK_OF_YEAR, 1)
                calendar.timeInMillis
            }
            TodoRepeat.MONTHLY -> {
                calendar.add(Calendar.MONTH, 1)
                calendar.timeInMillis
            }
            TodoRepeat.EVERY_3_DAYS -> {
                calendar.add(Calendar.DAY_OF_YEAR, 3)
                calendar.timeInMillis
            }
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.todo_notify_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.todo_notify_channel_desc)
                },
            )
        }
    }

    companion object {
        const val EXTRA_ITEM_ID = "todo_item_id"
        private const val CHANNEL_ID = "todo_reminders"
    }
}

object TodoReminderScheduler {
    fun schedule(context: Context, item: TodoItem) {
        val triggerAt = item.remindAtEpochMs ?: return
        if (triggerAt <= System.currentTimeMillis() || item.completed) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = pendingIntent(context, item.id) ?: return
        if (alarmManager.canScheduleExactAlarms()) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, itemId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = pendingIntent(
            context,
            itemId,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun rescheduleAll(context: Context) {
        TodoStore.loadItems(context).forEach { schedule(context, it) }
    }

    private fun pendingIntent(
        context: Context,
        itemId: String,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    ): PendingIntent? {
        val intent = Intent(context, TodoReminderReceiver::class.java).apply {
            action = "com.slideindex.app.todo.REMIND"
            putExtra(TodoReminderReceiver.EXTRA_ITEM_ID, itemId)
            data = android.net.Uri.parse("todo://reminder/$itemId")
        }
        return PendingIntent.getBroadcast(context, itemId.hashCode(), intent, flags)
    }
}

class TodoReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            TodoReminderScheduler.rescheduleAll(context)
        }
    }
}
