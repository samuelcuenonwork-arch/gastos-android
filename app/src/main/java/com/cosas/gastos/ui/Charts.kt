package com.cosas.gastos.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosas.gastos.data.Transaction
import java.text.SimpleDateFormat
import java.util.Date

private val DAY_LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")
private val DAY_NAMES = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
private val BarMaxHeight = 150.dp

/** Gráfica de barras lunes–domingo de una semana del mes, con flechas para cambiar de semana. */
@Composable
fun WeekChartSheet(monthOffset: Int, txs: List<Transaction>) {
    val weeks = remember(monthOffset) { weeksOfMonth(monthOffset) }
    val today = startOfToday()
    var index by remember(monthOffset) {
        mutableIntStateOf(weeks.indexOfLast { it <= today }.coerceAtLeast(0))
    }
    val weekStart = weeks[index]
    val monthStart = startOfMonth(monthOffset)
    val monthEnd = startOfMonth(monthOffset + 1)

    val days = (0..6).map { i ->
        val start = addDays(weekStart, i)
        val end = addDays(weekStart, i + 1)
        start to txs.filter { it.timestamp in start until end }.sumOf { it.amountCents }
    }
    val weekTotal = days.sumOf { it.second }
    val max = days.maxOf { it.second }
    val maxIndex = if (max > 0) days.indexOfFirst { it.second == max } else -1
    val elapsedDays = days.count { it.first <= today }.coerceAtLeast(1)

    val fmt = SimpleDateFormat("d MMM", MX)
    val weekLabel = "${fmt.format(Date(weekStart))} – ${fmt.format(Date(addDays(weekStart, 6)))}"

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(LineIcons.BarChart, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Gastos por día", style = MaterialTheme.typography.headlineSmall)
                Text(
                    monthName(monthOffset, withYear = true),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Selector de semana
        Row(verticalAlignment = Alignment.CenterVertically) {
            NavArrow(LineIcons.ChevronLeft, "Semana anterior", enabled = index > 0) { index-- }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Semana ${index + 1} de ${weeks.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(weekLabel, style = MaterialTheme.typography.titleMedium)
            }
            NavArrow(LineIcons.ChevronRight, "Semana siguiente", enabled = index < weeks.lastIndex) { index++ }
        }

        // Barras
        Row(
            Modifier.fillMaxWidth().height(BarMaxHeight + 64.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            days.forEachIndexed { i, (start, cents) ->
                val frac by animateFloatAsState(
                    if (max > 0) cents.toFloat() / max else 0f, tween(600), label = "day-bar",
                )
                val inMonth = start in monthStart until monthEnd
                val isToday = start == today
                Column(
                    Modifier.weight(1f).alpha(if (inMonth) 1f else 0.4f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (cents > 0) {
                        Text(
                            cents.asCompactMoney(),
                            style = MaterialTheme.typography.labelSmall.merge(Tnum),
                            fontSize = 10.sp,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height(if (cents > 0) (BarMaxHeight * frac).coerceAtLeast(6.dp) else 4.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(
                                when {
                                    cents == 0L -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    i == maxIndex -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.secondary
                                }
                            )
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        DAY_LETTERS[i],
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isToday) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        dayOfMonth(start).toString(),
                        style = MaterialTheme.typography.labelSmall.merge(Tnum),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatBox("Total semana", weekTotal.asMoney())
            StatBox("Promedio diario", (weekTotal / elapsedDays).asMoney())
            StatBox(
                "Día más alto",
                if (maxIndex >= 0) DAY_NAMES[maxIndex].capitalized() else "—",
            )
        }
    }
}

@Composable
private fun NavArrow(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun RowScope.StatBox(label: String, value: String) {
    Column(
        Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.merge(Tnum),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Start,
        )
    }
}
