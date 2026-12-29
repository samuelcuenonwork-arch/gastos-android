package com.cosas.gastos.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cosas.gastos.R
import com.cosas.gastos.data.AppDatabase
import com.cosas.gastos.data.Transaction
import com.cosas.gastos.data.expandInstallments
import com.cosas.gastos.ui.MainActivity
import com.cosas.gastos.ui.asCompactMoney
import com.cosas.gastos.ui.asMoney
import java.util.Calendar

/**
 * Avisos después de cada compra nueva:
 *  - cada vez que el gasto del mes cruza un múltiplo de [stepCents] (por ejemplo cada $1,000);
 *  - cuando un presupuesto llega al 80% o al 100%.
 * Las compras a meses cuentan solo su mensualidad.
 */
object BudgetAlerts {
    /** Llave del presupuesto general del mes. */
    const val TOTAL = "Total"
    const val PREFS = "ajustes"
    const val KEY_STEP = "aviso_cada"           // en centavos; 0 = desactivado
    const val DEFAULT_STEP = 100_000L           // $1,000
    private const val CHANNEL_BUDGETS = "presupuestos"
    private const val CHANNEL_MILESTONES = "hitos"
    private const val MILESTONE_ID = 1000
    private val THRESHOLDS = listOf(100, 80) // del más alto al más bajo: solo se avisa el mayor cruzado

    /** "🍔 Comida" (formato viejo) → "Comida". */
    fun normalizeCategory(stored: String?): String? = stored?.dropWhile { !it.isLetter() }?.trim()

    fun stepCents(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_STEP, DEFAULT_STEP)

    suspend fun afterPurchase(context: Context, db: AppDatabase, tx: Transaction) {
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthEnd = Calendar.getInstance().apply { timeInMillis = monthStart; add(Calendar.MONTH, 1) }.timeInMillis
        fun inMonth(t: Transaction) = t.timestamp in monthStart until monthEnd

        // Lo que esta compra suma a este mes (su mensualidad si es a meses).
        val added = listOf(tx).expandInstallments().filter(::inMonth).sumOf { it.amountCents }
        if (added <= 0) return

        val month = db.transactions().getAll().expandInstallments().filter(::inMonth)
        val total = month.sumOf { it.amountCents }

        // Cada $1,000 (o lo que hayas elegido)
        val step = stepCents(context)
        if (step > 0) {
            val before = total - added
            if (total / step > before / step) {
                val milestone = (total / step) * step
                notify(
                    context, CHANNEL_MILESTONES, "Avisos de gasto", MILESTONE_ID,
                    title = "Llevas ${milestone.asCompactMoney()} este mes",
                    text = "Gasto total del mes: ${total.asMoney()}",
                )
            }
        }

        // Presupuestos
        val budgets = db.budgets().getAll().associate { it.category to it.monthlyCents }
        if (budgets.isEmpty()) return
        val category = normalizeCategory(tx.category)
        val checks = buildList {
            budgets[TOTAL]?.let { add(Triple("Total del mes", it, total)) }
            if (category != null) budgets[category]?.let { budget ->
                val spent = month.filter { normalizeCategory(it.category) == category }.sumOf { it.amountCents }
                add(Triple(category, budget, spent))
            }
        }
        checks.forEach { (label, budget, after) ->
            val before = after - added
            val crossed = THRESHOLDS.firstOrNull { pct -> before * 100 < budget * pct && after * 100 >= budget * pct }
                ?: return@forEach
            val pct = after * 100 / budget
            notify(
                context, CHANNEL_BUDGETS, "Presupuestos", label.hashCode(),
                title = if (crossed >= 100) "Te pasaste del presupuesto: $label"
                else "$label: llevas $pct% del presupuesto",
                text = if (crossed >= 100) "${after.asMoney()} de ${budget.asMoney()} · ${(after - budget).asMoney()} de más"
                else "${after.asMoney()} de ${budget.asMoney()} · te quedan ${(budget - after).asMoney()}",
            )
        }
    }

    private fun notify(
        context: Context,
        channel: String,
        channelName: String,
        id: Int,
        title: String,
        text: String,
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_gastos)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Sin permiso de notificaciones: no hay nada que hacer.
        }
    }
}
