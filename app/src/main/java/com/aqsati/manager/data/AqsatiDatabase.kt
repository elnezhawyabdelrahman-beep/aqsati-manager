package com.aqsati.manager.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CustomerEntity::class, ContractEntity::class, InstallmentEntity::class,
        PaymentEntity::class, ExpenseEntity::class, CashEntryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AqsatiDatabase : RoomDatabase() {
    abstract fun aqsatiDao(): AqsatiDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE contracts ADD COLUMN purchaseCostPaidFromCash INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN customerId INTEGER")
                db.execSQL("ALTER TABLE expenses ADD COLUMN contractId INTEGER")
                db.execSQL("ALTER TABLE cash_entries ADD COLUMN customerId INTEGER")
                db.execSQL("ALTER TABLE cash_entries ADD COLUMN contractId INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_customerId ON expenses(customerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_contractId ON expenses(contractId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_entries_customerId ON cash_entries(customerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_entries_contractId ON cash_entries(contractId)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Preserve the previous cash treatment for historical expenses.
                // New expenses explicitly choose whether they were paid from the cash box.
                db.execSQL("ALTER TABLE expenses ADD COLUMN paidFromCash INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customers ADD COLUMN photoUri TEXT")
                db.execSQL("ALTER TABLE contracts ADD COLUMN purchaseCostPiasters INTEGER")
                db.execSQL("ALTER TABLE contracts ADD COLUMN installmentCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE contracts ADD COLUMN firstDueAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE contracts ADD COLUMN scheduleType TEXT NOT NULL DEFAULT 'MONTHLY'")
                db.execSQL("ALTER TABLE contracts ADD COLUMN notes TEXT")
                db.execSQL("ALTER TABLE contracts ADD COLUMN productPhotoUri TEXT")
                db.execSQL("ALTER TABLE contracts ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
                db.execSQL("ALTER TABLE installments ADD COLUMN status TEXT NOT NULL DEFAULT 'UPCOMING'")
                db.execSQL("ALTER TABLE installments ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN receiptNumber TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_customers_fullName ON customers(fullName)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_customers_phone ON customers(phone)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contracts_customerId ON contracts(customerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contracts_createdAt ON contracts(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_installments_contractId ON installments(contractId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_installments_dueAt ON installments(dueAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_installmentId ON payments(installmentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_paidAt ON payments(paidAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amountPiasters INTEGER NOT NULL, category TEXT NOT NULL, note TEXT, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_createdAt ON expenses(createdAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS cash_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amountPiasters INTEGER NOT NULL, direction TEXT NOT NULL, createdAt INTEGER NOT NULL, note TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_entries_createdAt ON cash_entries(createdAt)")
            }
        }
    }
}
