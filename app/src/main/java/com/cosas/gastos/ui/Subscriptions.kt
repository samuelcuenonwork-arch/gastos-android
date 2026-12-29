package com.cosas.gastos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.data.merchantKey
import kotlin.math.abs

data class Subscription(
    val name: String,
    val typicalCents: Long,
    val lastCharge: Long,
    val nextCharge: Long,
    val months: Int,
    val category: Category?,
)

private const val DAY = 24 * 60 * 60 * 1000L

/**
 * Un comercio es suscripción si cobra una vez por mes, al menos 2 meses seguidos,
 * cada 25–35 días y por un monto parecido (±15%). Se descarta si ya dejó de cobrar.
 */
fun detectSubscriptions(txs: List<Transaction>, now: Long = System.currentTimeMillis()): List<Subscription> =
    txs.groupBy { merchantKey(it.merchant) }.mapNotNull { (_, list) ->
        val sorted = list.sortedBy { it.timestamp }
        val months = sorted.map { monthIndex(it.timestamp) }.distinct()
        if (sorted.size < 2 || months.size != sorted.size) return@mapNotNull null

        val gaps = sorted.zipWithNext { a, b -> (b.timestamp - a.timestamp) / DAY }
        if (gaps.any { it !in 25..35 }) return@mapNotNull null

        val amounts = sorted.map { it.amountCents }.sorted()
        val median = amounts[amounts.size / 2]
        if (amounts.any { abs(it - median) > median * 15 / 100 }) return@mapNotNull null

        val last = sorted.last()
        val next = addMonths(last.timestamp, 1)
        if (next < now - 15 * DAY) return@mapNotNull null // ya no cobra

        Subscription(last.title, median, last.timestamp, next, sorted.size, categoryOf(last.category))
    }.sortedBy { it.nextCharge }

@Composable
fun SubscriptionsCard(subs: List<Subscription>) {
    CardBox {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Suscripciones", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${subs.sumOf { it.typicalCents }.asMoney()} / mes",
                    style = MaterialTheme.typography.labelLarge.merge(Tnum),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            subs.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(s.category?.icon ?: LineIcons.Repeat, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            s.name, style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Próximo cargo: ${shortDate(s.nextCharge)} · ${s.months} meses seguidos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        s.typicalCents.asMoney(),
                        style = MaterialTheme.typography.bodyMedium.merge(Tnum),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
