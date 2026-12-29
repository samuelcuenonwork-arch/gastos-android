package com.cosas.gastos.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.cosas.gastos.R
import com.cosas.gastos.data.AppDatabase
import com.cosas.gastos.data.GastosRepository
import com.cosas.gastos.data.cashBalance
import com.cosas.gastos.ui.MainActivity
import com.cosas.gastos.ui.asMoney
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.math.RoundingMode
import java.util.Calendar

/**
 * Recordatorios para cuadrar el efectivo (por defecto 8:30 y 21:30).
 * La notificación permite escribir cuánto traes sin abrir la app.
 */
object CashReminders {
    const val PREFS = "ajustes"
    const val KEY_TIMES = "recordatorios_horas"      // "08:30,21:30"
    const val KEY_ENABLED = "recordatorios_activos"
    const val KEY_LAST = "cuadre_ultimo"
    const val DEFAULT_TIMES = "08:30,21:30"
    const val MAX_TIMES = 6

    private const val CHANNEL = "cuadre"
    private const val NOTIFICATION_ID = 2000
    internal const val REPLY_KEY = "monto"
    internal const val ACTION_SHOW = "com.cosas.gastos.CUADRE_RECORDATORIO"
    internal const val ACTION_REPLY = "com.cosas.gastos.CUADRE_RESPUESTA"

    fun times(context: Context): List<Pair<Int, Int>> =
        prefs(context).getString(KEY_TIMES, DEFAULT_TIMES).orEmpty()
            .split(",").mapNotNull { parseTime(it) }.distinct().sortedBy { it.first * 60 + it.second }

    fun enabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, true)

    fun save(context: Context, times: List<Pair<Int, Int>>, enabled: Boolean) {
        prefs(context).edit()
            .putString(KEY_TIMES, times.joinToString(",") { (h, m) -> "%02d:%02d".format(h, m) })
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        schedule(context)
    }

    /** Programa la próxima alarma de cada horario (y cancela las que sobran). */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val list = if (enabled(context)) times(context) else emptyList()
        for (i in 0 until MAX_TIMES) {
            val pi = alarmIntent(context, i)
            alarms.cancel(pi)
            val (h, m) = list.getOrNull(i) ?: continue
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            // Ventana de 10 minutos: no requiere el permiso de alarmas exactas.
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next, 10 * 60 * 1000L, pi)
        }
    }

    private fun alarmIntent(context: Context, index: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, 100 + index,
            Intent(context, CashReminderReceiver::class.java).setAction(ACTION_SHOW).putExtra("index", index),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    internal fun showPrompt(context: Context, title: String, text: String) {
        val reply = RemoteInput.Builder(REPLY_KEY).setLabel("¿Cuánto traes? Ej. 850").build()
        val replyIntent = PendingIntent.getBroadcast(
            context, 200,
            Intent(context, CashReplyReceiver::class.java).setAction(ACTION_REPLY),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, // RemoteInput necesita MUTABLE
        )
        val action = NotificationCompat.Action.Builder(R.drawable.ic_stat_gastos, "Responder", replyIntent)
            .addRemoteInput(reply)
            .setAllowGeneratedReplies(false)
            .build()
        post(context, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_gastos)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .addAction(action)
            .setAutoCancel(true))
    }

    internal fun showResult(context: Context, title: String, text: String) {
        post(context, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_gastos)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setTimeoutAfter(60 * 60 * 1000L)
            .setAutoCancel(true))
    }

    private fun post(context: Context, builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Cuadre de efectivo", NotificationManager.IMPORTANCE_HIGH)
        )
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) { }
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun parseTime(s: String): Pair<Int, Int>? {
        val parts = s.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h to m else null
    }

    /** "850", "$1,200.50", "0" → centavos (acepta cero). */
    fun parseAmount(text: String): Long? =
        text.replace(",", "").replace("$", "").trim().toBigDecimalOrNull()
            ?.takeIf { it.signum() >= 0 }
            ?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()
}

/** Muestra el recordatorio y programa el del día siguiente. */
class CashReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(context)
                val expected = cashBalance(db.cash().getAll(), db.transactions().getAll())
                val morning = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12
                val title = if (morning) "¿Con cuánto efectivo sales hoy?" else "¿Cuánto efectivo traes?"
                val text = if (expected == null) "Escribe cuánto traes en la cartera para empezar a llevar tu efectivo."
                else "Deberías traer ${expected.asMoney()}. Escribe cuánto traes y registro la diferencia."
                CashReminders.showPrompt(context, title, text)
            } finally {
                CashReminders.schedule(context)
                pending.finish()
            }
        }
    }
}

/** Recibe la respuesta escrita en la notificación y cuadra la cartera. */
class CashReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(CashReminders.REPLY_KEY)?.toString()
        val cents = typed?.let { CashReminders.parseAmount(it) }
        if (cents == null) {
            CashReminders.showPrompt(context, "No entendí el monto", "Escribe solo el número, por ejemplo 850.")
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(context)
                val result = GastosRepository(db).reconcileCash(cents)
                context.getSharedPreferences(CashReminders.PREFS, Context.MODE_PRIVATE).edit()
                    .putLong(CashReminders.KEY_LAST, System.currentTimeMillis()).apply()
                result.expense?.let { BudgetAlerts.afterPurchase(context, db, it) }
                val (title, text) = when {
                    result.firstTime -> "Listo, empezamos" to "Saldo inicial: ${cents.asMoney()}. Te preguntaré en tus horarios."
                    result.spentCents > 0 -> "Gastaste ${result.spentCents.asMoney()} sin anotar" to
                        "Lo registré como \"Efectivo sin detallar\". Traes ${cents.asMoney()}. Ábrelo en la app si quieres detallarlo."
                    result.spentCents < 0 -> "Traes ${(-result.spentCents).asMoney()} de más" to
                        "Lo registré como dinero no anotado. Traes ${cents.asMoney()}."
                    else -> "Cuadra perfecto" to "Traes ${cents.asMoney()}, justo lo esperado."
                }
                CashReminders.showResult(context, title, text)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Reprograma los recordatorios después de reiniciar el celular. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) CashReminders.schedule(context)
    }
}
