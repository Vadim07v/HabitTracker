package com.example.habittracker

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
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val habitId = inputData.getInt("habitId", -1)
        if (habitId == -1) return Result.success()

        val dao = AppDatabase.getInstance(applicationContext).habitDao()
        val habit = dao.getHabitById(habitId)

        if (habit == null) {
            // привычку удалили — напоминание больше не нужно
            WorkManager.getInstance(applicationContext).cancelUniqueWork("habit_reminder_$habitId")
            return Result.success()
        }
        if (habit.reminderTime == null) return Result.success()

        val today = LocalDate.now()
        val activeDays = parseActiveDays(habit.activeDays)
        if (today.dayOfWeek.value !in activeDays) return Result.success()

        val doneToday = habit.doneToday && habit.lastDoneDate == today.toString()
        if (!doneToday) {
            // если привычку уже отмечали хотя бы раз и сейчас пропущено 2+ дня подряд —
            // шлём более настойчивое уведомление вместо обычного
            val logs = dao.getLogsOnce(habit.id)
            val doneDates = doneDatesFrom(logs, habit)
            val missed = if (doneDates.isEmpty()) 0 else missedStreakFrom(doneDates, today, activeDays)

            if (missed >= 2) showUrgentNotification(habit, missed) else showNotification(habit)
        }

        return Result.success()
    }

    private fun showNotification(habit: HabitEntity) {
        val context = applicationContext
        val channelId = "habit_reminder_channel_v2"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            // старый канал с тихими уведомлениями больше не нужен
            manager.deleteNotificationChannel("habit_reminder_channel")
            val channel = NotificationChannel(
                channelId,
                "Напоминания о привычках",
                NotificationManager.IMPORTANCE_HIGH // высокая важность = всплывающий баннер
            )
            manager.createNotificationChannel(channel)
        }

        val pendingIntent = openAppPendingIntent(context, habit)

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Пора: ${habit.name}")
            .setContentText("Не забудь отметить привычку сегодня!")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(android.graphics.Color.parseColor("#4CAF50"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notifyIfAllowed(context, habit.id, notification)
    }

    // более настойчивое уведомление — когда привычка пропущена несколько дней подряд
    // и серия вот-вот сгорит
    private fun showUrgentNotification(habit: HabitEntity, missedDays: Int) {
        val context = applicationContext
        val channelId = "habit_reminder_urgent_channel"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "Не теряй серию",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val pendingIntent = openAppPendingIntent(context, habit)

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("⚠️ «${habit.name}» — пропущено $missedDays ${daysWordFor(missedDays)} подряд")
            .setContentText("Ещё немного — и серия сгорит. Отметь привычку прямо сейчас!")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(android.graphics.Color.parseColor("#B5622E"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notifyIfAllowed(context, habit.id, notification)
    }

    private fun openAppPendingIntent(context: Context, habit: HabitEntity): PendingIntent {
        // по нажатию на уведомление открывается приложение
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            habit.id,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifyIfAllowed(context: Context, notificationId: Int, notification: android.app.Notification) {
        val hasPermission = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    private fun daysWordFor(n: Int): String {
        val mod100 = n % 100
        val mod10 = n % 10
        return when {
            mod100 in 11..14 -> "дней"
            mod10 == 1 -> "день"
            mod10 in 2..4 -> "дня"
            else -> "дней"
        }
    }
}

