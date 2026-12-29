package com.cosas.gastos.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MerchantKeyTest {
    @Test
    fun `quita numeros de referencia`() {
        assertEquals("STEAMGAMES.COM", merchantKey("STEAMGAMES.COM 4259522"))
        assertEquals("STEAMGAMES.COM", merchantKey("Steamgames.com 4259599"))
    }

    @Test
    fun `respeta nombres con pocos digitos`() {
        assertEquals("7-ELEVEN", merchantKey("7-eleven"))
        assertEquals("SUPER RIDES", merchantKey("SUPER RIDES"))
    }

    @Test
    fun `compras a meses comparten llave con el comercio`() {
        assertEquals("AMAZON", merchantKey("AMAZON A MESES"))
        assertEquals(true, isInstallmentMerchant("AMAZON A MESES"))
        assertEquals(false, isInstallmentMerchant("AMAZON"))
    }

    @Test
    fun `si todo son numeros conserva el original`() {
        assertEquals("123456", merchantKey("123456"))
    }
}
