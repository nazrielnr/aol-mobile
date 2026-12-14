package com.aol.moneytracker.data.local.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aol.moneytracker.data.local.dao.CapturedNotificationDao
import com.aol.moneytracker.data.local.dao.SubscriptionDao
import com.aol.moneytracker.data.local.dao.TransactionCandidateDao
import com.aol.moneytracker.data.local.dao.TransactionDao
import com.aol.moneytracker.data.local.dao.WalletDao
import com.aol.moneytracker.data.local.entity.CapturedNotificationEntity
import com.aol.moneytracker.data.local.entity.SubscriptionEntity
import com.aol.moneytracker.data.local.entity.SubscriptionPaymentEntity
import com.aol.moneytracker.data.local.entity.TransactionCandidateEntity
import com.aol.moneytracker.data.local.entity.TransactionEntity
import com.aol.moneytracker.data.local.entity.WalletEntity
import com.aol.moneytracker.domain.model.DefaultWallets

@Database(
    entities = [
        TransactionEntity::class,
        WalletEntity::class,
        CapturedNotificationEntity::class,
        TransactionCandidateEntity::class,
        SubscriptionEntity::class,
        SubscriptionPaymentEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun walletDao(): WalletDao
    abstract fun capturedNotificationDao(): CapturedNotificationDao
    abstract fun transactionCandidateDao(): TransactionCandidateDao
    abstract fun subscriptionDao(): SubscriptionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private const val CREATE_WALLETS_TABLE =
            "CREATE TABLE IF NOT EXISTS `wallets` (" +
                "`id` TEXT NOT NULL, " +
                "`providerKey` TEXT NOT NULL, " +
                "`customName` TEXT, " +
                "`customType` TEXT, " +
                "`customAccountNumber` TEXT, " +
                "`openingBalance` INTEGER NOT NULL, " +
                "`showCategoryOnCard` INTEGER NOT NULL, " +
                "`showAccountNumberOnCard` INTEGER NOT NULL, " +
                "`isBalanceHidden` INTEGER NOT NULL, " +
                "`sortOrder` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"

        private const val CREATE_CAPTURED_NOTIFICATIONS_TABLE =
            "CREATE TABLE IF NOT EXISTS `captured_notifications` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`packageName` TEXT NOT NULL, " +
                "`sourceKey` TEXT, " +
                "`appLabel` TEXT, " +
                "`title` TEXT, " +
                "`text` TEXT, " +
                "`bigText` TEXT, " +
                "`subText` TEXT, " +
                "`notificationCategory` TEXT, " +
                "`channelId` TEXT, " +
                "`postedAtMillis` INTEGER NOT NULL, " +
                "`capturedAtMillis` INTEGER NOT NULL, " +
                "`contentSignature` TEXT NOT NULL)"

        private const val CREATE_CAPTURED_NOTIFICATIONS_SIGNATURE_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_captured_notifications_contentSignature` " +
                "ON `captured_notifications` (`contentSignature`)"

        private const val CREATE_CAPTURED_NOTIFICATIONS_DATE_INDEX =
            "CREATE INDEX IF NOT EXISTS " +
                "`index_captured_notifications_postedAtMillis` " +
                "ON `captured_notifications` (`postedAtMillis`)"

        private const val CREATE_TRANSACTION_CANDIDATES_TABLE =
            "CREATE TABLE IF NOT EXISTS `transaction_candidates` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`capturedNotificationId` INTEGER NOT NULL, " +
                "`sourceKey` TEXT, " +
                "`sourceLabel` TEXT, " +
                "`kind` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`confidence` TEXT NOT NULL, " +
                "`amount` INTEGER, " +
                "`description` TEXT, " +
                "`reference` TEXT, " +
                "`occurredAtMillis` INTEGER NOT NULL, " +
                "`suggestedWalletId` TEXT, " +
                "`notificationPreview` TEXT, " +
                "`parserId` TEXT NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, " +
                "`createdAtMillis` INTEGER NOT NULL, " +
                "`decidedAtMillis` INTEGER, " +
                "`transactionId` INTEGER)"

        private const val CREATE_TRANSACTION_CANDIDATES_NOTIFICATION_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_transaction_candidates_capturedNotificationId` " +
                "ON `transaction_candidates` (`capturedNotificationId`)"

        private const val CREATE_TRANSACTION_CANDIDATES_FINGERPRINT_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_transaction_candidates_fingerprint` " +
                "ON `transaction_candidates` (`fingerprint`)"

        private const val CREATE_TRANSACTION_CANDIDATES_STATUS_INDEX =
            "CREATE INDEX IF NOT EXISTS " +
                "`index_transaction_candidates_status` " +
                "ON `transaction_candidates` (`status`)"

        /**
         * Adds the `dateMillis` index introduced with the transaction list queries.
         * Room requires an explicit migration because the entity schema changed.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_dateMillis` " +
                        "ON `transactions` (`dateMillis`)"
                )
            }
        }

        /**
         * Phase 1: persistent wallets + ledger-derived balances.
         *
         * Existing transactions keep their rows. Wallet linkage is backfilled
         * from the previously encoded `categoryName` metadata. Opening balances
         * are shifted by the newly attributed ledger effect so the wallet cards
         * still show the same numbers the in-memory implementation displayed.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_WALLETS_TABLE)

                val now = System.currentTimeMillis()
                DefaultWallets.all.forEach { spec ->
                    val values = ContentValues().apply {
                        put("id", spec.id)
                        put("providerKey", spec.providerKey)
                        putNull("customName")
                        put("customType", spec.customType)
                        putNull("customAccountNumber")
                        put("openingBalance", spec.openingBalance)
                        put("showCategoryOnCard", 1)
                        put("showAccountNumberOnCard", 1)
                        put("isBalanceHidden", 0)
                        put("sortOrder", spec.sortOrder)
                        put("createdAt", now)
                    }
                    db.insert("wallets", SQLiteDatabase.CONFLICT_ABORT, values)
                }

                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `walletId` TEXT")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `toWalletId` TEXT")

                backfillWalletReferences(db)
                preserveDisplayedBalances(db)

                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_walletId` " +
                        "ON `transactions` (`walletId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_toWalletId` " +
                        "ON `transactions` (`toWalletId`)"
                )
            }
        }

        /**
         * Phase 2: additive storage for raw notifications captured from the
         * allowlisted banking / e-wallet packages. No existing table is touched
         * and no transaction rows are created here.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_CAPTURED_NOTIFICATIONS_TABLE)
                db.execSQL(CREATE_CAPTURED_NOTIFICATIONS_SIGNATURE_INDEX)
                db.execSQL(CREATE_CAPTURED_NOTIFICATIONS_DATE_INDEX)
            }
        }

        /**
         * Phase 3: parsed transaction candidates + a parse-state marker on raw
         * notifications. Additive only; existing captures are marked PENDING so
         * the backlog parser can process them once.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `captured_notifications` ADD COLUMN " +
                        "`parseState` TEXT NOT NULL DEFAULT 'PENDING'"
                )
                db.execSQL(CREATE_TRANSACTION_CANDIDATES_TABLE)
                db.execSQL(CREATE_TRANSACTION_CANDIDATES_NOTIFICATION_INDEX)
                db.execSQL(CREATE_TRANSACTION_CANDIDATES_FINGERPRINT_INDEX)
                db.execSQL(CREATE_TRANSACTION_CANDIDATES_STATUS_INDEX)
            }
        }

        /** Remove the four sample wallets previously inserted by the app. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE `transactions` SET `walletId` = NULL WHERE `walletId` IN ('bca', 'mandiri', 'gopay', 'cash')")
                db.execSQL("UPDATE `transactions` SET `toWalletId` = NULL WHERE `toWalletId` IN ('bca', 'mandiri', 'gopay', 'cash')")
                db.execSQL("DELETE FROM `wallets` WHERE `id` IN ('bca', 'mandiri', 'gopay', 'cash')")
            }
        }

        /** The card picture a wallet was given; null keeps the institution's own. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `wallets` ADD COLUMN `cardDesign` TEXT")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subscription_payments` (" +
                        "`transactionId` INTEGER NOT NULL, " +
                        "`subscriptionId` TEXT NOT NULL, " +
                        "PRIMARY KEY(`transactionId`))"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subscriptions` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`amount` INTEGER NOT NULL, " +
                        "`cycle` TEXT NOT NULL, " +
                        "`firstDueDay` INTEGER NOT NULL, " +
                        "`walletId` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        private fun backfillWalletReferences(db: SupportSQLiteDatabase) {
            val knownWalletIds = DefaultWallets.all.map { it.id }.toSet()
            db.query(
                "SELECT `id`, `categoryId`, `categoryName` FROM `transactions`"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(0)
                    val references = WalletMigrationSupport.parseReferences(
                        categoryId = cursor.getString(1),
                        categoryName = cursor.getString(2)
                    ) ?: continue
                    val sourceId = references.sourceWalletId?.takeIf { it in knownWalletIds }
                    val destinationId =
                        references.destinationWalletId?.takeIf { it in knownWalletIds }
                    if (sourceId != null || destinationId != null) {
                        db.execSQL(
                            "UPDATE `transactions` SET `walletId` = ?, `toWalletId` = ? " +
                                "WHERE `id` = ?",
                            arrayOf(sourceId, destinationId, rowId)
                        )
                    }
                }
            }
        }

        private fun preserveDisplayedBalances(db: SupportSQLiteDatabase) {
            DefaultWallets.all.forEach { spec ->
                val ledgerDelta = ledgerDeltaFor(db, spec.id)
                val opening = WalletMigrationSupport.openingBalanceToPreserveDisplayedBalance(
                    displayedBalance = DefaultWallets.legacyDisplayedBalance(spec.id) ?: 0L,
                    ledgerDelta = ledgerDelta
                )
                db.execSQL(
                    "UPDATE `wallets` SET `openingBalance` = ? WHERE `id` = ?",
                    arrayOf(opening, spec.id)
                )
            }
        }

        private fun ledgerDeltaFor(db: SupportSQLiteDatabase, walletId: String): Long {
            val sql =
                "SELECT COALESCE(SUM(CASE " +
                    "WHEN `categoryId` = 'transfer' AND `walletId` = ? THEN -`amount` " +
                    "WHEN `categoryId` = 'transfer' AND `toWalletId` = ? THEN `amount` " +
                    "WHEN `categoryId` != 'transfer' AND `walletId` = ? AND `type` = 'INCOME' " +
                    "THEN `amount` " +
                    "WHEN `categoryId` != 'transfer' AND `walletId` = ? AND `type` = 'EXPENSE' " +
                    "THEN -`amount` " +
                    "ELSE 0 END), 0) FROM `transactions`"
            return db.query(
                sql,
                arrayOf(walletId, walletId, walletId, walletId)
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "money_tracker.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .addCallback(SeedDataCallback())
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /** Seeds the four default wallets when the database is first created. */
        private class SeedDataCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                populateInitialData(db)
            }

            private fun populateInitialData(db: SupportSQLiteDatabase) = Unit
        }
    }
}
