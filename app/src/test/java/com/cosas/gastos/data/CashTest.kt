package com.cosas.gastos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CashTest {
    private fun entry(cents: Long, ts: Long, kind: String = "ingreso") = CashEntry(0, cents, ts, kind, null)
    private fun tx(cents: Long, ts: Long, card: String? = CASH) = Transaction(
        merchant = "X", amountCents = cents, cardLast4 = card, timestamp = ts,
        source = "manual", rawText = "", dedupKey = "k$ts",
    )

    @Test
    fun `casa y cartera llevan saldos separados`() {
        val entries = listOf(
            CashEntry(0, 600_000, 100, "ingreso", "Nómina", account = CASA),
            CashEntry(0, -100_000, 110, "traspaso", null, account = CASA),
            CashEntry(0, 100_000, 110, "traspaso", null, account = CARTERA),
            CashEntry(0, -242_300, 120, "apartado", "Súper", account = CASA, envelopeId = 1),
        )
        val txs = listOf(tx(30_000, 130, CASH), tx(5_000, 140, HOME), tx(9_000, 150, envelopeKey(1)))
        assertEquals(70_000L, accountBalance(CARTERA, entries, txs))
        assertEquals(252_700L, accountBalance(CASA, entries, txs))
    }

    @Test
    fun `tu parte semanal de un apartado`() {
        val super_ = Envelope(1, "Súper", 1_500_000, 1, 70, 0)
        assertEquals(1_050_000L, super_.monthlyMine())
        assertEquals(242_307L, super_.weeklyMine())
        val inyeccion = Envelope(2, "Inyección", 120_000, 6, 70, 0)
        assertEquals(14_000L, inyeccion.monthlyMine())
    }

    @Test
    fun `sin cuadres no hay saldo`() {
        assertNull(cashBalance(emptyList(), listOf(tx(100, 1))))
    }

    @Test
    fun `ingresos menos gastos en efectivo desde el primer cuadre`() {
        val entries = listOf(entry(50_000, 100, "inicial"), entry(300_000, 200))
        val txs = listOf(
            tx(9_999, 50),            // antes del primer cuadre: no cuenta
            tx(20_000, 150),          // efectivo: cuenta
            tx(15_000, 250, "4321"),  // tarjeta: no cuenta
        )
        assertEquals(330_000L, cashBalance(entries, txs))
    }
}
