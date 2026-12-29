package com.cosas.gastos.data

import com.cosas.gastos.parser.ParsedPurchase
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

class GastosRepository(private val db: AppDatabase) {

    fun observeAll(): Flow<List<Transaction>> = db.transactions().observeAll()
    fun observeCards(): Flow<List<BankCard>> = db.cards().observeAll()
    fun observeBudgets(): Flow<List<Budget>> = db.budgets().observeAll()
    fun observeCash(): Flow<List<CashEntry>> = db.cash().observeAll()

    // ---------- Efectivo ----------

    fun observeEnvelopes(): Flow<List<Envelope>> = db.envelopes().observeAll()

    /** Dinero que entra a una cuenta (nómina a Casa, regalo, etc.). No es gasto. */
    suspend fun addCashIncome(account: String, cents: Long, note: String?) {
        db.cash().insert(
            CashEntry(amountCents = cents, timestamp = System.currentTimeMillis(), kind = "ingreso", note = note, account = account)
        )
    }

    /** Pasa efectivo de una cuenta a otra (ej. de Casa a la Cartera). No es gasto. */
    suspend fun transferCash(from: String, to: String, cents: Long) {
        val now = System.currentTimeMillis()
        db.cash().insert(CashEntry(amountCents = -cents, timestamp = now, kind = "traspaso", note = "A ${accountName(to)}", account = from))
        db.cash().insert(CashEntry(amountCents = cents, timestamp = now, kind = "traspaso", note = "De ${accountName(from)}", account = to))
    }

    suspend fun deleteCashEntry(entry: CashEntry) = db.cash().delete(entry.id)

    /**
     * Cuadra una cuenta con el efectivo que cuentas.
     *  - Primera vez: guarda ese monto como saldo inicial.
     *  - Hay menos de lo esperado: registra la diferencia como "Efectivo sin detallar".
     *  - Hay más: registra un ajuste a favor.
     */
    suspend fun reconcileCash(actualCents: Long, account: String = CARTERA): ReconcileResult {
        val now = System.currentTimeMillis()
        val entries = db.cash().getAll()
        if (entries.none { it.account == account }) {
            db.cash().insert(
                CashEntry(amountCents = actualCents, timestamp = now, kind = "inicial", note = "Saldo inicial", account = account)
            )
            return ReconcileResult(null, actualCents, 0, firstTime = true, expense = null)
        }
        val expected = accountBalance(account, entries, db.transactions().getAll()) ?: 0L
        val diff = expected - actualCents
        var expense: Transaction? = null
        when {
            diff > 0 -> {
                val tx = Transaction(
                    merchant = "EFECTIVO",
                    amountCents = diff,
                    cardLast4 = payKeyOf(account),
                    timestamp = now,
                    source = SOURCE_CUADRE,
                    rawText = "",
                    dedupKey = "cuadre|$account|$now",
                    description = "Efectivo sin detallar",
                )
                val id = db.transactions().insert(tx)
                expense = tx.copy(id = id)
            }
            diff < 0 -> db.cash().insert(
                CashEntry(amountCents = -diff, timestamp = now, kind = "ajuste", note = "Dinero no registrado", account = account)
            )
        }
        return ReconcileResult(expected, actualCents, diff, firstTime = false, expense = expense)
    }

    // ---------- Apartados ----------

    suspend fun saveEnvelope(envelope: Envelope) { db.envelopes().upsert(envelope) }

    /** Borra el apartado; tus aportaciones regresan a Casa. Sus gastos se conservan. */
    suspend fun deleteEnvelope(envelope: Envelope) {
        db.cash().deleteForEnvelope(envelope.id)
        db.envelopes().delete(envelope.id)
    }

    /** Pasa dinero de Casa a un apartado (tu aportación). */
    suspend fun contribute(envelope: Envelope, cents: Long) {
        db.cash().insert(
            CashEntry(
                amountCents = -cents, timestamp = System.currentTimeMillis(), kind = "apartado",
                note = envelope.name, account = CASA, envelopeId = envelope.id,
            )
        )
    }

    /** Llena tu parte semanal de todos los apartados desde Casa. */
    suspend fun fillWeek(envelopes: List<Envelope>) {
        envelopes.filter { it.weeklyMine() > 0 }.forEach { contribute(it, it.weeklyMine()) }
    }

    private fun accountName(account: String) = if (account == CASA) "Casa" else "Cartera"

    /**
     * Guarda una compra: le pone el nombre y la categoría que ya conocemos del comercio
     * y registra su tarjeta si es nueva. Devuelve la compra guardada, o null si ya existía.
     */
    suspend fun record(
        purchase: ParsedPurchase,
        source: String,
        rawText: String,
        timestamp: Long,
        dedupKey: String,
    ): Transaction? {
        val key = merchantKey(purchase.merchant)
        val category = db.rules().categoryFor(key) ?: db.rules().categoryFor(purchase.merchant)
        val tx = Transaction(
            merchant = purchase.merchant,
            amountCents = purchase.amountCents,
            cardLast4 = purchase.cardLast4,
            timestamp = timestamp,
            source = source,
            rawText = rawText,
            category = category,
            dedupKey = dedupKey,
            displayName = db.aliases().aliasFor(key),
            installments = if (isInstallmentMerchant(purchase.merchant)) 0 else 1,
        )
        val id = db.transactions().insert(tx)
        val last4 = purchase.cardLast4
        if (last4 != null && source != "demo" && source != "prueba") {
            db.cards().insertIgnore(
                BankCard(last4, bankName(source), 0, null, System.currentTimeMillis())
            )
        }
        return if (id == -1L) null else tx.copy(id = id)
    }

    /** Guarda presupuestos; un valor null o 0 quita el presupuesto de esa categoría. */
    suspend fun saveBudgets(values: Map<String, Long?>) {
        values.forEach { (category, cents) ->
            if (cents == null || cents <= 0) db.budgets().delete(category)
            else db.budgets().upsert(Budget(category, cents))
        }
    }

    /** Gasto capturado a mano. */
    suspend fun addManual(
        merchant: String,
        cents: Long,
        category: String?,
        last4: String?,
        note: String?,
        description: String?,
        tags: List<String>,
        installments: Int,
    ) {
        val now = System.currentTimeMillis()
        val name = merchant.ifBlank { description ?: "Gasto" }
        db.transactions().insert(
            Transaction(
                merchant = name,
                amountCents = cents,
                cardLast4 = last4,
                timestamp = now,
                source = "manual",
                rawText = "",
                category = category,
                dedupKey = "manual|$now|${Random.nextInt()}",
                note = note,
                description = description,
                tags = tags.joinToString("|").ifBlank { null },
                installments = installments,
            )
        )
        if (category != null) learnCategory(name, category)
    }

    /**
     * Guarda la edición. Si cambió la categoría o el nombre, los recuerda para el comercio
     * y los aplica a sus otras compras.
     */
    suspend fun updateTransaction(old: Transaction, new: Transaction) {
        db.transactions().update(new)
        // Los gastos de cuadre no enseñan nada: cada uno puede ser algo distinto.
        if (new.source == SOURCE_CUADRE) return
        if (new.category != null && new.category != old.category) learnCategory(new.merchant, new.category)
        if (new.displayName != old.displayName && new.source != "manual") rename(new.merchant, new.displayName)
    }

    suspend fun delete(tx: Transaction) = db.transactions().delete(tx.id)

    /** Recuerda la categoría y la aplica a las compras sin categoría del mismo comercio. */
    private suspend fun learnCategory(merchant: String, category: String) {
        val key = merchantKey(merchant)
        db.rules().upsert(MerchantRule(key, category))
        val pending = db.transactions().getAll()
            .filter { it.category == null && merchantKey(it.merchant) == key }
            .map { it.copy(category = category) }
        if (pending.isNotEmpty()) db.transactions().updateAll(pending)
    }

    /** Recuerda el nombre (o lo olvida si es null) y lo aplica a todas las compras del comercio. */
    private suspend fun rename(merchant: String, alias: String?) {
        val key = merchantKey(merchant)
        if (alias == null) db.aliases().delete(key) else db.aliases().upsert(MerchantAlias(key, alias))
        val changed = db.transactions().getAll()
            .filter { it.source != "manual" && merchantKey(it.merchant) == key && it.displayName != alias }
            .map { it.copy(displayName = alias) }
        if (changed.isNotEmpty()) db.transactions().updateAll(changed)
    }

    // ---------- Tarjetas ----------

    /** Crea o renombra una tarjeta y, si addCents > 0, le suma dinero. */
    suspend fun saveCard(existing: BankCard?, name: String, last4: String, addCents: Long) {
        val now = System.currentTimeMillis()
        // Releer por si la unión de números cambió algo de esta tarjeta.
        val current = existing?.let { e -> db.cards().getAll().firstOrNull { it.last4 == e.last4 } ?: e }
        var card = current?.copy(name = name) ?: BankCard(last4, name, 0, null, now)
        if (addCents > 0) {
            card = card.copy(addedCents = card.addedCents + addCents, sinceTs = card.sinceTs ?: now)
        }
        db.cards().upsert(card)
    }

    suspend fun resetCard(card: BankCard) = db.cards().upsert(card.copy(addedCents = 0, sinceTs = null))

    /** Al borrar una tarjeta principal, sus otros números vuelven a ser tarjetas sueltas. */
    suspend fun deleteCard(card: BankCard) {
        db.cards().getAll().filter { it.mergedInto == card.last4 }
            .forEach { db.cards().upsert(it.copy(mergedInto = null)) }
        db.cards().delete(card.last4)
    }

    /**
     * Deja a [members] como números de la tarjeta [main] y separa los que ya no estén.
     * Si un número unido era a su vez principal de otros, esos también pasan a [main].
     */
    suspend fun setCardMembers(main: BankCard, members: Set<String>) {
        val all = db.cards().getAll()
        all.forEach { c ->
            when {
                c.last4 == main.last4 -> Unit
                c.last4 in members || c.mergedInto in members ->
                    if (c.mergedInto != main.last4) db.cards().upsert(c.copy(mergedInto = main.last4))
                c.mergedInto == main.last4 -> db.cards().upsert(c.copy(mergedInto = null))
            }
        }
    }

    private fun bankName(source: String): String =
        if (source.split('.').contains("nu")) "Nu" else "Tarjeta"
}
