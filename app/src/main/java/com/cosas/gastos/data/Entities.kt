package com.cosas.gastos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["dedupKey"], unique = true), Index("merchant")],
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String,        // nombre tal cual llega del banco (se usa para aprender categorías)
    val amountCents: Long,       // monto total de la compra
    val cardLast4: String?,
    val timestamp: Long,
    val source: String,          // paquete de la app que mandó la notificación, "manual" o "demo"
    val rawText: String,         // texto original, útil para depurar
    val category: String? = null,
    val dedupKey: String,        // evita registrar la misma notificación dos veces
    val displayName: String? = null, // nombre del comercio editado por el usuario
    val note: String? = null,
    val description: String? = null, // "Salida con amigos": si existe, se muestra en lugar del comercio
    val tags: String? = null,        // etiquetas separadas por "|"
    /** 1 = de contado, N = a N meses, 0 = a meses sin definir (se cuenta completo hasta que lo definas). */
    @ColumnInfo(defaultValue = "1") val installments: Int = 1,
)

/** "Este comercio siempre es esta categoría". Se aprende cuando eliges una categoría. */
@Entity(tableName = "merchant_rules")
data class MerchantRule(
    @PrimaryKey val merchant: String,
    val category: String,
)

/**
 * Movimiento de la cartera de efectivo que NO es un gasto:
 * "inicial" (primer cuadre), "ingreso" (nómina u otro dinero recibido) o "ajuste" (traías de más).
 * Los gastos en efectivo son Transaction con cardLast4 = CASH.
 */
@Entity(tableName = "cash_entries")
data class CashEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,          // positivo entra a la cuenta, negativo sale
    val timestamp: Long,
    val kind: String,               // inicial, ingreso, ajuste, traspaso, apartado
    val note: String?,
    @ColumnInfo(defaultValue = "'cartera'") val account: String = "cartera",
    val envelopeId: Long? = null,   // si es una aportación a un apartado
)

/**
 * Apartado compartido (Súper, Servicios, Inyección…): una meta cada [periodMonths] meses
 * de la que tú pones [myPercent]%. Los gastos pagados con él usan cardLast4 = "env:<id>".
 */
@Entity(tableName = "envelopes")
data class Envelope(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountCents: Long,
    val periodMonths: Int,
    val myPercent: Int,
    val createdAt: Long,
)

/** Presupuesto mensual de una categoría (o "Total" para todo el mes). */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val category: String,
    val monthlyCents: Long,
)

/** "Este comercio se llama así para mí". La llave sale de merchantKey(). */
@Entity(tableName = "merchant_aliases")
data class MerchantAlias(
    @PrimaryKey val merchantKey: String,
    val alias: String,
)

/**
 * Una tarjeta detectada en las notificaciones (o agregada a mano).
 * Si le agregas dinero, el disponible = addedCents - compras hechas desde sinceTs.
 * Si mergedInto no es null, este número es parte de otra tarjeta (la principal).
 */
@Entity(tableName = "cards")
data class BankCard(
    @PrimaryKey val last4: String,
    val name: String,
    val addedCents: Long,
    val sinceTs: Long?,
    val createdAt: Long,
    val mergedInto: String? = null,
)
