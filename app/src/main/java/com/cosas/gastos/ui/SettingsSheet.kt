package com.cosas.gastos.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.core.content.ContextCompat
import com.cosas.gastos.service.BudgetAlerts
import com.cosas.gastos.service.CashReminders
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cosas.gastos.data.AutoBackup
import com.cosas.gastos.data.BackupService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Panel "Respaldo y datos": exportar a Excel, respaldo completo, restaurar y respaldo automático. */
@Composable
fun SettingsSheet(backup: BackupService, txCount: Int) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(AutoBackup.PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var folder by remember { mutableStateOf(prefs.getString(AutoBackup.KEY_FOLDER, null)) }
    var lastAuto by remember { mutableLongStateOf(prefs.getLong(AutoBackup.KEY_LAST, 0L)) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var step by remember { mutableLongStateOf(BudgetAlerts.stepCents(context)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var remindersOn by remember { mutableStateOf(CashReminders.enabled(context)) }
    var reminderTimes by remember { mutableStateOf(CashReminders.times(context)) }
    fun askIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    fun backupNow(uri: Uri) {
        busy = true
        scope.launch {
            runCatching { backup.writeToFolder(context, uri) }
                .onSuccess {
                    val now = System.currentTimeMillis()
                    prefs.edit().putLong(AutoBackup.KEY_LAST, now).apply()
                    lastAuto = now
                    toast("Respaldo guardado: $it")
                }
                .onFailure { toast("No se pudo respaldar: ${it.message}") }
            busy = false
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { backup.exportCsv(it) } }
                .onSuccess { toast("Exportado. Ábrelo con Excel o Google Sheets.") }
                .onFailure { toast("No se pudo exportar: ${it.message}") }
        }
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { backup.exportJson(it) } }
                .onSuccess { toast("Respaldo creado con ${it.transactions} movimientos y ${it.cards} tarjetas.") }
                .onFailure { toast("No se pudo crear el respaldo: ${it.message}") }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().putString(AutoBackup.KEY_FOLDER, uri.toString()).apply()
        folder = uri.toString()
        AutoBackup.schedule(context)
        backupNow(uri) // primer respaldo inmediato para confirmar que funciona
    }

    SheetColumn {
        SheetHeader(LineIcons.Database, "Respaldo y datos", "$txCount movimientos guardados en este celular")

        SettingRow(LineIcons.Sheet, "Exportar a Excel", "Archivo CSV con todos tus movimientos") {
            csvLauncher.launch("gastos-$today.csv")
        }
        SettingRow(
            LineIcons.Download, "Crear respaldo completo",
            "Movimientos, tarjetas, categorías y nombres. Puedes guardarlo en Google Drive.",
        ) { jsonLauncher.launch("${BackupService.PREFIX}$today.json") }
        SettingRow(LineIcons.Upload, "Restaurar respaldo", "Reemplaza los datos actuales por los de un archivo") {
            restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
        }

        FieldLabel("Recordatorios para cuadrar efectivo")
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (remindersOn) "Te pregunto cuánto efectivo traes a estas horas. Respondes desde la notificación."
                    else "Recordatorios apagados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChoiceChip(if (remindersOn) "Activados" else "Apagados", remindersOn) {
                        remindersOn = !remindersOn
                        CashReminders.save(context, reminderTimes, remindersOn)
                        askIfNeeded()
                    }
                    reminderTimes.forEach { t ->
                        ChoiceChip("%02d:%02d  ×".format(t.first, t.second), selected = false) {
                            reminderTimes = reminderTimes - t
                            CashReminders.save(context, reminderTimes, remindersOn)
                        }
                    }
                    if (reminderTimes.size < CashReminders.MAX_TIMES) {
                        ChoiceChip("+ Agregar hora", selected = false) {
                            TimePickerDialog(context, { _, h, m ->
                                reminderTimes = (reminderTimes + (h to m)).distinct()
                                    .sortedBy { it.first * 60 + it.second }
                                CashReminders.save(context, reminderTimes, remindersOn)
                                askIfNeeded()
                            }, 21, 30, true).show()
                        }
                    }
                }
                Text(
                    "Recomendado: 2 al día. En la mañana para saber con cuánto sales y en la noche para cerrar el día. Toca una hora para quitarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        FieldLabel("Avisos de gasto")
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (step > 0) "Te aviso cada vez que tu gasto del mes pase otros ${step.asCompactMoney()}."
                    else "Avisos desactivados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0L, 50_000L, 100_000L, 200_000L, 500_000L).forEach { s ->
                        ChoiceChip(if (s == 0L) "Apagado" else "Cada ${s.asCompactMoney()}", step == s) {
                            step = s
                            prefs.edit().putLong(BudgetAlerts.KEY_STEP, s).apply()
                            if (s > 0 && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                                PackageManager.PERMISSION_GRANTED
                            ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }
        }

        FieldLabel("Respaldo automático")
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val current = folder
                if (current == null) {
                    Text(
                        "Guarda una copia cada día en una carpeta de tu celular (por ejemplo Documentos/Gastos). " +
                            "Se conservan las últimas ${BackupService.KEEP}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton("Elegir carpeta y activar", enabled = !busy) { folderLauncher.launch(null) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(LineIcons.Folder, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Activo · diario", style = MaterialTheme.typography.titleSmall)
                            Text(
                                folderLabel(Uri.parse(current)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        if (lastAuto > 0) "Último respaldo: ${fullDate(lastAuto)}" else "Último respaldo: pendiente",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        TextButton(onClick = { backupNow(Uri.parse(current)) }, enabled = !busy) {
                            Text("Respaldar ahora", color = MaterialTheme.colorScheme.secondary)
                        }
                        TextButton(onClick = {
                            AutoBackup.cancel(context)
                            prefs.edit().remove(AutoBackup.KEY_FOLDER).apply()
                            folder = null
                        }) { Text("Desactivar", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("¿Restaurar respaldo?") },
            text = { Text("Se borrarán tus $txCount movimientos actuales y se reemplazarán por los del archivo. Esto no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        runCatching { context.contentResolver.openInputStream(uri)!!.use { backup.restoreJson(it) } }
                            .onSuccess { toast("Restaurado: ${it.transactions} movimientos y ${it.cards} tarjetas.") }
                            .onFailure { toast("No se pudo restaurar: ${it.message}") }
                    }
                }) { Text("Restaurar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(LineIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** "primary:Documents/Gastos" → "Documents/Gastos". */
private fun folderLabel(uri: Uri): String =
    runCatching { DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifBlank { "Almacenamiento interno" } }
        .getOrDefault("Carpeta elegida")
