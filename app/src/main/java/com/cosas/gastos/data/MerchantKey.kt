package com.cosas.gastos.data

private val INSTALLMENT_SUFFIX = Regex("(?i)\\s+A\\s+MESES\\b.*$")

/** Nu marca las compras a meses agregando " A MESES" al comercio. */
fun isInstallmentMerchant(raw: String): Boolean = INSTALLMENT_SUFFIX.containsMatchIn(raw)

/** "AMAZON A MESES" → "AMAZON". */
fun stripInstallmentSuffix(raw: String): String = raw.replace(INSTALLMENT_SUFFIX, "")

/**
 * Llave estable de un comercio: en mayúsculas, sin " A MESES" y sin los tokens con números
 * de referencia que cambian en cada compra. "STEAMGAMES.COM 4259522" → "STEAMGAMES.COM".
 * Se usa para recordar categorías y nombres por comercio.
 */
fun merchantKey(raw: String): String {
    val upper = stripInstallmentSuffix(raw.trim()).uppercase()
    val kept = upper.split(Regex("\\s+")).filter { tok -> tok.isNotBlank() && tok.count { it.isDigit() } < 3 }
    return kept.joinToString(" ").ifBlank { upper }
}
