package com.aqsati.manager.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CustomerEntity::class, ContractEntity::class, InstallmentEntity::class,
        PaymentEntity::class, ExpenseEntity::class, CashEntryEntity::class, PersonalSellerEntity::class, PersonalPurchaseEntity::class, PersonalInstallmentEntity::class, PersonalPaymentEntity::class, ActivityLogEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AqsatiDatabase : RoomDatabase() {
    abstract fun aqsatiDao(): AqsatiDao
    abstract fun personalInstallmentsDao(): PersonalInstallmentsDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5,6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS activity_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, details TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_createdAt ON activity_logs(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_category ON activity_logs(category)")
            }
        }
        val MIGRATION_4_5 = object : Migration(4,5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_sellers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,phone TEXT,address TEXT,notes TEXT,photoUri TEXT,createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_sellers_name ON personal_sellers(name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_sellers_createdAt ON personal_sellers(createdAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_purchases (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,sellerId INTEGER NOT NULL,productName TEXT NOT NULL,totalPiasters INTEGER NOT NULL,downPaymentPiasters INTEGER NOT NULL,installmentCount INTEGER NOT NULL,firstDueAt INTEGER NOT NULL,reminderDaysBefore INTEGER NOT NULL DEFAULT 1,reminderHour INTEGER NOT NULL DEFAULT 9,reminderMinute INTEGER NOT NULL DEFAULT 0,createdAt INTEGER NOT NULL,status TEXT NOT NULL DEFAULT 'ACTIVE')")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_purchases_sellerId ON personal_purchases(sellerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_purchases_createdAt ON personal_purchases(createdAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_installments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,purchaseId INTEGER NOT NULL,amountPiasters INTEGER NOT NULL,dueAt INTEGER NOT NULL,paidPiasters INTEGER NOT NULL DEFAULT 0,status TEXT NOT NULL DEFAULT 'UPCOMING')")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_installments_purchaseId ON personal_installments(purchaseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_installments_dueAt ON personal_installments(dueAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS personal_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,installmentId INTEGER NOT NULL,amountPiasters INTEGER NOT NULL,paidAt INTEGER NOT NULL,note TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_payments_installmentId ON personal_payments(installmentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_payments_paidAt ON personal_payments(paidAt)")
            }
        }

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
