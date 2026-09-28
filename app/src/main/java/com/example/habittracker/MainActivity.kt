package com.example.habittracker // ⚠️ оставь свой реальный пакет, если он другой

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.work.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkTheme = isSystemInDarkTheme()
            MaterialTheme(
                colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()
            ) {
                AppNavHost()
            }
        }
    }
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            HabitScreen(navController)
        }
        composable("calendar/{habitId}/{habitName}") { backStackEntry ->
            val habitId = backStackEntry.arguments?.getString("habitId")?.toIntOrNull() ?: 0
            val habitName = backStackEntry.arguments?.getString("habitName") ?: ""
            CalendarScreen(habitId = habitId, habitName = habitName, navController = navController)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HabitScreen(navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val dao = db.habitDao()
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // старое общее напоминание в 9:00 больше не нужно — у каждой привычки своё
        WorkManager.getInstance(context).cancelUniqueWork("daily_habit_reminder")
    }

    val habits by dao.getAllHabits().collectAsState(initial = emptyList())
    var newHabitName by remember { mutableStateOf("") }

    // окно переименования: какая привычка редактируется (null = окно закрыто)
    var editingHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var editedName by remember { mutableStateOf("") }

    // окно выбора времени напоминания
    var reminderHabit by remember { mutableStateOf<HabitEntity?>(null) }

    val today = remember { LocalDate.now().toString() }

    LaunchedEffect(habits) {
        habits.forEach { habit ->
            if (habit.lastDoneDate != null && habit.lastDoneDate != today) {
                val lastDate = LocalDate.parse(habit.lastDoneDate)
                val daysPassed = java.time.temporal.ChronoUnit.DAYS.between(lastDate, LocalDate.parse(today))
                if (daysPassed > 1) {
                    dao.updateHabit(habit.copy(streak = 0, doneToday = false))
                } else if (daysPassed == 1L && habit.doneToday) {
                    dao.updateHabit(habit.copy(doneToday = false))
                }
            }
        }
    }

    editingHabit?.let { habit ->
        AlertDialog(
            onDismissRequest = { editingHabit = null },
            title = { Text("Изменить название") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val newName = editedName.trim()
                    if (newName.isNotBlank()) {
                        scope.launch {
                            dao.updateHabit(habit.copy(name = newName))
                        }
                    }
                    editingHabit = null
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingHabit = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    reminderHabit?.let { habit ->
        ReminderTimeDialog(
            habitName = habit.name,
            currentTime = habit.reminderTime,
            onSave = { time ->
                scope.launch {
                    val updated = habit.copy(reminderTime = time)
                    dao.updateHabit(updated)
                    scheduleHabitReminder(context, updated)
                }
                reminderHabit = null
            },
            onClear = {
                scope.launch {
                    val updated = habit.copy(reminderTime = null)
                    dao.updateHabit(updated)
                    scheduleHabitReminder(context, updated)
                }
                reminderHabit = null
            },
            onDismiss = { reminderHabit = null }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Мои привычки") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {

            val doneCount = habits.count { it.doneToday }
            val totalCount = habits.size

            if (totalCount > 0) {
                Text(
                    "Выполнено сегодня: $doneCount из $totalCount",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { doneCount.toFloat() / totalCount },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newHabitName,
                    onValueChange = { newHabitName = it },
                    label = { Text("Новая привычка") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = {
                    val habitName = newHabitName
                    if (habitName.isNotBlank()) {
                        scope.launch {
                            dao.insertHabit(HabitEntity(name = habitName))
                        }
                        newHabitName = ""
                    }
                }) {
                    Text("Добавить")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn {
                items(habits) { habit ->
                    HabitRow(
                        habit = habit,
                        onToggle = {
                            scope.launch {
                                val nowDone = !habit.doneToday
                                dao.updateHabit(
                                    habit.copy(
                                        doneToday = nowDone,
                                        streak = if (nowDone) habit.streak + 1 else maxOf(0, habit.streak - 1),
                                        lastDoneDate = if (nowDone) today else habit.lastDoneDate
                                    )
                                )
                                if (nowDone) {
                                    dao.insertLog(HabitLog(habitId = habit.id, date = today))
                                } else {
                                    dao.deleteLog(habit.id, today)
                                }
                            }
                        },
                        onReminder = {
                            reminderHabit = habit
                        },
                        onEdit = {
                            editedName = habit.name
                            editingHabit = habit
                        },
                        onDelete = {
                            scope.launch {
                                dao.deleteHabit(habit)
                                dao.deleteLogsOfDeletedHabits()
                                WorkManager.getInstance(context)
                                    .cancelUniqueWork("habit_reminder_${habit.id}")
                            }
                        },
                        onClick = {
                            navController.navigate("calendar/${habit.id}/${Uri.encode(habit.name)}")
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun HabitRow(
    habit: HabitEntity,
    onToggle: () -> Unit,
    onReminder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(habit.name, style = MaterialTheme.typography.bodyLarge)
                Text("Стрик: ${habit.streak} 🔥", style = MaterialTheme.typography.bodySmall)
                if (habit.reminderTime != null) {
                    Text(
                        "Напоминание: ${habit.reminderTime}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = habit.doneToday, onCheckedChange = { onToggle() })
                IconButton(onClick = onReminder, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = "Напоминание",
                        tint = if (habit.reminderTime != null) MaterialTheme.colorScheme.primary
                        else LocalContentColor.current
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Изменить")
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Удалить")
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(
    habitName: String,
    currentTime: String?,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = currentTime?.substringBefore(":")?.toIntOrNull() ?: 9,
        initialMinute = currentTime?.substringAfter(":")?.toIntOrNull() ?: 0,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Напоминание: $habitName") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
                if (currentTime != null) {
                    TextButton(onClick = onClear) {
                        Text("Отключить напоминание")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave("%02d:%02d".format(state.hour, state.minute)) }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

// Планирует ежедневное напоминание для одной привычки (или отменяет, если время не задано)
fun scheduleHabitReminder(context: android.content.Context, habit: HabitEntity) {
    val workName = "habit_reminder_${habit.id}"
    val workManager = WorkManager.getInstance(context)

    val time = habit.reminderTime
    if (time == null) {
        workManager.cancelUniqueWork(workName)
        return
    }

    val hour = time.substringBefore(":").toIntOrNull() ?: return
    val minute = time.substringAfter(":").toIntOrNull() ?: return

    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (!after(now)) add(Calendar.DAY_OF_MONTH, 1) // время сегодня уже прошло — ждём до завтра
    }

    val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
        .setInitialDelay(target.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("habitId" to habit.id))
        .build()

    workManager.enqueueUniquePeriodicWork(
        workName,
        ExistingPeriodicWorkPolicy.UPDATE,
        request
    )
}