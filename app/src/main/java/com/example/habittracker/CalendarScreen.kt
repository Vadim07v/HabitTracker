package com.example.habittracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(habitId: Int, habitName: String, navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val dao = db.habitDao()

    val logs by dao.getLogsForHabit(habitId).collectAsState(initial = emptyList())
    val doneDates = remember(logs) { logs.map { it.date }.toSet() }

    // выбранный месяц теперь можно менять стрелками
    var yearMonth by remember { mutableStateOf(YearMonth.now()) }
    val daysInMonth = yearMonth.lengthOfMonth()
    val firstDayOffset = yearMonth.atDay(1).dayOfWeek.value - 1

    // в будущее листать нельзя
    val canGoNext = yearMonth.isBefore(YearMonth.now())

    val weekDays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(habitName) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Text("←", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { yearMonth = yearMonth.minusMonths(1) }) {
                    Text("‹", style = MaterialTheme.typography.headlineMedium)
                }
                Text(
                    "${yearMonth.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ru")).replaceFirstChar { it.uppercase() }} ${yearMonth.year}",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { yearMonth = yearMonth.plusMonths(1) },
                    enabled = canGoNext
                ) {
                    Text(
                        "›",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (canGoNext) Color.Unspecified else Color.LightGray
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                weekDays.forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(firstDayOffset) {
                    Box(modifier = Modifier.padding(4.dp).aspectRatio(1f))
                }

                items(daysInMonth) { dayIndex ->
                    val day = dayIndex + 1
                    val date = yearMonth.atDay(day).toString()
                    val isDone = doneDates.contains(date)
                    val isToday = date == LocalDate.now().toString()

                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .aspectRatio(1f)
                            .background(
                                color = if (isDone) Color(0xFF4CAF50) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .then(
                                if (isToday) Modifier.border(
                                    2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)
                                ) else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            day.toString(),
                            color = if (isDone) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                "Отмечено дней в этом месяце: ${doneDates.count { it.startsWith(yearMonth.toString()) }}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}