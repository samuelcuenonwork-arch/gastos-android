package com.cosas.gastos.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NuParserTest {

    @Test
    fun `compra de Nu real`() {
        val p = NuParser.parse(
            "Compra aprobada por \$50.35",
            "Compraste en SUPER RIDES con tu tarjeta con terminación 4321 por \$50.35.",
        )!!
        assertEquals("SUPER RIDES", p.merchant)
        assertEquals(5035L, p.amountCents)
        assertEquals("4321", p.cardLast4)
    }

    @Test
    fun `monto con ceros y otro comercio`() {
        val p = NuParser.parse(
            null,
            "Compraste en SUPER DIDI con tu tarjeta con terminación 4321 por \$308.00.",
        )!!
        assertEquals("SUPER DIDI", p.merchant)
        assertEquals(30800L, p.amountCents)
    }

    @Test
    fun `monto con miles`() {
        val p = NuParser.parse(
            null,
            "Compraste en LIVERPOOL con tu tarjeta con terminación 4321 por \$1,250.50.",
        )!!
        assertEquals(125050L, p.amountCents)
    }

    @Test
    fun `ignora notificaciones que no son compras`() {
        assertNull(NuParser.parse("Tu boda con 15%...", "Crea tu mesa y obtén 5 regalos extra"))
    }
}
