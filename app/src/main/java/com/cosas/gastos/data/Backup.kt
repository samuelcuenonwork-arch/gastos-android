package com.cosas.gastos.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Exporta, respalda y restaura todos los datos de la app. */
class BackupService(private val db: AppDatabase) {

    data class Summary(val transactions: Int, val cards: Int)

    // ---------- Excel (CSV) ----------

    suspend fun exportCsv(out: OutputStream) = withContext(Dispatchers.IO) {
        val txs = db.transactions().getAll().sortedByDescending { it.timestamp }
        val cards = db.cards().getAll().associateBy { it.last4 }
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        out.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("﻿") // BOM: Excel reconoce los acentos
            w.write("Fecha,Comercio,Nombre,Descripción,Monto,Meses,Mensualidad,Categoría,Etiquetas,Tarjeta,Nota,Origen\r\n")
            txs.forEach { t ->
                val main = t.cardLast4?.let { l -> cards[l]?.let { c -> c.mergedInto?.let { cards[it] } ?: c } }
                val card = t.cardLast4?.let { l -> listOfNotNull(main?.name, "•• $l").joinToString(" ") }
                val row = listOf(
                    date.format(Date(t.timestamp)),
                    t.merchant,
                    t.displayName ?: "",
                    t.description ?: "",
                    String.format(Locale.US, "%.2f", t.amountCents / 100.0),
                    when (t.installments) { 0 -> "Sin definir"; 1 -> ""; else -> t.installments.toString() },
                    if (t.months > 1) String.format(Locale.US, "%.2f", t.amountCents / 100.0 / t.months) else "",
                    t.category?.dropWhile { !it.isLetter() }?.trim() ?: "",
                    t.tags?.replace("|", ", ") ?: "",
                    card ?: "",
                    t.note ?: "",
                    t.source,
                )
                w.write(row.joinToString(",") { csv(it) })
                w.write("\r\n")
            }
        }
    }

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else value

    // ---------- Respaldo completo (JSON) ----------

    suspend fun exportJson(out: OutputStream): Summary = withContext(Dispatchers.IO) {
        val txs = db.transactions().getAll()
        val cards = db.cards().getAll()
        val root = JSONObject().apply {
            put("app", "gastos")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("transactions", JSONArray().apply {
                txs.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("merchant", t.merchant)
                        put("amountCents", t.amountCents)
                        put("cardLast4", t.cardLast4 ?: JSONObject.NULL)
                        put("timestamp", t.timestamp)
                        put("source", t.source)
                        put("rawText", t.rawText)
                        put("category", t.category ?: JSONObject.NULL)
                        put("dedupKey", t.dedupKey)
                        put("displayName", t.displayName ?: JSONObject.NULL)
                        put("note", t.note ?: JSONObject.NULL)
                        put("description", t.description ?: JSONObject.NULL)
                        put("tags", t.tags ?: JSONObject.NULL)
                        put("installments", t.installments)
                    })
                }
            })
            put("rules", JSONArray().apply {
                db.rules().getAll().forEach { r ->
                    put(JSONObject().put("merchant", r.merchant).put("category", r.category))
                }
            })
            put("aliases", JSONArray().apply {
                db.aliases().getAll().forEach { a ->
                    put(JSONObject().put("merchantKey", a.merchantKey).put("alias", a.alias))
                }
            })
            put("cash", JSONArray().apply {
                db.cash().getAll().forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("amountCents", c.amountCents)
                        put("timestamp", c.timestamp)
                        put("kind", c.kind)
                        put("note", c.note ?: JSONObject.NULL)
                        put("account", c.account)
                        put("envelopeId", c.envelopeId ?: JSONObject.NULL)
                    })
                }
            })
            put("envelopes", JSONArray().apply {
                db.envelopes().getAll().forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("amountCents", e.amountCents)
                        put("periodMonths", e.periodMonths)
                        put("myPercent", e.myPercent)
                        put("createdAt", e.createdAt)
                    })
                }
            })
            put("budgets", JSONArray().apply {
                db.budgets().getAll().forEach { b ->
                    put(JSONObject().put("category", b.category).put("monthlyCents", b.monthlyCents))
                }
            })
            put("cards", JSONArray().apply {
                cards.forEach { c ->
                    put(JSONObject().apply {
                        put("last4", c.last4)
                        put("name", c.name)
                        put("addedCents", c.addedCents)
                        put("sinceTs", c.sinceTs ?: JSONObject.NULL)
                        put("createdAt", c.createdAt)
                        put("mergedInto", c.mergedInto ?: JSONObject.NULL)
                    })
                }
            })
        }
        out.bufferedWriter(Charsets.UTF_8).use { it.write(root.toString(2)) }
        Summary(txs.size, cards.size)
    }

    /** Reemplaza todos los datos por los del respaldo. Lanza excepción si el archivo no es válido. */
    suspend fun restoreJson(input: InputStream): Summary = withContext(Dispatchers.IO) {
        val root = JSONObject(input.bufferedReader(Charsets.UTF_8).use { it.readText() })
        require(root.optString("app") == "gastos") { "El archivo no es un respaldo de Gastos" }

        val txs = root.getJSONArray("transactions").objects().map { o ->
            Transaction(
                id = o.getLong("id"),
                merchant = o.getString("merchant"),
                amountCents = o.getLong("amountCents"),
                cardLast4 = o.str("cardLast4"),
                timestamp = o.getLong("timestamp"),
                source = o.getString("source"),
                rawText = o.optString("rawText"),
                category = o.str("category"),
                dedupKey = o.getString("dedupKey"),
                displayName = o.str("displayName"),
                note = o.str("note"),
                description = o.str("description"),
                tags = o.str("tags"),
                installments = o.optInt("installments", 1),
            )
        }
        val rules = root.optJSONArray("rules")?.objects()?.map {
            MerchantRule(it.getString("merchant"), it.getString("category"))
        }.orEmpty()
        val aliases = root.optJSONArray("aliases")?.objects()?.map {
            MerchantAlias(it.getString("merchantKey"), it.getString("alias"))
        }.orEmpty()
        val cash = root.optJSONArray("cash")?.objects()?.map {
            CashEntry(
                id = it.getLong("id"),
                amountCents = it.getLong("amountCents"),
                timestamp = it.getLong("timestamp"),
                kind = it.getString("kind"),
                note = it.str("note"),
                account = it.optString("account", CARTERA),
                envelopeId = if (!it.has("envelopeId") || it.isNull("envelopeId")) null else it.getLong("envelopeId"),
            )
        }.orEmpty()
        val envelopes = root.optJSONArray("envelopes")?.objects()?.map {
            Envelope(
                it.getLong("id"), it.getString("name"), it.getLong("amountCents"),
                it.getInt("periodMonths"), it.getInt("myPercent"), it.getLong("createdAt"),
            )
        }.orEmpty()
        val budgets = root.optJSONArray("budgets")?.objects()?.map {
            Budget(it.getString("category"), it.getLong("monthlyCents"))
        }.orEmpty()
        val cards = root.optJSONArray("cards")?.objects()?.map {
            BankCard(
                last4 = it.getString("last4"),
                name = it.getString("name"),
                addedCents = it.getLong("addedCents"),
                sinceTs = if (it.isNull("sinceTs")) null else it.getLong("sinceTs"),
                createdAt = it.getLong("createdAt"),
                mergedInto = if (it.has("mergedInto")) it.str("mergedInto") else null,
            )
        }.orEmpty()

        db.withTransaction {
            db.transactions().deleteAll()
            db.rules().deleteAll()
            db.aliases().deleteAll()
            db.cards().deleteAll()
            db.budgets().deleteAll()
            db.cash().deleteAll()
            db.envelopes().deleteAll()
            db.transactions().insertAll(txs)
            db.cash().insertAll(cash)
            db.envelopes().insertAll(envelopes)
            db.budgets().insertAll(budgets)
            db.rules().insertAll(rules)
            db.aliases().insertAll(aliases)
            db.cards().insertAll(cards)
        }
        Summary(txs.size, cards.size)
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)

    // ---------- Respaldo automático en carpeta ----------

    /** Escribe el respaldo del día en la carpeta elegida y deja solo los últimos [KEEP]. */
    suspend fun writeToFolder(context: Context, treeUri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val dirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)

        val existing = mutableListOf<Pair<String, String>>() // id, nombre
        resolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c -> while (c.moveToNext()) existing += c.getString(0) to c.getString(1) }

        val name = "$PREFIX${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json"
        val target = existing.firstOrNull { it.second == name }
            ?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it.first) }
            ?: DocumentsContract.createDocument(resolver, dirUri, "application/json", name)
            ?: error("No se pudo crear el archivo de respaldo")
        requireNotNull(resolver.openOutputStream(target, "wt")).use { exportJson(it) }

        existing
            .filter { it.second.startsWith(PREFIX) && it.second != name }
            .sortedByDescending { it.second }
            .drop(KEEP - 1)
            .forEach { old ->
                runCatching {
                    DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, old.first))
                }
            }
        name
    }

    companion object {
        const val PREFIX = "gastos-respaldo-"
        const val KEEP = 7
    }
}

/** Preferencias y programación del respaldo automático diario. */
object AutoBackup {
    const val PREFS = "ajustes"
    const val KEY_FOLDER = "respaldo_carpeta"
    const val KEY_LAST = "respaldo_ultimo"
    private const val WORK_NAME = "respaldo-automatico"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(AutoBackup.PREFS, Context.MODE_PRIVATE)
        val folder = prefs.getString(AutoBackup.KEY_FOLDER, null) ?: return Result.success()
        return runCatching {
            BackupService(AppDatabase.get(applicationContext)).writeToFolder(applicationContext, Uri.parse(folder))
            prefs.edit().putLong(AutoBackup.KEY_LAST, System.currentTimeMillis()).apply()
        }.fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}
