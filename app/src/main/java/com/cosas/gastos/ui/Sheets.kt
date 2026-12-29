package com.cosas.gastos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosas.gastos.data.BankCard
import com.cosas.gastos.data.CASH
import com.cosas.gastos.data.Envelope
import com.cosas.gastos.data.HOME
import com.cosas.gastos.data.envelopeKey
import com.cosas.gastos.data.Transaction

data class TxDraft(
    val description: String?,
    val merchant: String,
    val amountCents: Long,
    val installments: Int,
    val category: String?,
    val tags: List<String>,
    val cardLast4: String?,
    val note: String?,
)

private val INSTALLMENT_OPTIONS = listOf(1, 3, 6, 9, 12, 18, 24)

@Composable
internal fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
internal fun FieldLabel(text: String) {
    Text(
        text.uppercase(MX),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
internal fun SheetHeader(icon: ImageVector, title: String, subtitle: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun DangerButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(LineIcons.Trash, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Hint(text: String, accent: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (accent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------- Movimiento (nuevo o edición) ----------

@Composable
fun TransactionEditor(
    initial: Transaction?,
    cards: List<BankCard>,
    envelopes: List<Envelope>,
    allTags: List<String>,
    onSave: (TxDraft) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val mainCards = cards.filter { it.mergedInto == null }
    val initialCard = resolveCard(initial?.cardLast4, cards)?.last4 ?: initial?.cardLast4

    var description by remember { mutableStateOf(initial?.description ?: "") }
    var merchant by remember { mutableStateOf(initial?.merchantLabel ?: "") }
    var amount by remember { mutableStateOf(initial?.amountCents?.let(::centsToField) ?: "") }
    var installments by remember { mutableStateOf(initial?.installments ?: 1) }
    var customMonths by remember {
        mutableStateOf(initial?.installments?.takeIf { it > 1 && it !in INSTALLMENT_OPTIONS }?.toString() ?: "")
    }
    var category by remember { mutableStateOf(categoryOf(initial?.category)?.name) }
    val tags = remember { mutableStateListOf<String>().apply { addAll(initial?.tagList.orEmpty()) } }
    var newTag by remember { mutableStateOf("") }
    // Lo que capturas a mano casi siempre es efectivo.
    var card by remember { mutableStateOf(if (initial != null) initialCard else CASH) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val cents = parseCents(amount)

    fun addTag() {
        val t = newTag.trim().replace("|", "")
        if (t.isNotEmpty() && tags.none { it.equals(t, ignoreCase = true) }) tags += t
        newTag = ""
    }

    // Opciones de tarjeta: las principales + la del movimiento si ya no existe.
    val envelopeOptions = envelopes.map { envelopeKey(it.id) to "Apartado ${it.name}" }
    val special = setOf(CASH, HOME) + envelopeOptions.map { it.first }
    val cardOptions = mainCards.map { it.last4 to "${it.name} •• ${it.last4}" } +
        listOfNotNull(initialCard?.takeIf { l -> l !in special && mainCards.none { it.last4 == l } }?.let { it to "•• $it" })
    val tagOptions = (allTags + tags).distinct()

    SheetColumn {
        SheetHeader(
            icon = if (initial == null) LineIcons.Plus else LineIcons.Pencil,
            title = if (initial == null) "Nuevo movimiento" else "Editar movimiento",
            subtitle = initial?.let { fullDate(it.timestamp) },
        )

        OutlinedTextField(
            value = description, onValueChange = { description = it },
            label = { Text("Descripción (opcional)") },
            placeholder = { Text("Ej. Salida con amigos") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = merchant, onValueChange = { merchant = it },
            label = { Text("Comercio") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        Hint("Si pones descripción, se muestra en lugar del comercio.")

        OutlinedTextField(
            value = amount, onValueChange = { amount = it },
            label = { Text("Monto total") }, prefix = { Text("$") }, singleLine = true,
            isError = amount.isNotBlank() && cents == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
            modifier = Modifier.fillMaxWidth(),
        )

        // ---- Pagos a meses ----
        FieldLabel("Pagos")
        if (installments == 0) {
            Hint("Nu marcó esta compra como \"a meses\". Elige a cuántos para dividirla.", accent = true)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            INSTALLMENT_OPTIONS.forEach { n ->
                ChoiceChip(if (n == 1) "De contado" else "$n meses", installments == n && customMonths.isEmpty()) {
                    installments = n; customMonths = ""
                }
            }
        }
        OutlinedTextField(
            value = customMonths,
            onValueChange = { v ->
                customMonths = v.filter { it.isDigit() }.take(2)
                customMonths.toIntOrNull()?.takeIf { it >= 1 }?.let { installments = it }
            },
            label = { Text("Otro número de meses") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (installments > 1 && cents != null) {
            Hint("${installments} pagos de ${(cents / installments).asMoney()} al mes. " +
                "Cada mes solo cuenta la mensualidad.", accent = true)
        }

        FieldLabel("Categoría")
        CategoryGrid(selected = category) { category = it.name }

        // ---- Etiquetas ----
        FieldLabel("Etiquetas")
        if (tagOptions.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tagOptions.forEach { t ->
                    val selected = tags.any { it.equals(t, ignoreCase = true) }
                    ChoiceChip("# $t", selected) {
                        if (selected) tags.removeAll { it.equals(t, ignoreCase = true) } else tags += t
                    }
                }
            }
        }
        OutlinedTextField(
            value = newTag, onValueChange = { newTag = it },
            label = { Text("Nueva etiqueta") },
            placeholder = { Text("Ej. Viaje Mazatlán") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { addTag() }),
            trailingIcon = {
                IconButton(onClick = { addTag() }, enabled = newTag.isNotBlank()) {
                    Icon(LineIcons.Plus, "Agregar etiqueta", modifier = Modifier.size(20.dp))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        FieldLabel("Pagado con")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoiceChip("Cartera", card == CASH) { card = CASH }
            ChoiceChip("Casa", card == HOME) { card = HOME }
            envelopeOptions.forEach { (key, label) -> ChoiceChip(label, card == key) { card = key } }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cardOptions.forEach { (last4, label) -> ChoiceChip(label, card == last4) { card = last4 } }
            ChoiceChip("Otra", card == null) { card = null }
        }

        OutlinedTextField(
            value = note, onValueChange = { note = it },
            label = { Text("Nota (opcional)") },
            leadingIcon = { Icon(LineIcons.Note, null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.fillMaxWidth(),
        )

        if (initial != null && initial.rawText.isNotBlank()) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("Notificación original")
                    Text(initial.rawText, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (initial != null && initial.source != "manual") {
            val renamed = merchant.trim().isNotEmpty() && merchant.trim() != initial.merchantLabel
            val recat = category != null && category != categoryOf(initial.category)?.name
            val what = when {
                renamed && recat -> "El nombre del comercio y la categoría se aplicarán"
                renamed -> "El nombre del comercio se aplicará"
                recat -> "La categoría se aplicará"
                else -> null
            }
            what?.let {
                Hint("$it a todas las compras de ${prettyMerchant(initial.merchant)}, también a las que lleguen después.", accent = true)
            }
        }

        val valid = (merchant.isNotBlank() || description.isNotBlank()) && cents != null
        PrimaryButton("Guardar", enabled = valid) {
            // Si no cambiaste la tarjeta, se conserva el número real con el que se pagó.
            val chosenCard = if (initial != null && card == initialCard) initial.cardLast4 else card
            onSave(
                TxDraft(
                    description = description.trim().ifBlank { null },
                    merchant = merchant.trim(),
                    amountCents = cents!!,
                    installments = installments,
                    category = category,
                    tags = tags.toList(),
                    cardLast4 = chosenCard,
                    note = note.trim().ifBlank { null },
                )
            )
        }
        onDelete?.let { DangerButton("Eliminar movimiento", it) }
    }
}

@Composable
private fun CategoryGrid(selected: String?, onPick: (Category) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CATEGORIES.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { cat ->
                    val isSel = cat.name == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSel) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .clickable { onPick(cat) }
                            .padding(vertical = 14.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            cat.icon, null,
                            tint = if (isSel) MaterialTheme.colorScheme.onSecondary
                            else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            cat.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (isSel) MaterialTheme.colorScheme.onSecondary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Tarjeta (nueva o edición) ----------

@Composable
fun CardEditor(
    card: BankCard?,
    cards: List<BankCard>,
    spent: Long,
    onSave: (name: String, last4: String, addCents: Long, members: Set<String>) -> Unit,
    onReset: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(card?.name ?: "Nu") }
    var last4 by remember { mutableStateOf(card?.last4 ?: "") }
    var add by remember { mutableStateOf("") }
    val members = remember {
        mutableStateListOf<String>().apply {
            card?.let { c -> addAll(cards.filter { it.mergedInto == c.last4 }.map { it.last4 }) }
        }
    }
    val addCents: Long? = if (add.isBlank()) 0L else parseCents(add)
    val last4Ok = last4.length == 4 && last4.all { it.isDigit() }
    // Números que se pueden unir: todos menos esta tarjeta y los que ya pertenecen a otra.
    val joinable = if (card == null) emptyList()
    else cards.filter { it.last4 != card.last4 && (it.mergedInto == null || it.mergedInto == card.last4) }

    SheetColumn {
        SheetHeader(
            icon = LineIcons.CreditCard,
            title = card?.name ?: "Nueva tarjeta",
            subtitle = card?.let { "Terminación " + (listOf(it.last4) + members).joinToString(" · ") { n -> "•• $n" } },
        )

        if (card != null) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (card.addedCents > 0) {
                        val available = card.addedCents - spent
                        FieldLabel("Disponible")
                        Text(
                            available.asMoney(),
                            style = MaterialTheme.typography.headlineMedium.merge(Tnum),
                            color = if (available < 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        ProgressBar(
                            spent.toFloat() / card.addedCents,
                            if (available < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            "Gastado ${spent.asMoney()} de ${card.addedCents.asMoney()} desde el ${shortDate(card.sinceTs ?: 0)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FieldLabel("Gastado este mes")
                        Text(spent.asMoney(), style = MaterialTheme.typography.headlineMedium.merge(Tnum))
                        Hint("Agrégale dinero para llevar su disponible.")
                    }
                }
            }
        }

        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Nombre") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        if (card == null) {
            OutlinedTextField(
                value = last4, onValueChange = { v -> last4 = v.filter { it.isDigit() }.take(4) },
                label = { Text("Últimos 4 dígitos") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // ---- Unir números ----
        if (joinable.isNotEmpty()) {
            FieldLabel("Otros números de esta tarjeta")
            Hint("Marca los números que en realidad son esta misma tarjeta (física, digital, temporal…). Sus compras se sumarán aquí.")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                joinable.forEach { c ->
                    val selected = c.last4 in members
                    ChoiceChip("•• ${c.last4}  ${c.name}", selected) {
                        if (selected) members.remove(c.last4) else members.add(c.last4)
                    }
                }
            }
        }

        FieldLabel("Agregar dinero")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(10_000L, 50_000L, 100_000L, 200_000L).forEach { c ->
                ChoiceChip("+${c.asMoney()}", selected = false) {
                    add = centsToField((parseCents(add) ?: 0L) + c)
                }
            }
        }
        OutlinedTextField(
            value = add, onValueChange = { add = it },
            label = { Text("Cantidad a agregar") }, prefix = { Text("$") }, singleLine = true,
            isError = addCents == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
            leadingIcon = { Icon(LineIcons.Wallet, null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Hint("Cada compra con esta tarjeta se descuenta del disponible a partir de que le agregas dinero. Las compras a meses descuentan solo su mensualidad.")

        PrimaryButton(
            text = if ((addCents ?: 0L) > 0) "Guardar y agregar ${addCents!!.asMoney()}" else "Guardar",
            enabled = name.isNotBlank() && last4Ok && addCents != null,
        ) { onSave(name.trim(), last4, addCents ?: 0L, members.toSet()) }

        onReset?.let {
            if (card != null && card.addedCents > 0) {
                TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("Reiniciar saldo a $0") }
            }
        }
        onDelete?.let { DangerButton("Eliminar tarjeta", it) }
    }
}
