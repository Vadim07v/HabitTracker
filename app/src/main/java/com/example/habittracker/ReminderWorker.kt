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

        val doneToday = habit.doneToday && habit.lastDoneDate == LocalDate.now().toString()
        if (!doneToday) showNotification(habit)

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

        // по нажатию на уведомление открывается приложение
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            habit.id,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Пора: ${habit.name}")
            .setContentText("Не забудь отметить привычку сегодня!")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(android.graphics.Color.parseColor("#4CAF50"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val hasPermission = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            NotificationManagerCompat.from(context).notify(habit.id, notification)
        }
    }
}