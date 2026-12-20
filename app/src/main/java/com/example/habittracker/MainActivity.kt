package com.example.habittracker // ⚠️ оставь свой реальный пакет, если он другой

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.text.KeyboardOptions
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // показывает сплэш-экран Daily, пока приложение стартует — до вызова super.onCreate()
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            var themeMode by remember { mutableStateOf(ThemePreference.get(this)) }
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MaterialTheme(
                colorScheme = if (darkTheme) RitualDarkColors else RitualLightColors,
                shapes = RitualShapes,
                typography = RitualTypography
            ) {
                AppNavHost(
                    themeMode = themeMode,
                    onThemeModeChange = { newMode ->
                        themeMode = newMode
                        ThemePreference.set(this, newMode)
                    }
                )
            }
        }
    }
}

@Composable
fun AppNavHost(themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "main") {
        composable("main") {
            MainScreen(navController, themeMode, onThemeModeChange)
        }
        composable("calendar/{habitId}/{habitName}") { backStackEntry ->
            val habitId = backStackEntry.arguments?.getString("habitId")?.toIntOrNull() ?: 0
            val habitName = backStackEntry.arguments?.getString("habitName") ?: ""
            CalendarScreen(habitId = habitId, habitName = habitName, navController = navController)
        }
        composable("stats") {
            StatsScreen(navController)
        }
        composable("journal_stats") {
            JournalStatsScreen(navController)
        }
        composable("archive") {
            ArchiveScreen(navController)
        }
    }
}

// Нижнее меню с 4 вкладками: Сегодня / Заметки / Календарь / Меню.
// У каждой вкладки свой Scaffold (заголовок, при необходимости — своя кнопка) внутри общего нижнего меню.
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    navController: NavHostController,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    // круглая кнопка «+» по центру нижнего меню просит открыть окно добавления привычки;
    // HabitScreen "забирает" запрос и сбрасывает флаг (иначе окно открывалось бы при каждом возврате на вкладку)
    var addRequested by remember { mutableStateOf(false) }

    // верхний отступ под строку состояния каждый экран вкладки добавляет сам (иначе он считался бы дважды)
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            RitualBottomBar(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                onAdd = {
                    selectedTab = 0
                    addRequested = true
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            when (selectedTab) {
                0 -> HabitScreen(
                    navController = navController,
                    addRequested = addRequested,
                    onAddConsumed = { addRequested = false }
                )
                1 -> JournalScreen()
                2 -> JournalEntriesScreen()
                3 -> MenuScreen(navController, themeMode, onThemeModeChange)
            }
        }
    }
}

// Нижнее меню как на макете: белая панель со скруглёнными верхними углами,
// две вкладки слева, круглая салатовая кнопка «+» по центру, две вкладки справа.
@Composable
fun RitualBottomBar(selectedTab: Int, onSelectTab: (Int) -> Unit, onAdd: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomBarItem(Icons.Default.Today, "Сегодня", selectedTab == 0, Modifier.weight(1f)) { onSelectTab(0) }
            BottomBarItem(Icons.Default.EditNote, "Дневник", selectedTab == 1, Modifier.weight(1f)) { onSelectTab(1) }
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(RitualLime)
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Добавить привычку",
                    tint = Color(0xFF1B3300),
                    modifier = Modifier.size(30.dp)
                )
            }
            BottomBarItem(Icons.Default.Article, "Записи", selectedTab == 2, Modifier.weight(1f)) { onSelectTab(2) }
            BottomBarItem(Icons.Default.Menu, "Меню", selectedTab == 3, Modifier.weight(1f)) { onSelectTab(3) }
        }
    }
}

@Composable
private fun BottomBarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitScreen(
    navController: NavHostController,
    addRequested: Boolean = false,
    onAddConsumed: () -> Unit = {}
) {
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
    val groups by dao.getAllGroups().collectAsState(initial = emptyList())

    // привычки-"пункты" рутин отдельно от обычных самостоятельных привычек
    val standaloneHabits = remember(habits) { habits.filter { it.groupId == null } }
    val habitsByGroup = remember(habits) { habits.filter { it.groupId != null }.groupBy { it.groupId!! } }

    // окно добавления новой привычки (открывается кнопкой "+" внизу справа)
    var showAddHabitDialog by remember { mutableStateOf(false) }
    var newHabitName by remember { mutableStateOf("") }
    var newHabitCategory by remember { mutableStateOf<String?>(null) }
    var newHabitActiveDays by remember { mutableStateOf(allWeekDays) }
    var showActiveDaysError by remember { mutableStateOf(false) }
    var showHabitNameError by remember { mutableStateOf(false) }
    var showGroupMembersError by remember { mutableStateOf(false) }
    var newHabitReminderEnabled by remember { mutableStateOf(false) }
    var newHabitIsGroup by remember { mutableStateOf(false) }
    val newGroupMembers = remember { mutableStateListOf("", "") }

    // кнопка «+» в нижнем меню просит открыть окно добавления — открываем и сбрасываем запрос
    LaunchedEffect(addRequested) {
        if (addRequested) {
            showAddHabitDialog = true
            onAddConsumed()
        }
    }

    // окно редактирования рутины (переименование / удаление целиком)
    var editingGroup by remember { mutableStateOf<HabitGroup?>(null) }
    var editedGroupName by remember { mutableStateOf("") }
    var groupToDelete by remember { mutableStateOf<HabitGroup?>(null) }

    // окно редактирования: какая привычка редактируется (null = окно закрыто)
    var editingHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var editedName by remember { mutableStateOf("") }
    var editedEmoji by remember { mutableStateOf<String?>(null) }
    var editedColor by remember { mutableStateOf<Color?>(null) }
    var editedActiveDays by remember { mutableStateOf(allWeekDays) }
    var editedIsCounter by remember { mutableStateOf(false) }
    var editedTargetText by remember { mutableStateOf("") }
    var showEditedNameError by remember { mutableStateOf(false) }
    var showEditedTargetError by remember { mutableStateOf(false) }
    var editedCategory by remember { mutableStateOf<String?>(null) }

    // окно выбора времени напоминания
    var reminderHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var showNotificationSettingsPrompt by remember { mutableStateOf(false) }

    // окно подтверждения архивирования
    var habitToArchive by remember { mutableStateOf<HabitEntity?>(null) }

    val todayDate = remember { LocalDate.now() }
    val today = remember { todayDate.toString() }

    // неделя Пн–Вс для полосы недели и выбранный в ней день (по умолчанию — сегодня)
    val weekStart = remember { todayDate.with(java.time.DayOfWeek.MONDAY) }
    val weekLogs by dao.getLogsBetween(weekStart.toString(), weekStart.plusDays(6).toString())
        .collectAsState(initial = emptyList())
    var selectedDate by remember { mutableStateOf(todayDate) }
    val weekProgress = remember(habits, weekLogs) {
        (0..6).map { dayProgress(habits, weekLogs, weekStart.plusDays(it.toLong())) }
    }

    // пересчитываем стрик и "выполнено сегодня" по фактической истории отметок —
    // это надёжнее ручных +1/−1 и учитывает правки прошлых дней в календаре.
    // Ключ habits: при первой отрисовке список ещё пуст (Flow не успел отдать данные),
    // поэтому эффект должен повторно сработать, когда список реально загрузится.
    // Внутри мы обновляем только те привычки, где значения реально разошлись,
    // поэтому повторные срабатывания после наших же записей ничего не меняют.
    LaunchedEffect(habits) {
        habits.forEach { habit ->
            recomputeAndSaveHabit(dao, habit, todayDate)
        }
    }

    editingHabit?.let { habit ->
        AlertDialog(
            onDismissRequest = { editingHabit = null },
            title = { Text("Изменить привычку") },
            text = {
                Column {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = {
                            editedName = it
                            if (it.isNotBlank()) showEditedNameError = false
                        },
                        label = { Text("Название") },
                        singleLine = true,
                        isError = showEditedNameError
                    )
                    if (showEditedNameError) {
                        Text(
                            "Введите название",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Эмодзи", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        // кружок "без эмодзи"
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (editedEmoji == null) 2.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                                .clickable { editedEmoji = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Без эмодзи")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        habitEmojiOptions.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(
                                        width = if (editedEmoji == emoji) 2.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = CircleShape
                                    )
                                    .clickable { editedEmoji = emoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Цвет", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        // кружок "без цвета"
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (editedColor == null) 2.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                                .clickable { editedColor = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Без цвета")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        habitColorPalette.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (editedColor == color) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { editedColor = color }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Дни недели", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Каждый день" to allWeekDays,
                            "Будни" to setOf(1, 2, 3, 4, 5),
                            "Выходные" to setOf(6, 7)
                        ).forEach { (label, days) ->
                            FilterChip(
                                selected = editedActiveDays == days,
                                onClick = { editedActiveDays = days },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val dayLabels = listOf(1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Вс")
                        dayLabels.forEach { (dayNum, label) ->
                            val isSelected = editedActiveDays.contains(dayNum)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable {
                                        editedActiveDays = if (isSelected) {
                                            // хотя бы один день должен остаться выбранным
                                            if (editedActiveDays.size > 1) editedActiveDays - dayNum else editedActiveDays
                                        } else {
                                            editedActiveDays + dayNum
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Тип привычки", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        listOf(false to "Обычная", true to "Счётчик").forEach { (isCounter, label) ->
                            val isSelected = editedIsCounter == isCounter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { editedIsCounter = isCounter }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }

                    if (editedIsCounter) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val parsedTarget = editedTargetText.toIntOrNull()
                        val showTargetError = showEditedTargetError ||
                            (editedTargetText.isNotBlank() && (parsedTarget == null || parsedTarget <= 0))
                        OutlinedTextField(
                            value = editedTargetText,
                            onValueChange = { value ->
                                if (value.all { it.isDigit() }) {
                                    editedTargetText = value
                                    if (value.toIntOrNull() != null && value.toInt() > 0) {
                                        showEditedTargetError = false
                                    }
                                }
                            },
                            label = { Text("Цель в день (например, 8)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = showTargetError
                        )
                        if (showTargetError) {
                            Text(
                                "Введите число больше нуля",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Категория", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf<String?>(null).plus(habitCategories).forEach { cat ->
                            val isSelected = editedCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { editedCategory = cat }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    cat ?: "Без категории",
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val newName = editedName.trim()
                    val newTarget = if (editedIsCounter) editedTargetText.toIntOrNull()?.takeIf { it > 0 } else null
                    val nameIsInvalid = newName.isBlank()
                    val targetIsInvalid = editedIsCounter && newTarget == null
                    showEditedNameError = nameIsInvalid
                    showEditedTargetError = targetIsInvalid
                    if (nameIsInvalid || targetIsInvalid) return@TextButton

                        scope.launch {
                            val updated = habit.copy(
                                name = newName,
                                emoji = editedEmoji,
                                color = editedColor?.toArgb(),
                                activeDays = serializeActiveDays(editedActiveDays),
                                targetCount = newTarget,
                                category = editedCategory
                            )
                            dao.updateHabit(updated)
                            // цель могла измениться — пересчитываем стрик и статус "сегодня" заново
                            recomputeAndSaveHabit(dao, updated, todayDate)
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
                    if (!notificationsAllowed(context)) showNotificationSettingsPrompt = true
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

    if (showNotificationSettingsPrompt) {
        AlertDialog(
            onDismissRequest = { showNotificationSettingsPrompt = false },
            title = { Text("Уведомления отключены") },
            text = {
                Text("Напоминание сохранено, но Android блокирует уведомления HabitTracker. Разреши их в настройках приложения.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showNotificationSettingsPrompt = false
                    val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                            Settings.EXTRA_APP_PACKAGE,
                            context.packageName
                        )
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    }
                    context.startActivity(settingsIntent)
                }) {
                    Text("Открыть настройки")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationSettingsPrompt = false }) {
                    Text("Позже")
                }
            }
        )
    }

    habitToArchive?.let { habit ->
        AlertDialog(
            onDismissRequest = { habitToArchive = null },
            title = { Text("Архивировать привычку?") },
            text = { Text("«${habit.name}» переместится в архив и исчезнет из основного списка. Её историю и настройки можно будет восстановить в любой момент из архива.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        dao.updateHabit(habit.copy(archived = true))
                        WorkManager.getInstance(context)
                            .cancelUniqueWork("habit_reminder_${habit.id}")
                        updateHabitWidgets(context)
                    }
                    habitToArchive = null
                }) {
                    Text("В архив")
                }
            },
            dismissButton = {
                TextButton(onClick = { habitToArchive = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    editingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { editingGroup = null },
            title = { Text("Рутина") },
            text = {
                OutlinedTextField(
                    value = editedGroupName,
                    onValueChange = { editedGroupName = it },
                    label = { Text("Название") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = editedGroupName.trim()
                    if (name.isNotBlank()) {
                        scope.launch { dao.updateGroup(group.copy(name = name)) }
                        editingGroup = null
                    }
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        groupToDelete = group
                        editingGroup = null
                    }) {
                        Text("Удалить рутину")
                    }
                    TextButton(onClick = { editingGroup = null }) {
                        Text("Отмена")
                    }
                }
            }
        )
    }

    groupToDelete?.let { group ->
        AlertDialog(
            onDismissRequest = { groupToDelete = null },
            title = { Text("Удалить рутину «${group.name}»?") },
            text = { Text("Все пункты этой рутины переместятся в архив вместе с ней. Их можно будет восстановить из архива.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        dao.updateGroup(group.copy(archived = true))
                        habitsByGroup[group.id]?.forEach { member ->
                            dao.updateHabit(member.copy(archived = true))
                            WorkManager.getInstance(context).cancelUniqueWork("habit_reminder_${member.id}")
                        }
                        updateHabitWidgets(context)
                    }
                    groupToDelete = null
                }) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { groupToDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showAddHabitDialog) {
        val newReminderTimeState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = {
                newHabitReminderEnabled = false
                showAddHabitDialog = false
            },
            title = { Text(if (newHabitIsGroup) "Новая рутина" else "Новая привычка") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Тип", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        listOf(false to "Привычка", true to "Рутина").forEach { (isGroup, label) ->
                            val isSelected = newHabitIsGroup == isGroup
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { newHabitIsGroup = isGroup }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = newHabitName,
                        onValueChange = {
                            newHabitName = it
                            if (it.isNotBlank()) showHabitNameError = false
                        },
                        label = { Text(if (newHabitIsGroup) "Название рутины (например, Утренняя рутина)" else "Название") },
                        singleLine = true,
                        isError = showHabitNameError,
                        supportingText = if (showHabitNameError) {
                            { Text("Введите название") }
                        } else null
                    )

                    if (!newHabitIsGroup) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Дни выполнения", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Каждый день" to allWeekDays,
                                "Будни" to setOf(1, 2, 3, 4, 5),
                                "Выходные" to setOf(6, 7)
                            ).forEach { (label, days) ->
                                FilterChip(
                                    selected = newHabitActiveDays == days,
                                    onClick = {
                                        newHabitActiveDays = days
                                        showActiveDaysError = false
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт",
                                5 to "Пт", 6 to "Сб", 7 to "Вс"
                            ).forEach { (day, label) ->
                                val isSelected = day in newHabitActiveDays
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            newHabitActiveDays = if (isSelected) {
                                                newHabitActiveDays - day
                                            } else {
                                                newHabitActiveDays + day
                                            }
                                            if (newHabitActiveDays.isNotEmpty()) {
                                                showActiveDaysError = false
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        label,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (showActiveDaysError) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Выберите хотя бы один день",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (newHabitIsGroup) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Пункты рутины", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        newGroupMembers.forEachIndexed { index, value ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 2.dp)
                            ) {
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = {
                                        newGroupMembers[index] = it
                                        if (it.isNotBlank()) showGroupMembersError = false
                                    },
                                    placeholder = { Text("Пункт ${index + 1}") },
                                    singleLine = true,
                                    isError = showGroupMembersError && value.isBlank(),
                                    modifier = Modifier.weight(1f)
                                )
                                if (newGroupMembers.size > 2) {
                                    IconButton(
                                        onClick = { newGroupMembers.removeAt(index) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Удалить пункт")
                                    }
                                }
                            }
                        }
                        if (showGroupMembersError) {
                            Text(
                                "Добавьте хотя бы один пункт рутины",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        TextButton(onClick = { newGroupMembers.add("") }) {
                            Text("+ Добавить пункт")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Категория", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf<String?>(null).plus(habitCategories).forEach { cat ->
                            val isSelected = newHabitCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { newHabitCategory = cat }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    cat ?: "Без категории",
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!newHabitIsGroup) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Напоминание", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    if (newHabitReminderEnabled) "Каждый активный день" else "Выключено",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = newHabitReminderEnabled,
                                onCheckedChange = { newHabitReminderEnabled = it }
                            )
                        }
                        if (newHabitReminderEnabled) {
                            TimeInput(state = newReminderTimeState)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val habitName = newHabitName.trim()
                    if (habitName.isBlank()) {
                        showHabitNameError = true
                        return@TextButton
                    }
                    if (!newHabitIsGroup && newHabitActiveDays.isEmpty()) {
                        showActiveDaysError = true
                        return@TextButton
                    }
                    if (newHabitIsGroup) {
                        val memberNames = newGroupMembers.map { it.trim() }.filter { it.isNotBlank() }
                        if (memberNames.isEmpty()) {
                            showGroupMembersError = true
                            return@TextButton
                        }
                        if (memberNames.isNotEmpty()) {
                            scope.launch {
                                val nextGroupOrder = (dao.getMaxGroupSortOrder() ?: 0) + 1
                                val groupId = dao.insertGroup(
                                    HabitGroup(name = habitName, sortOrder = nextGroupOrder, category = newHabitCategory)
                                ).toInt()
                                var nextOrder = dao.getMaxSortOrder() ?: 0
                                memberNames.forEach { memberName ->
                                    nextOrder += 1
                                    dao.insertHabit(
                                        HabitEntity(
                                            name = memberName,
                                            sortOrder = nextOrder,
                                            category = newHabitCategory,
                                            activeDays = serializeActiveDays(allWeekDays),
                                            groupId = groupId
                                        )
                                    )
                                }
                                updateHabitWidgets(context)
                            }
                            newHabitName = ""
                            newHabitCategory = null
                            newHabitActiveDays = allWeekDays
                            showActiveDaysError = false
                            showHabitNameError = false
                            showGroupMembersError = false
                            newHabitReminderEnabled = false
                            newHabitIsGroup = false
                            newGroupMembers.clear()
                            newGroupMembers.addAll(listOf("", ""))
                            showAddHabitDialog = false
                        }
                    } else if (habitName.isNotBlank()) {
                        scope.launch {
                            val nextOrder = (dao.getMaxSortOrder() ?: 0) + 1
                            val reminderTime = if (newHabitReminderEnabled) {
                                "%02d:%02d".format(newReminderTimeState.hour, newReminderTimeState.minute)
                            } else null
                            val newHabit = HabitEntity(
                                name = habitName,
                                sortOrder = nextOrder,
                                category = newHabitCategory,
                                activeDays = serializeActiveDays(newHabitActiveDays),
                                reminderTime = reminderTime
                            )
                            val newHabitId = dao.insertHabit(newHabit).toInt()
                            if (reminderTime != null) {
                                scheduleHabitReminder(context, newHabit.copy(id = newHabitId))
                                if (!notificationsAllowed(context)) showNotificationSettingsPrompt = true
                            }
                            updateHabitWidgets(context)
                        }
                        newHabitName = ""
                        newHabitCategory = null
                        newHabitActiveDays = allWeekDays
                        newHabitReminderEnabled = false
                        showActiveDaysError = false
                        showHabitNameError = false
                        showGroupMembersError = false
                        showAddHabitDialog = false
                    }
                }) {
                    Text("Добавить")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    newHabitName = ""
                    newHabitCategory = null
                    newHabitActiveDays = allWeekDays
                    newHabitReminderEnabled = false
                    showActiveDaysError = false
                    showHabitNameError = false
                    showGroupMembersError = false
                    newHabitIsGroup = false
                    newGroupMembers.clear()
                    newGroupMembers.addAll(listOf("", ""))
                    showAddHabitDialog = false
                }) {
                    Text("Отмена")
                }
            }
        )
    }

    // группируем привычки по категориям — сначала в заданном порядке (Здоровье/Работа/Учёба/Личное),
    // потом "Без категории", потом любые незнакомые категории (на всякий случай).
    // Пункты рутин сюда не попадают — они отображаются отдельно, внутри своей HabitGroupCard.
    val groupedHabits = remember(standaloneHabits) {
        val byCategory = standaloneHabits.groupBy { it.category }
        val result = mutableListOf<Pair<String?, List<HabitEntity>>>()
        habitCategories.forEach { cat -> byCategory[cat]?.let { result.add(cat to it) } }
        byCategory[null]?.let { result.add(null to it) }
        byCategory.keys.filterNotNull().filter { it !in habitCategories }.forEach { cat ->
            byCategory[cat]?.let { result.add(cat to it) }
        }
        result
    }

    // кнопка добавления теперь круглая «+» по центру нижнего меню, а не FAB; верхней панели нет —
    // вместо неё заголовок с датой, как на макете
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            val ruLocale = java.util.Locale.forLanguageTag("ru")
            val weekdayName = todayDate.dayOfWeek
                .getDisplayName(java.time.format.TextStyle.FULL, ruLocale)
                .replaceFirstChar { it.uppercase() }
            val monthName = todayDate.month.getDisplayName(java.time.format.TextStyle.FULL, ruLocale)
            Text(
                "Сегодня",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            Text(
                "$weekdayName, ${todayDate.dayOfMonth} $monthName",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            // салатовая карточка прогресса выбранного дня
            val selectedProgress = weekProgress.getOrElse(selectedDate.dayOfWeek.value - 1) { DayProgress(0, 0) }
            val selectedMonth = selectedDate.month.getDisplayName(java.time.format.TextStyle.FULL, ruLocale)
            ProgressHeroCard(
                progress = selectedProgress,
                title = if (selectedDate == todayDate) "Прогресс за сегодня"
                else "Прогресс за ${selectedDate.dayOfMonth} $selectedMonth",
                subtitle = "привычек выполнено",
                emptyTitle = if (habits.isEmpty()) "Нет привычек" else "День отдыха",
                emptySubtitle = if (habits.isEmpty()) "Добавьте привычку, чтобы начать"
                else "На этот день ничего не запланировано"
            )
            Spacer(modifier = Modifier.height(12.dp))
            WeekStrip(
                weekStart = weekStart,
                progress = weekProgress,
                selectedDate = selectedDate,
                today = todayDate,
                onSelect = { selectedDate = it }
            )
            if (selectedDate != todayDate) {
                TextButton(onClick = { selectedDate = todayDate }) {
                    Text("Вернуться к сегодняшнему дню")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (groups.isNotEmpty()) {
                Text(
                    "Рутины",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
                groups.forEach { group ->
                    key("group_${group.id}") {
                        HabitGroupCard(
                            group = group,
                            members = habitsByGroup[group.id] ?: emptyList(),
                            dao = dao,
                            scope = scope,
                            today = today,
                            todayDate = todayDate,
                            context = context,
                            onEdit = {
                                editedGroupName = group.name
                                editingGroup = group
                            },
                            onArchiveMember = { member ->
                                scope.launch {
                                    dao.updateHabit(member.copy(archived = true))
                                    WorkManager.getInstance(context).cancelUniqueWork("habit_reminder_${member.id}")
                                    updateHabitWidgets(context)
                                }
                            }
                        )
                    }
                }
            }

            groupedHabits.forEach { (category, habitsInGroup) ->
                key(category ?: "__none__") {
                    Text(
                        category ?: "Без категории",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                    HabitGroupList(
                        habits = habitsInGroup,
                        dao = dao,
                        scope = scope,
                        today = today,
                        todayDate = todayDate,
                        context = context,
                        onReminder = { reminderHabit = it },
                        onEdit = { habit ->
                            editedName = habit.name
                            editedEmoji = habit.emoji
                            editedColor = habit.color?.let { Color(it) }
                            editedActiveDays = parseActiveDays(habit.activeDays)
                            editedIsCounter = habit.targetCount != null
                            editedTargetText = habit.targetCount?.toString() ?: ""
                            editedCategory = habit.category
                            showEditedNameError = false
                            showEditedTargetError = false
                            editingHabit = habit
                        },
                        onArchive = { habitToArchive = it },
                        onClick = { navController.navigate("calendar/${it.id}/${Uri.encode(it.name)}") }
                    )
                }
            }
        }
    }
}

// Список привычек одной категории с перетаскиванием (долгое нажатие + движение вверх/вниз).
// Порядок хранится в HabitEntity.sortOrder; при перестановке меняется только внутри своей группы.
@Composable
fun HabitGroupList(
    habits: List<HabitEntity>,
    dao: HabitDao,
    scope: CoroutineScope,
    today: String,
    todayDate: LocalDate,
    context: android.content.Context,
    onReminder: (HabitEntity) -> Unit,
    onEdit: (HabitEntity) -> Unit,
    onArchive: (HabitEntity) -> Unit,
    onClick: (HabitEntity) -> Unit
) {
    // локальная копия порядка — во время перетаскивания живёт отдельно от Flow из базы,
    // чтобы список не "прыгал" обратно, пока палец ещё не отпущен
    var reorderedHabits by remember { mutableStateOf(habits) }
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<Int, Int>() }

    LaunchedEffect(habits) {
        if (draggedIndex == null) reorderedHabits = habits
    }

    Column {
        reorderedHabits.forEachIndexed { index, habit ->
            val isDragging = index == draggedIndex
            Box(
                modifier = Modifier
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                    .onGloballyPositioned { coords -> itemHeights[habit.id] = coords.size.height }
            ) {
                HabitRow(
                    habit = habit,
                    onToggle = {
                        scope.launch {
                            val nowDone = !habit.doneToday
                            if (nowDone) {
                                dao.insertLog(HabitLog(habitId = habit.id, date = today))
                            } else {
                                dao.deleteLog(habit.id, today)
                            }
                            recomputeAndSaveHabit(dao, habit, todayDate)
                            updateHabitWidgets(context)
                        }
                    },
                    onCountChange = { delta ->
                        scope.launch {
                            val target = habit.targetCount ?: return@launch
                            val newCount = (habit.todayCount + delta).coerceIn(0, target)
                            val existing = dao.getLogForDate(habit.id, today)
                            if (newCount <= 0) {
                                if (existing != null) dao.deleteLog(habit.id, today)
                            } else if (existing != null) {
                                dao.updateLog(existing.copy(count = newCount))
                            } else {
                                dao.insertLog(HabitLog(habitId = habit.id, date = today, count = newCount))
                            }
                            recomputeAndSaveHabit(dao, habit, todayDate)
                            updateHabitWidgets(context)
                        }
                    },
                    onReminder = { onReminder(habit) },
                    onEdit = { onEdit(habit) },
                    onDelete = { onArchive(habit) },
                    onClick = { onClick(habit) },
                    dragHandleModifier = Modifier.pointerInput(habit.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggedIndex = index
                                dragOffsetY = 0f
                            },
                            onDragEnd = {
                                draggedIndex = null
                                dragOffsetY = 0f
                                val finalOrder = reorderedHabits
                                scope.launch {
                                    dao.updateHabits(finalOrder.mapIndexed { i, h -> h.copy(sortOrder = i) })
                                }
                            },
                            onDragCancel = {
                                draggedIndex = null
                                dragOffsetY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount.y
                                val currentIndex = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                val currentHeight = itemHeights[reorderedHabits[currentIndex].id]
                                    ?: return@detectDragGesturesAfterLongPress
                                if (dragOffsetY > currentHeight / 2 && currentIndex < reorderedHabits.size - 1) {
                                    reorderedHabits = reorderedHabits.toMutableList().apply {
                                        add(currentIndex + 1, removeAt(currentIndex))
                                    }
                                    draggedIndex = currentIndex + 1
                                    dragOffsetY -= currentHeight
                                } else if (dragOffsetY < -currentHeight / 2 && currentIndex > 0) {
                                    reorderedHabits = reorderedHabits.toMutableList().apply {
                                        add(currentIndex - 1, removeAt(currentIndex))
                                    }
                                    draggedIndex = currentIndex - 1
                                    dragOffsetY += currentHeight
                                }
                            }
                        )
                    }
                )
            }
        }
    }
}

// Карточка "рутины" — несколько привычек-пунктов, отмечаемых одним тапом.
// Свёрнута показывает прогресс и общий чекбокс (отметить/снять все пункты сразу);
// развёрнута — список пунктов с личными чекбоксами, возможностью удалить пункт и добавить новый.
@Composable
fun HabitGroupCard(
    group: HabitGroup,
    members: List<HabitEntity>,
    dao: HabitDao,
    scope: CoroutineScope,
    today: String,
    todayDate: LocalDate,
    context: android.content.Context,
    onEdit: () -> Unit,
    onArchiveMember: (HabitEntity) -> Unit
) {
    var expanded by remember(group.id) { mutableStateOf(false) }
    var newMemberName by remember(group.id) { mutableStateOf("") }

    val doneCount = members.count { it.doneToday }
    val totalCount = members.size
    val allDone = totalCount > 0 && doneCount == totalCount

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        ProgressRing(
                            fraction = if (totalCount > 0) doneCount.toFloat() / totalCount else 0f,
                            modifier = Modifier.fillMaxSize(),
                            color = RitualLime,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            strokeWidth = 4.dp
                        )
                        Text(group.emoji ?: "📋", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            group.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                        )
                        Text(
                            "Выполнено: $doneCount из $totalCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RoundCheck(
                        checked = allDone,
                        onClick = {
                            val checked = !allDone
                            scope.launch {
                                members.forEach { habit ->
                                    if (checked && !habit.doneToday) {
                                        dao.insertLog(HabitLog(habitId = habit.id, date = today))
                                        recomputeAndSaveHabit(dao, habit, todayDate)
                                    } else if (!checked && habit.doneToday) {
                                        dao.deleteLog(habit.id, today)
                                        recomputeAndSaveHabit(dao, habit, todayDate)
                                    }
                                }
                                updateHabitWidgets(context)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Изменить рутину")
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                members.forEach { habit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoundCheck(
                            checked = habit.doneToday,
                            size = 32.dp,
                            onClick = {
                                scope.launch {
                                    val nowDone = !habit.doneToday
                                    if (nowDone) {
                                        dao.insertLog(HabitLog(habitId = habit.id, date = today))
                                    } else {
                                        dao.deleteLog(habit.id, today)
                                    }
                                    recomputeAndSaveHabit(dao, habit, todayDate)
                                    updateHabitWidgets(context)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            habit.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium.let {
                                if (habit.doneToday) it.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                                else it
                            }
                        )
                        IconButton(
                            onClick = { onArchiveMember(habit) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Удалить пункт")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = newMemberName,
                        onValueChange = { newMemberName = it },
                        placeholder = { Text("Новый пункт") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val name = newMemberName.trim()
                        if (name.isNotBlank()) {
                            scope.launch {
                                val nextOrder = (dao.getMaxSortOrder() ?: 0) + 1
                                dao.insertHabit(
                                    HabitEntity(
                                        name = name,
                                        sortOrder = nextOrder,
                                        category = group.category,
                                        groupId = group.id
                                    )
                                )
                                updateHabitWidgets(context)
                            }
                            newMemberName = ""
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Добавить пункт")
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HabitRow(
    habit: HabitEntity,
    onToggle: () -> Unit,
    onCountChange: (Int) -> Unit,
    onReminder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    dragHandleModifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // ширина, на которую строку можно сдвинуть влево — ровно под кнопку корзины,
    // дальше свайп не уходит (никакого "полного исчезновения" строки)
    val maxRevealPx = remember(density) { with(density) { 64.dp.toPx() } }
    val offsetX = remember { Animatable(0f) }

    // выполнена ли привычка сегодня — у обычных привычек это доне today,
    // у привычек-счётчиков это достижение цели
    val isDone = if (habit.targetCount != null) habit.todayCount >= habit.targetCount else habit.doneToday

    Box(modifier = Modifier.fillMaxWidth()) {
        // фон с корзиной — виден только когда строка сдвинута, сама кнопка не сдвигается
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.CenterEnd
        ) {
            IconButton(
                onClick = {
                    onDelete()
                    scope.launch { offsetX.animateTo(0f) }
                },
                modifier = Modifier.padding(end = 16.dp)
            ) {
                Icon(
                    Icons.Default.Archive,
                    contentDescription = "Архивировать",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val newValue = (offsetX.value + delta).coerceIn(-maxRevealPx, 0f)
                            offsetX.snapTo(newValue)
                        }
                    },
                    onDragStopped = {
                        scope.launch {
                            // если сдвинули дальше половины — фиксируем открытой, иначе возвращаем на место
                            if (offsetX.value < -maxRevealPx / 2) {
                                offsetX.animateTo(-maxRevealPx)
                            } else {
                                offsetX.animateTo(0f)
                            }
                        }
                    }
                )
                .then(dragHandleModifier),
            onClick = onClick
        ) {
            var menuOpen by remember { mutableStateOf(false) }
            // цвет привычки (или фирменный зелёный) — для подложки иконки слева
            val accent = habit.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .alpha(if (isDone) 0.6f else 1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // круглая иконка привычки: эмодзи (или первая буква названия) на подложке цвета привычки
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (habit.emoji != null) {
                        Text(habit.emoji, style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text(
                            habit.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = accent,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        habit.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        maxLines = 2
                    )
                    Text(
                        buildString {
                            append("Дней подряд: ${habit.streak} 🔥")
                            if (habit.bestStreak > 0) append("  ·  Рекорд: ${habit.bestStreak}")
                            if (habit.targetCount != null) append("  ·  Сегодня: ${habit.todayCount} из ${habit.targetCount}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (habit.reminderTime != null) {
                        Text(
                            "Напоминание: ${habit.reminderTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val activeDays = parseActiveDays(habit.activeDays)
                    if (activeDays != allWeekDays) {
                        val dayNames = mapOf(1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Вс")
                        val text = activeDays.sorted().joinToString(", ") { dayNames[it] ?: "" }
                        Text(
                            "Дни: $text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (habit.targetCount != null) {
                    // у привычек-счётчиков справа — круглые «−» и «+»
                    CounterButton(Icons.Default.Remove, "Минус", enabled = habit.todayCount > 0, filled = false) {
                        onCountChange(-1)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    CounterButton(Icons.Default.Add, "Плюс", enabled = habit.todayCount < habit.targetCount, filled = true) {
                        onCountChange(1)
                    }
                } else {
                    // лёгкий "пружинистый" эффект при отметке/снятии галочки
                    val checkScale = remember { Animatable(1f) }
                    var isFirstComposition by remember { mutableStateOf(true) }
                    LaunchedEffect(habit.doneToday) {
                        if (isFirstComposition) {
                            isFirstComposition = false
                        } else {
                            checkScale.animateTo(
                                1.35f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessHigh
                                )
                            )
                            checkScale.animateTo(
                                1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                )
                            )
                        }
                    }
                    // круглая отметка: пустое кольцо → салатовый круг с галочкой
                    Box(
                        modifier = Modifier
                            .scale(checkScale.value)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (habit.doneToday) RitualLime else Color.Transparent)
                            .border(
                                width = 2.dp,
                                color = if (habit.doneToday) RitualLime else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (habit.doneToday) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Выполнено",
                                tint = Color(0xFF1B3300)
                            )
                        }
                    }
                }
                // напоминание / изменение / архив — в одном меню «⋮», чтобы строка была чистой
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Ещё",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = {
                                Text(if (habit.reminderTime != null) "Напоминание: ${habit.reminderTime}" else "Напоминание")
                            },
                            leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                            onClick = { menuOpen = false; onReminder() }
                        )
                        DropdownMenuItem(
                            text = { Text("Изменить") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("В архив") },
                            leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

// Круглая кнопка «−»/«+» для привычек-счётчиков: «+» залита салатовым, «−» — в виде кольца
@Composable
private fun CounterButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    filled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(if (filled) RitualLime else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (filled) RitualLime else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (filled) Color(0xFF1B3300) else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
        )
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

private fun notificationsAllowed(context: android.content.Context): Boolean {
    val notificationsEnabled = androidx.core.app.NotificationManagerCompat
        .from(context)
        .areNotificationsEnabled()
    val runtimePermissionGranted = Build.VERSION.SDK_INT < 33 ||
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    return notificationsEnabled && runtimePermissionGranted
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

