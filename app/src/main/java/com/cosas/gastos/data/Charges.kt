package com.cosas.gastos.data

import java.util.Calendar

/** Mensualidades efectivas: 0 (a meses sin definir) cuenta como pago único. */
val Transaction.months: Int get() = installments.coerceAtLeast(1)

/**
 * Convierte cada compra a meses en sus mensualidades (una por mes, el mismo día del mes).
 * El centavo sobrante va en el primer pago. Las compras de contado quedan igual.
 * Úsalo para todo lo que sume "cuánto me cobran en un mes".
 */
fun List<Transaction>.expandInstallments(): List<Transaction> = flatMap { t ->
    val n = t.months
    if (n == 1) return@flatMap listOf(t)
    val base = t.amountCents / n
    val rest = t.amountCents - base * n
    (0 until n).map { i ->
        val ts = Calendar.getInstance().apply { timeInMillis = t.timestamp; add(Calendar.MONTH, i) }.timeInMillis
        t.copy(amountCents = base + if (i == 0) rest else 0L, timestamp = ts)
    }
}
