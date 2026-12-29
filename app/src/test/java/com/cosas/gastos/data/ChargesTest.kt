package com.cosas.gastos.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class ChargesTest {
    private fun tx(cents: Long, installments: Int) = Transaction(
        merchant = "AMAZON A MESES", amountCents = cents, cardLast4 = "8800",
        timestamp = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 20, 12, 0) }.timeInMillis,
        source = "test", rawText = "", dedupKey = "k", installments = installments,
    )

    @Test
    fun `divide en mensualidades y conserva el total`() {
        val parts = listOf(tx(699_900, 6)).expandInstallments()
        assertEquals(6, parts.size)
        assertEquals(699_900L, parts.sumOf { it.amountCents })
        assertEquals(116_650L, parts[1].amountCents)
        val month = Calendar.getInstance().apply { timeInMillis = parts[2].timestamp }.get(Calendar.MONTH)
        assertEquals(Calendar.JANUARY, month)
    }

    @Test
    fun `a meses sin definir y de contado no se dividen`() {
        assertEquals(1, listOf(tx(104_900, 0)).expandInstallments().size)
        assertEquals(1, listOf(tx(104_900, 1)).expandInstallments().size)
    }

    @Test
    fun `el centavo sobrante va en el primer pago`() {
        val parts = listOf(tx(1_000, 3)).expandInstallments()
        assertEquals(listOf(334L, 333L, 333L), parts.map { it.amountCents })
    }
}
