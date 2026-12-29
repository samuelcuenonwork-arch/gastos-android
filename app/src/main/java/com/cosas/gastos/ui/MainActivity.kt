package com.cosas.gastos.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import com.cosas.gastos.data.AppDatabase
import com.cosas.gastos.data.BackupService
import com.cosas.gastos.service.CashReminders
import com.cosas.gastos.data.GastosRepository
import com.cosas.gastos.ui.theme.GastosTheme
import com.cosas.gastos.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    private var listenerEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.get(this)
        val repo = GastosRepository(db)
        val backup = BackupService(db)
        val prefs = getSharedPreferences("ajustes", MODE_PRIVATE)

        // Recordatorios de cuadre de efectivo (8:30 y 21:30 por defecto).
        CashReminders.schedule(this)

        // Los avisos (cada $1,000 y presupuestos) necesitan permiso de notificaciones en Android 13+.
        // Se pide una sola vez; después se puede activar desde Ajustes del sistema.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("permiso_notif_pedido", false)
        ) {
            prefs.edit().putBoolean("permiso_notif_pedido", true).apply()
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            var mode by remember {
                mutableStateOf(
                    runCatching { ThemeMode.valueOf(prefs.getString("tema", null) ?: "") }
                        .getOrDefault(ThemeMode.SYSTEM)
                )
            }
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Barras del sistema transparentes, con íconos claros u oscuros según el tema.
            DisposableEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val status = if (dark) SystemBarStyle.dark(transparent)
                else SystemBarStyle.light(transparent, transparent)
                // La barra de apartados ya pinta su fondo debajo de los botones de navegación.
                enableEdgeToEdge(statusBarStyle = status, navigationBarStyle = status)
                onDispose {}
            }

            GastosTheme(dark = dark) {
                GastosScreen(
                    repo = repo,
                    backup = backup,
                    listenerEnabled = listenerEnabled,
                    isDark = dark,
                    onToggleTheme = {
                        mode = if (dark) ThemeMode.LIGHT else ThemeMode.DARK
                        prefs.edit().putString("tema", mode.name).apply()
                    },
                    onEnableClick = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Se revisa cada vez que vuelves a la app (por si acabas de dar el permiso).
        listenerEnabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }
}
