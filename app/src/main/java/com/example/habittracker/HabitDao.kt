package com.example.habittracker

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun getAllHabits(): Flow<List<HabitEntity>>

    // одноразовый (не Flow) список привычек — нужен для виджета на главном экране
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllHabitsOnce(): List<HabitEntity>

    // наибольший sortOrder среди активных привычек — новая привычка встаёт в конец списка
    @Query("SELECT MAX(sortOrder) FROM habits WHERE archived = 0")
    suspend fun getMaxSortOrder(): Int?

    @Query("SELECT * FROM habits WHERE archived = 1 ORDER BY id ASC")
    fun getArchivedHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabitById(id: Int): HabitEntity?

    @Insert
    suspend fun insertHabit(habit: HabitEntity): Long

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    // массовое обновление — используется после перетаскивания списка (обновляем sortOrder у всех сразу)
    @Update
    suspend fun updateHabits(habits: List<HabitEntity>)

    @Delete
    suspend fun deleteHabit(habit: HabitEntity)

    @Insert
    suspend fun insertLog(log: HabitLog)

    @Update
    suspend fun updateLog(log: HabitLog)

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND date = :date LIMIT 1")
    suspend fun getLogForDate(habitId: Int, date: String): HabitLog?

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND date = :date")
    suspend fun deleteLog(habitId: Int, date: String)

    // удаляет историю всех привычек, которых уже нет в списке
    @Query("DELETE FROM habit_logs WHERE habitId NOT IN (SELECT id FROM habits)")
    suspend fun deleteLogsOfDeletedHabits()

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId")
    fun getLogsForHabit(habitId: Int): Flow<List<HabitLog>>

    // одноразовый (не Flow) список дат для пересчёта стрика
    @Query("SELECT date FROM habit_logs WHERE habitId = :habitId")
    suspend fun getLogDatesOnce(habitId: Int): List<String>

    // одноразовый (не Flow) список всех записей — нужен, чтобы учитывать count у счётчиков
    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId")
    suspend fun getLogsOnce(habitId: Int): List<HabitLog>

    // все отметки всех привычек за период (включительно) — для полосы недели и прогресса дня
    @Query("SELECT * FROM habit_logs WHERE date >= :from AND date <= :to")
    fun getLogsBetween(from: String, to: String): Flow<List<HabitLog>>

    // ---- заметки к дню (календарь привычки) ----

    @Query("SELECT * FROM habit_notes WHERE habitId = :habitId")
    fun getNotesForHabit(habitId: Int): Flow<List<HabitNote>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: HabitNote)

    @Query("DELETE FROM habit_notes WHERE habitId = :habitId AND date = :date")
    suspend fun deleteNote(habitId: Int, date: String)

    // ---- группы привычек ("рутины") ----

    @Query("SELECT * FROM habit_groups WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun getAllGroups(): Flow<List<HabitGroup>>

    @Query("SELECT MAX(sortOrder) FROM habit_groups WHERE archived = 0")
    suspend fun getMaxGroupSortOrder(): Int?

    @Insert
    suspend fun insertGroup(group: HabitGroup): Long

    @Update
    suspend fun updateGroup(group: HabitGroup)
}

