package com.cosas.gastos.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<Transaction>

    /** Devuelve -1 si ya existía (mismo dedupKey). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tx: Transaction): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(txs: List<Transaction>)

    @Update
    suspend fun update(tx: Transaction)

    @Update
    suspend fun updateAll(txs: List<Transaction>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT category FROM merchant_rules WHERE merchant = :merchant")
    suspend fun categoryFor(merchant: String): String?

    @Upsert
    suspend fun upsert(rule: MerchantRule)

    @Query("SELECT * FROM merchant_rules")
    suspend fun getAll(): List<MerchantRule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<MerchantRule>)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}

@Dao
interface MerchantAliasDao {
    @Query("SELECT alias FROM merchant_aliases WHERE merchantKey = :key")
    suspend fun aliasFor(key: String): String?

    @Upsert
    suspend fun upsert(alias: MerchantAlias)

    @Query("DELETE FROM merchant_aliases WHERE merchantKey = :key")
    suspend fun delete(key: String)

    @Query("SELECT * FROM merchant_aliases")
    suspend fun getAll(): List<MerchantAlias>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(aliases: List<MerchantAlias>)

    @Query("DELETE FROM merchant_aliases")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<Budget>

    @Upsert
    suspend fun upsert(budget: Budget)

    @Query("DELETE FROM budgets WHERE category = :category")
    suspend fun delete(category: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<Budget>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface CashDao {
    @Query("SELECT * FROM cash_entries ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<CashEntry>>

    @Query("SELECT * FROM cash_entries")
    suspend fun getAll(): List<CashEntry>

    @Insert
    suspend fun insert(entry: CashEntry): Long

    @Query("DELETE FROM cash_entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM cash_entries WHERE envelopeId = :envelopeId")
    suspend fun deleteForEnvelope(envelopeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<CashEntry>)

    @Query("DELETE FROM cash_entries")
    suspend fun deleteAll()
}

@Dao
interface EnvelopeDao {
    @Query("SELECT * FROM envelopes ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<Envelope>>

    @Query("SELECT * FROM envelopes")
    suspend fun getAll(): List<Envelope>

    @Upsert
    suspend fun upsert(envelope: Envelope): Long

    @Query("DELETE FROM envelopes WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(envelopes: List<Envelope>)

    @Query("DELETE FROM envelopes")
    suspend fun deleteAll()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<BankCard>>

    @Query("SELECT * FROM cards")
    suspend fun getAll(): List<BankCard>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(card: BankCard)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(cards: List<BankCard>)

    @Upsert
    suspend fun upsert(card: BankCard)

    @Query("DELETE FROM cards WHERE last4 = :last4")
    suspend fun delete(last4: String)

    @Query("DELETE FROM cards")
    suspend fun deleteAll()
}

/** v1 → v2: nombre editable, notas y tabla de tarjetas (sin perder datos). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN displayName TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cards` (`last4` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`addedCents` INTEGER NOT NULL, `sinceTs` INTEGER, `createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`last4`))"
        )
        // Registra las tarjetas que ya aparecían en tus compras.
        db.execSQL(
            "INSERT OR IGNORE INTO cards (last4, name, addedCents, sinceTs, createdAt) " +
                "SELECT cardLast4, CASE WHEN source LIKE 'com.nu.%' THEN 'Nu' ELSE 'Tarjeta' END, 0, NULL, MIN(timestamp) " +
                "FROM transactions WHERE cardLast4 IS NOT NULL AND cardLast4 != '0000' " +
                "AND source NOT IN ('demo', 'prueba') GROUP BY cardLast4"
        )
    }
}

/** v2 → v3: nombres recordados por comercio. Toma los nombres que ya habías editado. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `merchant_aliases` (`merchantKey` TEXT NOT NULL, " +
                "`alias` TEXT NOT NULL, PRIMARY KEY(`merchantKey`))"
        )
        db.query(
            "SELECT merchant, displayName FROM transactions " +
                "WHERE displayName IS NOT NULL AND source != 'manual' ORDER BY timestamp ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val values = ContentValues().apply {
                    put("merchantKey", merchantKey(c.getString(0)))
                    put("alias", c.getString(1))
                }
                db.insert("merchant_aliases", SQLiteDatabase.CONFLICT_REPLACE, values)
            }
        }
    }
}

/** v3 → v4: presupuestos mensuales. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budgets` (`category` TEXT NOT NULL, " +
                "`monthlyCents` INTEGER NOT NULL, PRIMARY KEY(`category`))"
        )
    }
}

/** v4 → v5: descripción, etiquetas, pagos a meses y tarjetas unidas. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN tags TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN installments INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE cards ADD COLUMN mergedInto TEXT")
        // Nu marca las compras a meses como "COMERCIO A MESES": quedan pendientes de definir.
        db.execSQL("UPDATE transactions SET installments = 0 WHERE UPPER(merchant) LIKE '% A MESES%'")
    }
}

/** v5 → v6: cartera de efectivo. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cash_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amountCents` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, `note` TEXT)"
        )
    }
}

/** v6 → v7: cuentas de efectivo (cartera / casa) y apartados. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE cash_entries ADD COLUMN account TEXT NOT NULL DEFAULT 'cartera'")
        db.execSQL("ALTER TABLE cash_entries ADD COLUMN envelopeId INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `envelopes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `periodMonths` INTEGER NOT NULL, " +
                "`myPercent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
    }
}

@Database(
    entities = [
        Transaction::class, MerchantRule::class, BankCard::class, MerchantAlias::class, Budget::class,
        CashEntry::class, Envelope::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun rules(): MerchantRuleDao
    abstract fun aliases(): MerchantAliasDao
    abstract fun cards(): CardDao
    abstract fun budgets(): BudgetDao
    abstract fun cash(): CashDao
    abstract fun envelopes(): EnvelopeDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gastos.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { instance = it }
            }
    }
}
