package com.cosas.gastos.ui

import androidx.compose.ui.text.TextStyle
import com.cosas.gastos.data.BankCard
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.data.stripInstallmentSuffix
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val MX: Locale = Locale.forLanguageTag("es-MX")
private val money = NumberFormat.getCurrencyInstance(MX)
internal fun Long.asMoney(): String = money.format(this / 100.0)

/** Números de ancho fijo para que las cifras se alineen. */
internal val Tnum = TextStyle(fontFeatureSettings = "tnum")

internal fun startOfMonth(offset: Int): Long = Calendar.getInstance().apply {
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, offset)
}.timeInMillis

private fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ts
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun String.capitalized() = replaceFirstChar { it.titlecase(MX) }

internal fun monthName(offset: Int, withYear: Boolean): String =
    SimpleDateFormat(if (withYear) "MMMM yyyy" else "MMMM", MX)
        .format(Date(startOfMonth(offset))).capitalized()

internal fun dayLabel(ts: Long): String {
    val today = startOfDay(System.currentTimeMillis())
    val yesterday = startOfDay(today - 12 * 60 * 60 * 1000L)
    return when (startOfDay(ts)) {
        today -> "Hoy"
        yesterday -> "Ayer"
        else -> SimpleDateFormat("EEEE d 'de' MMMM", MX).format(Date(ts)).capitalized()
    }
}

internal fun timeLabel(ts: Long): String = SimpleDateFormat("HH:mm", MX).format(Date(ts))

internal fun fullDate(ts: Long): String =
    SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", MX).format(Date(ts)).capitalized()

internal fun shortDate(ts: Long): String = SimpleDateFormat("d MMM", MX).format(Date(ts))

/** "AMAZON A MESES" → "Amazon". */
fun prettyMerchant(raw: String): String =
    stripInstallmentSuffix(raw.trim()).lowercase(MX).split(Regex("\\s+")).joinToString(" ") { it.capitalized() }

internal fun initials(raw: String): String =
    raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }

internal fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
}

/** Nombre del comercio: el que tú le pusiste o el del banco, más legible. */
internal val Transaction.merchantLabel: String get() = displayName ?: prettyMerchant(merchant)

/** Lo que se muestra como título: la descripción si existe ("Salida con amigos"), si no el comercio. */
internal val Transaction.title: String
    get() = description?.takeIf { it.isNotBlank() } ?: merchantLabel

internal val Transaction.tagList: List<String>
    get() = tags?.split("|")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

/** La tarjeta principal a la que pertenece un número (si se unió a otra). */
internal fun resolveCard(last4: String?, cards: List<BankCard>): BankCard? {
    val card = cards.firstOrNull { it.last4 == last4 } ?: return null
    return card.mergedInto?.let { main -> cards.firstOrNull { it.last4 == main } } ?: card
}

/** Todos los números que pertenecen a una tarjeta principal. */
internal fun cardNumbers(card: BankCard, cards: List<BankCard>): List<String> =
    listOf(card.last4) + cards.filter { it.mergedInto == card.last4 }.map { it.last4 }

/** "1,250.50" / "$80" → centavos. Null si no es un monto válido mayor a cero. */
internal fun parseCents(text: String): Long? =
    text.replace(",", "").replace("$", "").trim().toBigDecimalOrNull()
        ?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()
        ?.takeIf { it > 0 }

internal fun centsToField(cents: Long): String = String.format(Locale.US, "%.2f", cents / 100.0)

private val moneyNoDecimals = NumberFormat.getCurrencyInstance(MX).apply { maximumFractionDigits = 0 }

/** "$1,250" (sin centavos) para etiquetas chicas de gráficas. */
internal fun Long.asCompactMoney(): String = moneyNoDecimals.format(this / 100.0)

internal fun addDays(ts: Long, days: Int): Long =
    Calendar.getInstance().apply { timeInMillis = ts; add(Calendar.DAY_OF_MONTH, days) }.timeInMillis

internal fun addMonths(ts: Long, months: Int): Long =
    Calendar.getInstance().apply { timeInMillis = ts; add(Calendar.MONTH, months) }.timeInMillis

/** Número de mes absoluto (año*12 + mes) para comparar meses fácilmente. */
internal fun monthIndex(ts: Long): Int =
    Calendar.getInstance().apply { timeInMillis = ts }.let { it.get(Calendar.YEAR) * 12 + it.get(Calendar.MONTH) }

internal fun startOfToday(): Long = startOfDay(System.currentTimeMillis())

/** Lunes 00:00 de la semana que contiene `ts`. */
internal fun startOfWeek(ts: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = startOfDay(ts) }
    while (c.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) c.add(Calendar.DAY_OF_MONTH, -1)
    return c.timeInMillis
}

/** Inicios (lunes) de todas las semanas que tocan el mes. */
internal fun weeksOfMonth(offset: Int): List<Long> {
    val end = startOfMonth(offset + 1)
    val weeks = mutableListOf<Long>()
    var w = startOfWeek(startOfMonth(offset))
    while (w < end) { weeks += w; w = addDays(w, 7) }
    return weeks
}

internal fun dayOfMonth(ts: Long): Int =
    Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_MONTH)

/** Gastos de un mes (offset 0 = este mes, -1 = el anterior...). */
internal fun List<Transaction>.inMonth(offset: Int): List<Transaction> {
    val start = startOfMonth(offset)
    val end = startOfMonth(offset + 1)
    return filter { it.timestamp in start until end }
}

/** Lo gastado con la tarjeta desde que le agregaste dinero (o en el mes, si no le has agregado). */
/** Recibe los cargos ya divididos (expandInstallments): las compras a meses cuentan su mensualidad. */
internal fun spentOnCard(card: BankCard, cards: List<BankCard>, charges: List<Transaction>, monthStart: Long): Long {
    val since = card.sinceTs ?: monthStart
    val now = System.currentTimeMillis()
    val numbers = cardNumbers(card, cards).toSet()
    return charges.filter { it.cardLast4 in numbers && it.timestamp in since..now }.sumOf { it.amountCents }
}
