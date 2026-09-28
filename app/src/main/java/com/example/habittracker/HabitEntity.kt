package com.example.habittracker

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val streak: Int = 0,
    val doneToday: Boolean = false,
    val lastDoneDate: String? = null, // формат "2026-09-25"
    val reminderTime: String? = null  // формат "09:00", null = без напоминания
)