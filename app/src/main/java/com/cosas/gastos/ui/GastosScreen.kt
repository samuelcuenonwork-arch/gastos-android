package com.cosas.gastos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosas.gastos.data.BackupService
import com.cosas.gastos.data.BankCard
import com.cosas.gastos.data.GastosRepository
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.data.expandInstallments
import com.cosas.gastos.data.CASH
import com.cosas.gastos.data.CARTERA
import com.cosas.gastos.data.CASA
import com.cosas.gastos.data.Envelope
import com.cosas.gastos.data.accountBalance
import com.cosas.gastos.data.weeklyMine
import com.cosas.gastos.data.cashBalance
import com.cosas.gastos.service.CashReminders
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.cosas.gastos.data.months
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class Tab(val label: String, val icon: ImageVector) {
    RESUMEN("Resumen", LineIcons.PieChart),
    MOVIMIENTOS("Movimientos", LineIcons.ListIcon),
    TARJETAS("Cuentas", LineIcons.Wallet),
}

private sealed interface SheetState {
    data class EditTx(val tx: Transaction) : SheetState
    data object NewTx : SheetState
    data class EditCard(val card: BankCard) : SheetState
    data object NewCard : SheetState
    data class WeekChart(val monthOffset: Int) : SheetState
    data object Settings : SheetState
    data object Budgets : SheetState
    data class CashAccount(val account: String) : SheetState
    data class EnvelopeDetail(val envelope: Envelope) : SheetState
    data class EditEnvelope(val envelope: Envelope?) : SheetState
}

/** Cuántos meses hacia atrás se pueden deslizar en el resumen. */
private const val MONTHS_BACK = 24

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GastosScreen(
    repo: GastosRepository,
    backup: BackupService,
    listenerEnabled: Boolean,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onEnableClick: () -> Unit,
) {
    val txFlow = remember { repo.observeAll() }
    val cardFlow = remember { repo.observeCards() }
    val txs by txFlow.collectAsState(initial = emptyList())
    val cards by cardFlow.collectAsState(initial = emptyList())
    val budgetFlow = remember { repo.observeBudgets() }
    val budgetList by budgetFlow.collectAsState(initial = emptyList())
    val budgets = budgetList.associate { it.category to it.monthlyCents }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // Cargos reales por mes: las compras a meses se dividen en mensualidades.
    val charges = remember(txs) { txs.expandInstallments() }
    val allTags = remember(txs) { txs.flatMap { it.tagList }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }
    val mainCards = cards.filter { it.mergedInto == null }
    // Efectivo
    val context = LocalContext.current
    val cashFlow = remember { repo.observeCash() }
    val cashEntries by cashFlow.collectAsState(initial = emptyList())
    val cashBalanceNow = remember(cashEntries, txs) { cashBalance(cashEntries, txs) }
    val homeBalance = remember(cashEntries, txs) { accountBalance(CASA, cashEntries, txs) }
    val envelopeFlow = remember { repo.observeEnvelopes() }
    val envelopes by envelopeFlow.collectAsState(initial = emptyList())
    val pay = PayContext(cards, envelopes)
    val cashPrefs = remember { context.getSharedPreferences(CashReminders.PREFS, Context.MODE_PRIVATE) }
    val lastReconcile = remember(cashEntries, txs) { cashPrefs.getLong(CashReminders.KEY_LAST, 0L) }
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<SheetState?>(null) }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    val tab = Tab.entries[tabIndex]

    // Página MONTHS_BACK = este mes; las anteriores son meses pasados.
    val monthPager = rememberPagerState(initialPage = MONTHS_BACK) { MONTHS_BACK + 1 }
    val monthStart = remember { startOfMonth(0) }

    // Atrás desde Movimientos o Tarjetas regresa al Resumen.
    BackHandler(enabled = tab != Tab.RESUMEN) { tabIndex = Tab.RESUMEN.ordinal }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = t == tab,
                        onClick = { tabIndex = t.ordinal },
                        icon = { Icon(t.icon, contentDescription = null, modifier = Modifier.size(22.dp)) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.secondary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            // El padding superior va en el modifier para que la lista se corte bajo la barra de estado.
            modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            item(key = "header-${tab.name}") {
                Header(
                    subtitle = when (tab) {
                        Tab.RESUMEN -> greeting()
                        Tab.MOVIMIENTOS -> if (txs.size == 1) "1 movimiento" else "${txs.size} movimientos"
                        Tab.TARJETAS -> "Efectivo, apartados y tarjetas"
                    },
                    title = if (tab == Tab.RESUMEN) "Mis gastos" else tab.label,
                    isDark = isDark,
                    onToggleTheme = onToggleTheme,
                    onAdd = { sheet = if (tab == Tab.TARJETAS) SheetState.NewCard else SheetState.NewTx },
                    onSettings = { sheet = SheetState.Settings },
                )
            }
            when (tab) {
                Tab.RESUMEN -> resumen(
                    txs = txs,
                    charges = charges,
                    pay = pay,
                    budgets = budgets,
                    onEditBudgets = { sheet = SheetState.Budgets },
                    cashCard = { CashCard(CARTERA, cashBalanceNow, lastReconcile) { sheet = SheetState.CashAccount(CARTERA) } },
                    listenerEnabled = listenerEnabled,
                    pager = monthPager,
                    onEnableClick = onEnableClick,
                    onMonthClick = { sheet = SheetState.WeekChart(it) },
                    onTx = { sheet = SheetState.EditTx(it) },
                    onSeeAll = { tabIndex = Tab.MOVIMIENTOS.ordinal },
                )
                Tab.MOVIMIENTOS -> movimientos(
                    txs = txs,
                    pay = pay,
                    query = query,
                    onQuery = { query = it },
                    categoryFilter = categoryFilter,
                    onCategoryFilter = { categoryFilter = it },
                    allTags = allTags,
                    tagFilter = tagFilter,
                    onTagFilter = { tagFilter = it },
                ) { sheet = SheetState.EditTx(it) }
                Tab.TARJETAS -> tarjetas(
                    cashCards = {
                        CashCard(CARTERA, cashBalanceNow, lastReconcile) { sheet = SheetState.CashAccount(CARTERA) }
                        CashCard(CASA, homeBalance, 0L) { sheet = SheetState.CashAccount(CASA) }
                    },
                    envelopes = envelopes,
                    envelopeRow = { e ->
                        EnvelopeRow(e, envelopeStatus(e, cashEntries, charges)) { sheet = SheetState.EnvelopeDetail(e) }
                    },
                    fillWeek = {
                        FillWeekButton(envelopes) {
                            scope.launch { repo.fillWeek(envelopes) }
                            Toast.makeText(
                                context, "Listo: ${envelopes.sumOf { it.weeklyMine() }.asMoney()} de Casa a tus apartados",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onNewEnvelope = { sheet = SheetState.EditEnvelope(null) },
                    cards = cards,
                    spentFor = { spentOnCard(it, cards, charges, monthStart) },
                    onCard = { sheet = SheetState.EditCard(it) },
                    onAdd = { sheet = SheetState.NewCard },
                )
            }
        }
    }

    sheet?.let { s ->
        val close = { sheet = null }
        ModalBottomSheet(
            onDismissRequest = close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            when (s) {
                is SheetState.EditTx -> TransactionEditor(
                    initial = s.tx,
                    cards = cards,
                    envelopes = envelopes,
                    allTags = allTags,
                    onSave = { d ->
                        val manual = s.tx.source == "manual"
                        val updated = s.tx.copy(
                            // En gastos a mano el comercio es el nombre en sí; en los del banco es un alias.
                            merchant = if (manual) d.merchant.ifBlank { s.tx.merchant } else s.tx.merchant,
                            displayName = if (manual) null
                            else d.merchant.takeIf { it.isNotBlank() && it != prettyMerchant(s.tx.merchant) },
                            description = d.description,
                            amountCents = d.amountCents,
                            installments = d.installments,
                            category = d.category,
                            tags = d.tags.joinToString("|").ifBlank { null },
                            cardLast4 = d.cardLast4,
                            note = d.note,
                        )
                        scope.launch { repo.updateTransaction(s.tx, updated) }
                        close()
                    },
                    onDelete = { scope.launch { repo.delete(s.tx) }; close() },
                )

                SheetState.NewTx -> TransactionEditor(
                    initial = null,
                    cards = cards,
                    envelopes = envelopes,
                    allTags = allTags,
                    onSave = { d ->
                        scope.launch {
                            repo.addManual(
                                d.merchant, d.amountCents, d.category, d.cardLast4, d.note,
                                d.description, d.tags, d.installments,
                            )
                        }
                        close()
                    },
                    onDelete = null,
                )

                is SheetState.EditCard -> CardEditor(
                    card = s.card,
                    cards = cards,
                    spent = spentOnCard(s.card, cards, charges, monthStart),
                    onSave = { name, last4, add, members ->
                        scope.launch {
                            repo.setCardMembers(s.card, members)
                            repo.saveCard(s.card, name, last4, add)
                        }
                        close()
                    },
                    onReset = { scope.launch { repo.resetCard(s.card) }; close() },
                    onDelete = { scope.launch { repo.deleteCard(s.card) }; close() },
                )

                SheetState.NewCard -> CardEditor(
                    card = null,
                    cards = cards,
                    spent = 0,
                    onSave = { name, last4, add, _ ->
                        scope.launch { repo.saveCard(cards.firstOrNull { it.last4 == last4 }, name, last4, add) }
                        close()
                    },
                    onReset = null,
                    onDelete = null,
                )

                is SheetState.WeekChart -> WeekChartSheet(s.monthOffset, charges)

                SheetState.Settings -> SettingsSheet(backup, txs.size)

                is SheetState.CashAccount -> CashAccountSheet(
                    account = s.account,
                    balance = if (s.account == CASA) homeBalance else cashBalanceNow,
                    entries = cashEntries,
                    txs = txs,
                    onReconcile = { cents ->
                        scope.launch {
                            val r = repo.reconcileCash(cents, s.account)
                            if (s.account == CARTERA) {
                                cashPrefs.edit().putLong(CashReminders.KEY_LAST, System.currentTimeMillis()).apply()
                            }
                            val msg = when {
                                r.firstTime -> "Listo: empezamos con ${cents.asMoney()}"
                                r.spentCents > 0 -> "Faltan ${r.spentCents.asMoney()}: quedó como gasto sin detallar."
                                r.spentCents < 0 -> "Sobran ${(-r.spentCents).asMoney()}: quedó como dinero no anotado."
                                else -> "Cuadra perfecto"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                        close()
                    },
                    onIncome = { cents, note ->
                        scope.launch { repo.addCashIncome(s.account, cents, note) }
                        Toast.makeText(context, "Guardado en ${accountTitle(s.account)}: ${cents.asMoney()}", Toast.LENGTH_SHORT).show()
                    },
                    onTransfer = { cents ->
                        // Desde cualquiera de los dos paneles, el traspaso es de Casa a la Cartera.
                        scope.launch { repo.transferCash(CASA, CARTERA, cents) }
                        Toast.makeText(context, "Pasaste ${cents.asMoney()} de Casa a la Cartera", Toast.LENGTH_SHORT).show()
                    },
                    onDeleteEntry = { e -> scope.launch { repo.deleteCashEntry(e) } },
                    onTx = { tx -> sheet = SheetState.EditTx(tx) },
                )

                is SheetState.EnvelopeDetail -> {
                    val e = envelopes.firstOrNull { it.id == s.envelope.id } ?: s.envelope
                    EnvelopeSheet(
                        e = e,
                        status = envelopeStatus(e, cashEntries, charges),
                        entries = cashEntries,
                        txs = txs,
                        onContribute = { cents ->
                            scope.launch { repo.contribute(e, cents) }
                            Toast.makeText(context, "Aportaste ${cents.asMoney()} a ${e.name}", Toast.LENGTH_SHORT).show()
                        },
                        onEdit = { sheet = SheetState.EditEnvelope(e) },
                        onDeleteEntry = { entry -> scope.launch { repo.deleteCashEntry(entry) } },
                        onTx = { tx -> sheet = SheetState.EditTx(tx) },
                    )
                }

                is SheetState.EditEnvelope -> EnvelopeEditor(
                    initial = s.envelope,
                    onSave = { e -> scope.launch { repo.saveEnvelope(e) }; close() },
                    onDelete = s.envelope?.let { e -> { scope.launch { repo.deleteEnvelope(e) }; close() } },
                )

                SheetState.Budgets -> BudgetEditor(budgets) { values ->
                    scope.launch { repo.saveBudgets(values) }
                    close()
                }
            }
        }
    }
}

// ---------- Apartado: Resumen ----------

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.resumen(
    txs: List<Transaction>,
    charges: List<Transaction>,
    pay: PayContext,
    budgets: Map<String, Long>,
    onEditBudgets: () -> Unit,
    cashCard: @Composable () -> Unit,
    listenerEnabled: Boolean,
    pager: PagerState,
    onEnableClick: () -> Unit,
    onMonthClick: (Int) -> Unit,
    onTx: (Transaction) -> Unit,
    onSeeAll: () -> Unit,
) {
    if (!listenerEnabled) item(key = "permission") { PermissionCard(onEnableClick) }

    item(key = "month-pager") {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.padding(vertical = 8.dp),
        ) { page ->
            val offset = page - MONTHS_BACK
            val month = charges.inMonth(offset)
            HeroCard(
                monthOffset = offset,
                total = month.sumOf { it.amountCents },
                count = month.size,
                prevTotal = charges.inMonth(offset - 1).sumOf { it.amountCents },
                onClick = { onMonthClick(offset) },
            )
        }
        Text(
            "Toca para ver gastos por día · desliza para cambiar de mes",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )
    }

    item(key = "cash") { cashCard() }

    item(key = "budgets") {
        BudgetsCard(charges.inMonth(pager.currentPage - MONTHS_BACK), budgets, onEditBudgets)
    }

    item(key = "installments") {
        val now = System.currentTimeMillis()
        val pending = txs.filter { it.installments == 0 }
        val active = txs.filter { it.months > 1 && monthIndex(it.timestamp) + it.months > monthIndex(now) }
        if (pending.isNotEmpty() || active.isNotEmpty()) InstallmentsCard(pending, active, onTx)
    }

    item(key = "breakdown") {
        val offset = pager.currentPage - MONTHS_BACK
        val month = charges.inMonth(offset)
        val total = month.sumOf { it.amountCents }
        val breakdown = month
            .groupBy { categoryOf(it.category) ?: UNCATEGORIZED }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
        BreakdownCard(monthName(offset, withYear = false), breakdown, total)
    }

    item(key = "subscriptions") {
        val subs = remember(txs) { detectSubscriptions(txs) }
        if (subs.isNotEmpty()) SubscriptionsCard(subs)
    }

    item(key = "recent-title") {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Recientes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (txs.isNotEmpty()) TextButton(onClick = onSeeAll) {
                Text("Ver todos", color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
    if (txs.isEmpty()) item(key = "empty") { EmptyState() }
    items(txs.take(4), key = { "recent-${it.id}" }) { tx -> TransactionRow(tx, pay) { onTx(tx) } }
}

// ---------- Apartado: Movimientos ----------

private fun LazyListScope.movimientos(
    txs: List<Transaction>,
    pay: PayContext,
    query: String,
    onQuery: (String) -> Unit,
    categoryFilter: String?,
    onCategoryFilter: (String?) -> Unit,
    allTags: List<String>,
    tagFilter: String?,
    onTagFilter: (String?) -> Unit,
    onTx: (Transaction) -> Unit,
) {
    val q = query.trim()
    val filtered = txs.filter { t ->
        val catName = categoryOf(t.category)?.name ?: UNCATEGORIZED.name
        (categoryFilter == null || catName == categoryFilter) &&
            (tagFilter == null || t.tagList.any { it.equals(tagFilter, ignoreCase = true) }) &&
            (q.isEmpty() || (listOf(t.title, t.merchantLabel, t.merchant, t.note.orEmpty(), catName) + t.tagList)
                .any { it.contains(q, ignoreCase = true) })
    }

    item(key = "search") {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Buscar comercio, nota o etiqueta") },
            leadingIcon = { Icon(LineIcons.Search, null, modifier = Modifier.size(20.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { onQuery("") }) { Icon(LineIcons.Close, "Borrar", Modifier.size(18.dp)) } }
            } else null,
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        )
    }
    item(key = "filters") {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoiceChip("Todas", categoryFilter == null) { onCategoryFilter(null) }
            (CATEGORIES + UNCATEGORIZED).forEach { cat ->
                ChoiceChip(cat.name, categoryFilter == cat.name) {
                    onCategoryFilter(if (categoryFilter == cat.name) null else cat.name)
                }
            }
        }
    }
    if (allTags.isNotEmpty()) {
        item(key = "tag-filters") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allTags.forEach { t ->
                    val selected = tagFilter.equals(t, ignoreCase = true)
                    ChoiceChip("# $t", selected) { onTagFilter(if (selected) null else t) }
                }
            }
        }
    }
    if (q.isNotEmpty() || categoryFilter != null || tagFilter != null) {
        item(key = "filter-summary") {
            Text(
                "${filtered.size} resultados · ${filtered.sumOf { it.amountCents }.asMoney()}",
                style = MaterialTheme.typography.labelMedium.merge(Tnum),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
    }

    if (txs.isEmpty()) item(key = "empty") { EmptyState() }
    filtered.groupBy { dayLabel(it.timestamp) }.forEach { (day, list) ->
        item(key = "day-$day") { DayHeader(day, list.sumOf { it.amountCents }) }
        items(list, key = { it.id }) { tx -> TransactionRow(tx, pay) { onTx(tx) } }
    }
}

// ---------- Apartado: Tarjetas ----------

private fun LazyListScope.tarjetas(
    cashCards: @Composable () -> Unit,
    envelopes: List<Envelope>,
    envelopeRow: @Composable (Envelope) -> Unit,
    fillWeek: @Composable () -> Unit,
    onNewEnvelope: () -> Unit,
    cards: List<BankCard>,
    spentFor: (BankCard) -> Long,
    onCard: (BankCard) -> Unit,
    onAdd: () -> Unit,
) {
    item(key = "cash-title") { SectionTitle("Efectivo") }
    item(key = "cash") { Column { cashCards() } }

    item(key = "env-title") { SectionTitle("Apartados") }
    if (envelopes.isEmpty()) {
        item(key = "env-hint") {
            Text(
                "Crea apartados para lo que pagan entre los dos (súper, servicios, salidas…). " +
                    "Pones la meta y tu porcentaje, y te digo cuánto te toca cada semana.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
    }
    items(envelopes, key = { "env-${it.id}" }) { e -> envelopeRow(e) }
    if (envelopes.isNotEmpty()) item(key = "fill-week") { fillWeek() }
    item(key = "new-env") { AddRow("Nuevo apartado", onNewEnvelope) }

    item(key = "cards-title") { SectionTitle("Tarjetas") }
    items(cards.filter { it.mergedInto == null }, key = { it.last4 }) { card ->
        CardTile(
            card = card,
            numbers = cardNumbers(card, cards),
            spent = spentFor(card),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        ) { onCard(card) }
    }
    item(key = "add-card") { AddRow("Agregar tarjeta", onAdd) }
    item(key = "cards-hint") {
        Text(
            "Las tarjetas nuevas se registran solas cuando llega una compra. Toca una para renombrarla, " +
                "agregarle dinero o unirle otros números que sean la misma tarjeta.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}

// ---------- Piezas ----------

@Composable
private fun Header(
    subtitle: String,
    title: String,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(title, style = MaterialTheme.typography.headlineMedium)
        }
        RoundIconButton(LineIcons.Plus, "Agregar", onAdd)
        Spacer(Modifier.width(10.dp))
        RoundIconButton(
            if (isDark) LineIcons.Sun else LineIcons.Moon,
            if (isDark) "Tema claro" else "Tema oscuro",
            onToggleTheme,
        )
        Spacer(Modifier.width(10.dp))
        RoundIconButton(LineIcons.Sliders, "Respaldo y datos", onSettings)
    }
}

@Composable
private fun PermissionCard(onEnableClick: () -> Unit) {
    CardBox {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            IconBubble(LineIcons.Bell, 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Activa la lectura automática", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Permite que Gastos lea tus notificaciones para registrar tus compras de Nu solas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onEnableClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text("Dar acceso") }
            }
        }
    }
}

@Composable
private fun HeroCard(monthOffset: Int, total: Long, count: Int, prevTotal: Long, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(accent)
            .clickable(onClick = onClick)
            .drawBehind {
                // Círculos decorativos en la esquina.
                drawCircle(onAccent.copy(alpha = 0.06f), radius = size.height * 0.9f,
                    center = Offset(size.width * 1.02f, -size.height * 0.15f))
                drawCircle(onAccent.copy(alpha = 0.05f), radius = size.height * 0.5f,
                    center = Offset(size.width * 0.92f, size.height * 1.05f))
            }
            .padding(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Gastado en ${monthName(monthOffset, withYear = true)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = onAccent.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                )
                Icon(LineIcons.BarChart, contentDescription = "Ver por día",
                    tint = onAccent.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            }
            Text(
                total.asMoney(),
                style = MaterialTheme.typography.displaySmall.merge(Tnum),
                color = onAccent,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    text = if (count == 1) "1 compra" else "$count compras",
                    bg = onAccent.copy(alpha = 0.10f), fg = onAccent,
                )
                if (prevTotal > 0) {
                    val pct = ((total - prevTotal) * 100 / prevTotal).toInt()
                    val arrow = if (pct >= 0) "▲" else "▼"
                    Pill(
                        text = "$arrow ${abs(pct)}% vs ${monthName(monthOffset - 1, withYear = false).lowercase(MX)}",
                        bg = onAccent.copy(alpha = 0.10f), fg = onAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun CardTile(card: BankCard, numbers: List<String>, spent: Long, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(LineIcons.CreditCard, 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                card.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                numbers.joinToString(" · ") { "•• $it" },
                style = MaterialTheme.typography.labelLarge.merge(Tnum),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(20.dp))
        if (card.addedCents > 0) {
            val available = card.addedCents - spent
            Text(
                "Disponible",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                available.asMoney(),
                style = MaterialTheme.typography.headlineMedium.merge(Tnum),
                color = if (available < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            ProgressBar(
                spent.toFloat() / card.addedCents,
                if (available < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Gastado ${spent.asMoney()} de ${card.addedCents.asMoney()}",
                style = MaterialTheme.typography.labelSmall.merge(Tnum),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "Gastado este mes",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(spent.asMoney(), style = MaterialTheme.typography.headlineMedium.merge(Tnum))
            Spacer(Modifier.height(6.dp))
            Text(
                "Toca para agregarle dinero",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun AddRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(LineIcons.Plus, 40.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun BreakdownCard(monthLabel: String, breakdown: List<Pair<Category, Long>>, total: Long) {
    CardBox(Modifier.animateContentSize()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Por categoría", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    monthLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (breakdown.isEmpty()) {
                Text(
                    "Sin gastos este mes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            // Barra apilada con todas las categorías.
            Row(
                Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                breakdown.filter { it.second > 0 }.forEach { (cat, cents) ->
                    Box(Modifier.weight(cents.toFloat()).fillMaxHeight().background(cat.color))
                }
            }

            breakdown.forEach { (cat, cents) ->
                val frac = if (total > 0) cents.toFloat() / total else 0f
                val anim by animateFloatAsState(frac, tween(700), label = "bar")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(cat.icon, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(cat.name, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(cents.asMoney(), style = MaterialTheme.typography.bodyMedium.merge(Tnum),
                                fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressBar(anim, cat.color, Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${(frac * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.merge(Tnum),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(day: String, cents: Long) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            day.uppercase(MX),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            cents.asMoney(),
            style = MaterialTheme.typography.labelMedium.merge(Tnum),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransactionRow(tx: Transaction, pay: PayContext, onClick: () -> Unit) {
    val cat = categoryOf(tx.category)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cat != null) IconBubble(cat.icon, 46.dp) else InitialsBubble(initials(tx.title), 46.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tx.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    timeLabel(tx.timestamp),
                    style = MaterialTheme.typography.bodySmall.merge(Tnum),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                // Si hay descripción, el comercio pasa a la segunda línea.
                val detail = listOfNotNull(
                    cat?.name,
                    tx.merchantLabel.takeIf { tx.title != it },
                    tx.note,
                ).joinToString(" · ")
                if (cat == null) {
                    Pill(
                        "Categorizar",
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        fg = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (detail.isNotEmpty()) Spacer(Modifier.width(6.dp))
                }
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (tx.tagList.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tx.tagList.take(3).forEach { t -> TagPill(t) }
                    if (tx.tagList.size > 3) TagPill("+${tx.tagList.size - 3}")
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "−" + tx.amountCents.asMoney(),
                style = MaterialTheme.typography.bodyLarge.merge(Tnum),
                fontWeight = FontWeight.Bold,
            )
            when {
                tx.months > 1 -> Text(
                    "${tx.months} meses · ${(tx.amountCents / tx.months).asCompactMoney()}/mes",
                    style = MaterialTheme.typography.labelSmall.merge(Tnum),
                    color = MaterialTheme.colorScheme.secondary,
                )
                tx.installments == 0 -> Text(
                    "A meses · definir",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            val cardLabel = pay.label(tx)
            cardLabel?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall.merge(Tnum),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TagPill(text: String) {
    Text(
        if (text.startsWith("+")) text else "# $text",
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        maxLines = 1,
    )
}

/** Compras a meses activas y las que Nu marcó "a meses" pero falta decir a cuántos. */
@Composable
private fun InstallmentsCard(pending: List<Transaction>, active: List<Transaction>, onTx: (Transaction) -> Unit) {
    val now = System.currentTimeMillis()
    CardBox {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pagos a meses", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (active.isNotEmpty()) Text(
                    "${active.sumOf { it.amountCents / it.months }.asMoney()} / mes",
                    style = MaterialTheme.typography.labelLarge.merge(Tnum),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            pending.forEach { tx ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onTx(tx) }
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(tx.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${tx.amountCents.asMoney()} · toca para elegir a cuántos meses",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Icon(LineIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp))
                }
            }
            active.forEach { tx ->
                val paid = (monthIndex(now) - monthIndex(tx.timestamp) + 1).coerceIn(1, tx.months)
                val endLabel = java.text.SimpleDateFormat("MMM yyyy", MX)
                    .format(java.util.Date(addMonths(tx.timestamp, tx.months - 1)))
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onTx(tx) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBubble(categoryOf(tx.category)?.icon ?: LineIcons.CreditCard, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tx.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ProgressBar(paid.toFloat() / tx.months, MaterialTheme.colorScheme.secondary)
                        Text(
                            "Pago $paid de ${tx.months} · termina en $endLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        (tx.amountCents / tx.months).asMoney(),
                        style = MaterialTheme.typography.bodyMedium.merge(Tnum),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBubble(LineIcons.Receipt, 72.dp)
        Text("Todo tranquilo por aquí", style = MaterialTheme.typography.titleMedium)
        Text(
            "Cuando pagues con tu tarjeta Nu, la compra aparecerá aquí sola. También puedes agregar una con ＋.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
