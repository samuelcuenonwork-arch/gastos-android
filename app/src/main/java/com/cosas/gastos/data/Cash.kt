package com.cosas.gastos.data

/** Cuentas de efectivo. */
const val CARTERA = "cartera"   // lo que traes encima
const val CASA = "casa"         // lo que guardas en casa (ahí llega la nómina)

/** "Número de tarjeta" de los gastos según con qué se pagaron. */
const val CASH = "cash"         // pagado con la cartera
const val HOME = "casa"         // pagado con el efectivo de casa
private const val ENVELOPE_PREFIX = "env:"

fun envelopeKey(id: Long) = "$ENVELOPE_PREFIX$id"
fun envelopeIdOf(key: String?): Long? =
    key?.takeIf { it.startsWith(ENVELOPE_PREFIX) }?.removePrefix(ENVELOPE_PREFIX)?.toLongOrNull()

/** Con qué "número" se registran los gastos pagados desde una cuenta. */
fun payKeyOf(account: String) = if (account == CASA) HOME else CASH

/** Origen de los gastos que crea un cuadre (lo que gastaste sin anotar). */
const val SOURCE_CUADRE = "cuadre"

/**
 * Saldo esperado de una cuenta: lo que entró (saldo inicial, nómina, traspasos, ajustes)
 * menos lo que salió (traspasos, aportaciones a apartados) y los gastos pagados con ella
 * desde su primer movimiento. Null si la cuenta no tiene movimientos.
 */
fun accountBalance(account: String, entries: List<CashEntry>, txs: List<Transaction>): Long? {
    val own = entries.filter { it.account == account }
    if (own.isEmpty()) return null
    val since = own.minOf { it.timestamp }
    val key = payKeyOf(account)
    return own.sumOf { it.amountCents } -
        txs.filter { it.cardLast4 == key && it.timestamp >= since }.sumOf { it.amountCents }
}

/** Saldo de la cartera (lo que traes encima). */
fun cashBalance(entries: List<CashEntry>, txs: List<Transaction>): Long? = accountBalance(CARTERA, entries, txs)

/** Tu parte mensual de un apartado (las metas cada N meses se reparten por mes). */
fun Envelope.monthlyMine(): Long = amountCents * myPercent / 100 / periodMonths.coerceAtLeast(1)

/** Tu parte por semana (12 meses / 52 semanas). */
fun Envelope.weeklyMine(): Long = monthlyMine() * 12 / 52

/**
 * Resultado de cuadrar una cuenta.
 * spent > 0: gastaste eso sin anotar. spent < 0: traías dinero de más.
 */
data class ReconcileResult(
    val expectedCents: Long?,
    val actualCents: Long,
    val spentCents: Long,
    val firstTime: Boolean,
    val expense: Transaction?,
)
