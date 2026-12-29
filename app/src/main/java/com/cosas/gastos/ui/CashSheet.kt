package com.cosas.gastos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cosas.gastos.data.BankCard
import com.cosas.gastos.data.CARTERA
import com.cosas.gastos.data.CASA
import com.cosas.gastos.data.CASH
import com.cosas.gastos.data.CashEntry
import com.cosas.gastos.data.Envelope
import com.cosas.gastos.data.HOME
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.data.envelopeIdOf
import com.cosas.gastos.data.envelopeKey
import com.cosas.gastos.data.monthlyMine
import com.cosas.gastos.data.payKeyOf
import com.cosas.gastos.data.weeklyMine
import com.cosas.gastos.service.CashReminders

/** Todo lo necesario para mostrar con qué se pagó un gasto. */
data class PayContext(val cards: List<BankCard>, val envelopes: List<Envelope>) {
    fun label(tx: Transaction): String? = when (val k = tx.cardLast4) {
        CASH -> "Cartera"
        HOME -> "Casa"
        null -> if (tx.source == "manual") "Otra" else null
        else -> envelopeIdOf(k)?.let { id -> "Apartado " + (envelopes.firstOrNull { it.id == id }?.name ?: "") }
            ?: resolveCard(k, cards)?.let { "${it.name} •• $k" } ?: "•• $k"
    }
}

internal fun accountTitle(account: String) = if (account == CASA) "Casa" else "Cartera"
internal fun accountIcon(account: String) = if (account == CASA) LineIcons.House else LineIcons.Wallet

// ---------- Tarjetas de cuentas ----------

@Composable
fun CashCard(account: String, balance: Long?, lastReconcile: Long, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpen)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(accountIcon(account), 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (account == CASA) "Efectivo en casa" else "Efectivo en cartera",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (balance != null) {
                Text(balance.asMoney(), style = MaterialTheme.typography.headlineSmall.merge(Tnum),
                    color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                Text(
                    when {
                        account == CASA -> "Aquí llega tu nómina"
                        lastReconcile > 0 -> "Estimado · último cuadre ${timeAgo(lastReconcile)}"
                        else -> "Estimado"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Toca para empezar", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (account == CASA) "Anota tu nómina o cuánto tienes guardado" else "Dime cuánto traes y llevo la cuenta",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        Icon(LineIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

private fun timeAgo(ts: Long): String {
    val mins = (System.currentTimeMillis() - ts) / 60_000
    return when {
        mins < 60 -> "hace ${mins.coerceAtLeast(1)} min"
        mins < 24 * 60 -> "hace ${mins / 60} h"
        else -> "hace ${mins / (24 * 60)} días"
    }
}

// ---------- Panel de una cuenta ----------

@Composable
private fun MoneyField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) }, prefix = { Text("$") }, singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SecondaryAction(icon: ImageVector, text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Panel de Cartera o Casa.
 * Cartera: cuadrar y traer dinero de Casa. Casa: anotar nómina, pasar a la cartera y contar lo guardado.
 */
@Composable
fun CashAccountSheet(
    account: String,
    balance: Long?,
    entries: List<CashEntry>,
    txs: List<Transaction>,
    onReconcile: (Long) -> Unit,
    onIncome: (Long, String?) -> Unit,
    onTransfer: (Long) -> Unit,
    onDeleteEntry: (CashEntry) -> Unit,
    onTx: (Transaction) -> Unit,
) {
    val isHome = account == CASA
    var actual by remember { mutableStateOf("") }
    var income by remember { mutableStateOf("") }
    var incomeNote by remember { mutableStateOf("Nómina") }
    var transfer by remember { mutableStateOf("") }
    val actualCents = CashReminders.parseAmount(actual)
    val incomeCents = parseCents(income)
    val transferCents = parseCents(transfer)

    SheetColumn {
        SheetHeader(
            accountIcon(account), accountTitle(account),
            if (isHome) "Tu efectivo guardado" else "Lo que traes encima",
        )

        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FieldLabel(if (balance == null) "Aún no empiezas" else if (isHome) "Deberías tener" else "Deberías traer")
                Text(balance?.asMoney() ?: "—", style = MaterialTheme.typography.headlineMedium.merge(Tnum))
                Text(
                    when {
                        balance == null && isHome -> "Anota tu nómina o cuenta lo que tienes guardado."
                        balance == null -> "Cuenta tu efectivo y escríbelo abajo: será tu saldo inicial."
                        isHome -> "Nómina, menos lo que pasas a la cartera, a tus apartados y lo que pagas desde casa."
                        else -> "Lo que traías, más lo que sacaste de casa, menos tus gastos en efectivo."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (isHome) {
            // ---- Ingresos ----
            FieldLabel("Recibí dinero")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Nómina", "Regalo", "Me pagaron", "Otro").forEach { n ->
                    ChoiceChip(n, incomeNote == n) { incomeNote = n }
                }
            }
            MoneyField(income, { income = it }, "Monto recibido", income.isNotBlank() && incomeCents == null)
            PrimaryButton("Guardar en Casa", enabled = incomeCents != null) {
                onIncome(incomeCents!!, incomeNote); income = ""
            }
        }

        // ---- Traspaso ----
        FieldLabel(if (isHome) "Pasar a la cartera" else "Traer dinero de Casa")
        MoneyField(transfer, { transfer = it }, "Monto", transfer.isNotBlank() && transferCents == null)
        SecondaryAction(
            if (isHome) LineIcons.Wallet else LineIcons.House,
            if (isHome) "Pasar a la cartera" else "Lo saqué de Casa",
            enabled = transferCents != null,
        ) { onTransfer(transferCents!!); transfer = "" }

        // ---- Cuadrar ----
        FieldLabel(if (isHome) "Contar lo que hay en casa" else "Cuadrar")
        MoneyField(actual, { actual = it }, if (isHome) "¿Cuánto hay guardado?" else "¿Cuánto traes ahora?",
            actual.isNotBlank() && actualCents == null)
        if (actualCents != null && balance != null) {
            val diff = balance - actualCents
            Text(
                when {
                    diff > 0 -> "Falta ${diff.asMoney()}. Se registrará como \"Efectivo sin detallar\" y luego puedes editarlo."
                    diff < 0 -> "Sobra ${(-diff).asMoney()}. Se registrará como dinero no anotado."
                    else -> "Cuadra perfecto."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (isHome) {
            SecondaryAction(LineIcons.Check, if (balance == null) "Empezar con este saldo" else "Cuadrar Casa",
                enabled = actualCents != null) { onReconcile(actualCents!!); actual = "" }
        } else {
            PrimaryButton(if (balance == null) "Empezar con este saldo" else "Cuadrar", enabled = actualCents != null) {
                onReconcile(actualCents!!); actual = ""
            }
        }

        // ---- Historial ----
        val key = payKeyOf(account)
        History(
            entries.filter { it.account == account },
            txs.filter { it.cardLast4 == key },
            onDeleteEntry, onTx,
        )
    }
}

@Composable
private fun History(
    entries: List<CashEntry>,
    txs: List<Transaction>,
    onDeleteEntry: (CashEntry) -> Unit,
    onTx: (Transaction) -> Unit,
) {
    val history = (entries.map { it.timestamp to it } + txs.map { it.timestamp to it })
        .sortedByDescending { it.first }.take(20)
    if (history.isEmpty()) return
    FieldLabel("Últimos movimientos")
    history.forEach { (ts, item) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                .clickable(enabled = item is Transaction) { (item as? Transaction)?.let(onTx) }
                .padding(vertical = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    when (item) {
                        is CashEntry -> item.note ?: item.kind.capitalized()
                        is Transaction -> item.title
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(fullDate(ts), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (item) {
                is CashEntry -> {
                    val positive = item.amountCents >= 0
                    Text(
                        (if (positive) "+" else "−") + kotlin.math.abs(item.amountCents).asMoney(),
                        style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.SemiBold,
                        color = if (positive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(onClick = { onDeleteEntry(item) }) {
                        Icon(LineIcons.Close, "Quitar", modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is Transaction -> Text("−" + item.amountCents.asMoney(),
                    style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------- Apartados ----------

/** Cómo va un apartado: tus aportaciones y lo gastado, en el mes y en total. */
data class EnvelopeStatus(
    val contributedMonth: Long,
    val spentMonth: Long,
    val contributedTotal: Long,
    val spentTotal: Long,
)

internal fun envelopeStatus(e: Envelope, entries: List<CashEntry>, charges: List<Transaction>): EnvelopeStatus {
    val start = startOfMonth(0)
    val end = startOfMonth(1)
    val contributions = entries.filter { it.envelopeId == e.id }
    val spent = charges.filter { it.cardLast4 == envelopeKey(e.id) }
    return EnvelopeStatus(
        contributedMonth = -contributions.filter { it.timestamp in start until end }.sumOf { it.amountCents },
        spentMonth = spent.filter { it.timestamp in start until end }.sumOf { it.amountCents },
        contributedTotal = -contributions.sumOf { it.amountCents },
        spentTotal = spent.filter { it.timestamp <= System.currentTimeMillis() }.sumOf { it.amountCents },
    )
}

internal fun periodLabel(months: Int) = when (months) {
    1 -> "al mes"; 2 -> "cada 2 meses"; 6 -> "cada 6 meses"; 12 -> "al año"; else -> "cada $months meses"
}

@Composable
fun EnvelopeRow(e: Envelope, status: EnvelopeStatus, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(LineIcons.Package, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row {
                Text(e.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${e.amountCents.asCompactMoney()} ${periodLabel(e.periodMonths)}",
                    style = MaterialTheme.typography.labelMedium.merge(Tnum),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (e.periodMonths == 1) {
                val frac = status.spentMonth.toFloat() / e.amountCents.coerceAtLeast(1)
                ProgressBar(frac, if (frac > 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
                Text(
                    "Gastado ${status.spentMonth.asCompactMoney()} este mes · tu parte ${e.weeklyMine().asCompactMoney()}/sem",
                    style = MaterialTheme.typography.labelSmall.merge(Tnum),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val mineTotal = e.amountCents * e.myPercent / 100
                val saved = status.contributedTotal - status.spentTotal
                ProgressBar(saved.toFloat() / mineTotal.coerceAtLeast(1), MaterialTheme.colorScheme.secondary)
                Text(
                    "Llevas ${saved.asCompactMoney()} de tu parte (${mineTotal.asCompactMoney()}) · ${e.weeklyMine().asCompactMoney()}/sem",
                    style = MaterialTheme.typography.labelSmall.merge(Tnum),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Detalle del apartado: aportar tu parte desde Casa e historial. */
@Composable
fun EnvelopeSheet(
    e: Envelope,
    status: EnvelopeStatus,
    entries: List<CashEntry>,
    txs: List<Transaction>,
    onContribute: (Long) -> Unit,
    onEdit: () -> Unit,
    onDeleteEntry: (CashEntry) -> Unit,
    onTx: (Transaction) -> Unit,
) {
    var amount by remember { mutableStateOf(centsToField(e.weeklyMine())) }
    val cents = parseCents(amount)
    SheetColumn {
        SheetHeader(LineIcons.Package, e.name, "${e.amountCents.asMoney()} ${periodLabel(e.periodMonths)} · tú pones ${e.myPercent}%")

        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatLine("Tu parte", "${e.monthlyMine().asMoney()} al mes · ${e.weeklyMine().asMoney()} por semana")
                StatLine("Aportaste este mes", status.contributedMonth.asMoney())
                StatLine("Gastado este mes", status.spentMonth.asMoney())
                StatLine("Aportaste en total", status.contributedTotal.asMoney())
                Text(
                    "Cuando conectemos la app con tu pareja, aquí también se verá lo que ella aporta y el saldo real del apartado.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        FieldLabel("Aportar desde Casa")
        MoneyField(amount, { amount = it }, "Monto", amount.isNotBlank() && cents == null)
        PrimaryButton("Aportar ${cents?.asMoney() ?: ""}", enabled = cents != null) { onContribute(cents!!) }
        SecondaryAction(LineIcons.Pencil, "Editar apartado", enabled = true, onClick = onEdit)

        History(
            entries.filter { it.envelopeId == e.id },
            txs.filter { it.cardLast4 == envelopeKey(e.id) },
            onDeleteEntry, onTx,
        )
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.SemiBold)
    }
}

/** Crear o editar un apartado. */
@Composable
fun EnvelopeEditor(
    initial: Envelope?,
    onSave: (Envelope) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amount by remember { mutableStateOf(initial?.amountCents?.let(::centsToField) ?: "") }
    var period by remember { mutableStateOf(initial?.periodMonths ?: 1) }
    var percent by remember { mutableStateOf((initial?.myPercent ?: 70).toString()) }
    val cents = parseCents(amount)
    val pct = percent.toIntOrNull()?.takeIf { it in 1..100 }

    SheetColumn {
        SheetHeader(LineIcons.Package, if (initial == null) "Nuevo apartado" else "Editar apartado", null)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Súper", "Servicios", "Salidas", "Inyección", "Gas", "Internet").forEach { n ->
                ChoiceChip(n, name == n) { name = n }
            }
        }
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Nombre") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        MoneyField(amount, { amount = it }, "Meta entre los dos", amount.isNotBlank() && cents == null)

        FieldLabel("Cada cuánto")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Mensual", 2 to "Bimestral", 6 to "Cada 6 meses", 12 to "Anual").forEach { (m, label) ->
                ChoiceChip(label, period == m) { period = m }
            }
        }

        FieldLabel("Tu porcentaje")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50, 60, 70, 80, 100).forEach { p -> ChoiceChip("$p%", pct == p) { percent = p.toString() } }
        }
        OutlinedTextField(
            value = percent, onValueChange = { v -> percent = v.filter { it.isDigit() }.take(3) },
            label = { Text("Otro porcentaje") }, suffix = { Text("%") }, singleLine = true,
            isError = pct == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        if (cents != null && pct != null) {
            val preview = Envelope(0, name, cents, period, pct, 0)
            Text(
                "Tu parte: ${preview.monthlyMine().asMoney()} al mes · ${preview.weeklyMine().asMoney()} por semana. " +
                    "Tu pareja: ${(cents * (100 - pct) / 100 / period).asMoney()} al mes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        PrimaryButton("Guardar", enabled = name.isNotBlank() && cents != null && pct != null) {
            onSave(
                Envelope(
                    id = initial?.id ?: 0,
                    name = name.trim(),
                    amountCents = cents!!,
                    periodMonths = period,
                    myPercent = pct!!,
                    createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                )
            )
        }
        onDelete?.let {
            TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) {
                Icon(LineIcons.Trash, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Eliminar apartado (tus aportaciones regresan a Casa)", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Botón para llenar tu parte semanal de todos los apartados. */
@Composable
fun FillWeekButton(envelopes: List<Envelope>, onFill: () -> Unit) {
    val total = envelopes.sumOf { it.weeklyMine() }
    if (total <= 0) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onFill)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Llenar mi parte de la semana", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimary)
            Text("${total.asMoney()} de Casa a ${envelopes.size} apartados",
                style = MaterialTheme.typography.labelSmall.merge(Tnum),
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f))
        }
        Icon(LineIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
    }
}
