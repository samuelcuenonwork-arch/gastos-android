package com.cosas.gastos.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.service.BudgetAlerts

private val Warning = Color(0xFFF5A524)

private data class BudgetLine(val key: String, val label: String, val icon: ImageVector)

private val BUDGET_LINES: List<BudgetLine> =
    listOf(BudgetLine(BudgetAlerts.TOTAL, "Total del mes", LineIcons.Wallet)) +
        CATEGORIES.map { BudgetLine(it.name, it.name, it.icon) }

/** Tarjeta del Resumen: avance de cada presupuesto en el mes elegido. */
@Composable
fun BudgetsCard(monthTxs: List<Transaction>, budgets: Map<String, Long>, onEdit: () -> Unit) {
    CardBox {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Presupuestos", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onEdit) {
                    Text(if (budgets.isEmpty()) "Definir" else "Editar", color = MaterialTheme.colorScheme.secondary)
                }
            }
            if (budgets.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onEdit),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBubble(LineIcons.Gauge, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Define cuánto quieres gastar al mes y te aviso cuando llegues al 80% y al 100%.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            BUDGET_LINES.filter { budgets.containsKey(it.key) }.forEach { line ->
                val budget = budgets.getValue(line.key)
                val spent = if (line.key == BudgetAlerts.TOTAL) monthTxs.sumOf { it.amountCents }
                else monthTxs.filter { categoryOf(it.category)?.name == line.key }.sumOf { it.amountCents }
                val frac = spent.toFloat() / budget
                val color = when {
                    frac >= 1f -> MaterialTheme.colorScheme.error
                    frac >= 0.8f -> Warning
                    else -> MaterialTheme.colorScheme.secondary
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(line.icon, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(line.label, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(
                                "${spent.asCompactMoney()} / ${budget.asCompactMoney()}",
                                style = MaterialTheme.typography.bodyMedium.merge(Tnum),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        ProgressBar(frac, color)
                        Text(
                            if (spent > budget) "Te pasaste por ${(spent - budget).asMoney()}"
                            else "Te quedan ${(budget - spent).asMoney()}",
                            style = MaterialTheme.typography.labelSmall.merge(Tnum),
                            color = if (spent > budget) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Panel para definir el presupuesto mensual total y por categoría. */
@Composable
fun BudgetEditor(budgets: Map<String, Long>, onSave: (Map<String, Long?>) -> Unit) {
    val context = LocalContext.current
    val fields = remember {
        mutableStateMapOf<String, String>().apply {
            BUDGET_LINES.forEach { put(it.key, budgets[it.key]?.let(::centsToField) ?: "") }
        }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val invalid = fields.values.any { it.isNotBlank() && parseCents(it) == null }

    SheetColumn {
        SheetHeader(LineIcons.Gauge, "Presupuestos", "Cuánto quieres gastar cada mes")
        Text(
            "Deja vacío lo que no quieras limitar. Te aviso con una notificación al llegar al 80% y al 100%.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BUDGET_LINES.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(line.icon, 40.dp)
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = fields[line.key] ?: "",
                    onValueChange = { fields[line.key] = it },
                    label = { Text(line.label) },
                    prefix = { Text("$") },
                    singleLine = true,
                    isError = (fields[line.key] ?: "").let { it.isNotBlank() && parseCents(it) == null },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        PrimaryButton("Guardar presupuestos", enabled = !invalid) {
            val anyBudget = fields.values.any { it.isNotBlank() }
            if (anyBudget && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onSave(fields.mapValues { (_, v) -> if (v.isBlank()) null else parseCents(v) })
        }
    }
}
