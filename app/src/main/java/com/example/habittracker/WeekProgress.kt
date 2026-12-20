package com.example.habittracker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// Прогресс за один день: сколько привычек, запланированных на этот день, выполнено
data class DayProgress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total > 0) done.toFloat() / total else 0f
}

// Считает прогресс дня по логам: привычка выполнена, если в этот день есть отметка
// (для счётчиков — если достигнута цель). Учитываются только привычки, у которых этот день
// недели входит в расписание.
fun dayProgress(habits: List<HabitEntity>, logs: List<HabitLog>, date: LocalDate): DayProgress {
    val dateStr = date.toString()
    val active = habits.filter { date.dayOfWeek.value in parseActiveDays(it.activeDays) }
    val logByHabit = logs.filter { it.date == dateStr }.associateBy { it.habitId }
    val done = active.count { habit ->
        val log = logByHabit[habit.id]
        log != null && (habit.targetCount == null || log.count >= habit.targetCount)
    }
    return DayProgress(done, active.size)
}

private val weekdayShort = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val weekdayLetter = listOf("П", "В", "С", "Ч", "П", "С", "В")

private fun ruMonthTitle(date: LocalDate): String {
    val month = date.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ru"))
    return "${month.replaceFirstChar { it.uppercase() }} ${date.year}"
}

// Кольцо прогресса: бледная дорожка и закруглённая дуга поверх неё
@Composable
fun ProgressRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
    strokeWidth: androidx.compose.ui.unit.Dp = 10.dp
) {
    val animated by animateFloatAsState(targetValue = fraction.coerceIn(0f, 1f), label = "ring")
    Canvas(modifier = modifier) {
        val stroke = strokeWidth.toPx()
        val topLeft = Offset(stroke / 2, stroke / 2)
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false,
            topLeft = topLeft, size = arcSize, style = Stroke(width = stroke)
        )
        if (animated > 0f) {
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

// Верхняя салатовая карточка главного экрана — прогресс выбранного дня
@Composable
fun ProgressHeroCard(
    progress: DayProgress,
    title: String,
    subtitle: String,
    emptyTitle: String = "Нет привычек",
    emptySubtitle: String = "Добавьте привычку, чтобы начать"
) {
    val isEmpty = progress.total == 0
    val isComplete = progress.total > 0 && progress.done == progress.total
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    when {
                        isEmpty -> emptyTitle
                        isComplete -> "День завершён! 🎉"
                        else -> "${progress.done} из ${progress.total}"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    when {
                        isEmpty -> emptySubtitle
                        isComplete -> "Отличная работа — всё выполнено"
                        else -> subtitle
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                ProgressRing(fraction = progress.fraction, modifier = Modifier.fillMaxSize())
                Text(
                    "${(progress.fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// Полоса недели Пн–Вс: выбранный день — салатовый кружок, сегодня — с рамкой,
// точка под числом показывает, насколько день выполнен. Будущие дни выбрать нельзя.
@Composable
fun WeekStrip(
    weekStart: LocalDate,
    progress: List<DayProgress>,
    selectedDate: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 16.dp, horizontal = 12.dp)) {
            Text(
                ruMonthTitle(today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (0..6).forEach { index ->
                    val date = weekStart.plusDays(index.toLong())
                    val isSelected = date == selectedDate
                    val isToday = date == today
                    val isFuture = date.isAfter(today)
                    val day = progress.getOrNull(index) ?: DayProgress(0, 0)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (isFuture) 0.4f else 1f)
                            .then(if (isFuture) Modifier else Modifier.clickable { onSelect(date) }),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            weekdayLetter[index],
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) RitualLime else Color.Transparent)
                                .then(
                                    if (isToday && !isSelected) Modifier.border(
                                        1.5.dp, MaterialTheme.colorScheme.primary, CircleShape
                                    ) else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFF1B3300) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        day.total > 0 && day.done == day.total -> MaterialTheme.colorScheme.primary
                                        day.done > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                        else -> Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

// Столбчатый график недели (для статистики): по столбику на день, процент выполнения над ним,
// сегодняшний день выделен глубоким зелёным, остальные — салатовые на бледной дорожке.
@Composable
fun WeeklyBarsCard(bars: List<Pair<LocalDate, Float>>, today: LocalDate) {
    val average = if (bars.isEmpty()) 0 else (bars.map { it.second }.average() * 100).toInt()
    val barHeight = 120.dp
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Выполнение за неделю", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$average%", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "в среднем за 7 дней",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                bars.forEach { (date, fraction) ->
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${(fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(barHeight)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(barHeight * fraction.coerceIn(0f, 1f))
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (date == today) MaterialTheme.colorScheme.primary else RitualLime
                                        )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            weekdayShort[date.dayOfWeek.value - 1],
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// Круглая отметка в стиле макета: пустой контур или салатовый круг с галочкой
@Composable
fun RoundCheck(checked: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (checked) RitualLime else Color.Transparent)
            .then(
                if (checked) Modifier
                else Modifier.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = Color(0xFF1B3300),
                modifier = Modifier.size(size * 0.6f)
            )
        }
    }
}

