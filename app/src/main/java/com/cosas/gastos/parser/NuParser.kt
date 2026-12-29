package com.cosas.gastos.parser

import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedPurchase(
    val merchant: String,
    val amountCents: Long,
    val cardLast4: String?,
)

/**
 * Interpreta notificaciones de compra de Nu México, por ejemplo:
 *   Título: "Compra aprobada por $50.35"
 *   Texto:  "Compraste en SUPER RIDES con tu tarjeta con terminación 4321 por $50.35."
 */
object NuParser {
    private val purchase = Regex(
        """Compraste en (.+?) con tu tarjeta con terminaci[oó]n (\d{4}) por \$\s?([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(title: String?, text: String?): ParsedPurchase? {
        val body = text ?: return null
        val match = purchase.find(body) ?: return null
        val (merchant, last4, amount) = match.destructured
        return ParsedPurchase(
            merchant = merchant.trim(),
            amountCents = toCents(amount),
            cardLast4 = last4,
        )
    }

    internal fun toCents(amount: String): Long =
        BigDecimal(amount.replace(",", ""))
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
}
