package com.cosas.gastos.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.cosas.gastos.data.AppDatabase
import com.cosas.gastos.data.GastosRepository
import com.cosas.gastos.parser.NuParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BankNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repo by lazy { GastosRepository(AppDatabase.get(this)) }

    override fun onListenerConnected() {
        // Al conectar, revisa las notificaciones que ya están en la barra (no perder compras previas).
        runCatching { activeNotifications }.getOrNull()?.forEach { handle(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    private fun handle(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        // El "resumen" de un grupo repite el texto de otra notificación: lo ignoramos.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: return

        val purchase = NuParser.parse(title, text) ?: return

        scope.launch {
            val saved = repo.record(
                purchase = purchase,
                source = sbn.packageName,
                rawText = text,
                timestamp = sbn.postTime,
                dedupKey = "${sbn.packageName}|${sbn.postTime}|$text",
            )
            // Solo compras nuevas (no las repetidas al reconectar) pueden disparar avisos.
            if (saved != null) BudgetAlerts.afterPurchase(applicationContext, AppDatabase.get(applicationContext), saved)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
