package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelTankEntity
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.WorkspaceConfigEntity

@Database(
  entities =
    [
      FuelTankEntity::class,
      FuelSaleEntity::class,
      FuelDeliveryEntity::class,
      StockAdjustmentEntity::class,
      ExpenseEntity::class,
      EmployeeEntity::class,
      DailyClosingEntity::class,
      AppSettingsEntity::class,
      WorkspaceConfigEntity::class,
      FuelMarginEntity::class,
      OtherIncomeEntity::class,
      CreditRecordEntity::class,
      CreditPaymentEntity::class,
    ],
  version = 9,
  exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class FuelDeskDatabase : RoomDatabase() {
  abstract fun fuelDeskDao(): FuelDeskDao

  companion object {
    @Volatile private var INSTANCE: FuelDeskDatabase? = null

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE employees ADD COLUMN photoPath TEXT NOT NULL DEFAULT ''")
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `fuel_margin_configs` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `effectiveDateKey` TEXT NOT NULL,
              `effectiveFromMillis` INTEGER NOT NULL,
              `petrolMarginPerLitre` REAL NOT NULL,
              `dieselMarginPerLitre` REAL NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              `note` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_effectiveDateKey` ON `fuel_margin_configs` (`effectiveDateKey`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `other_incomes` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `source` TEXT NOT NULL,
              `amount` REAL NOT NULL,
              `dateMillis` INTEGER NOT NULL,
              `note` TEXT NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE fuel_tanks ADD COLUMN initialStockLitres REAL NOT NULL DEFAULT 0.0"
          )
          db.execSQL(
            """
            UPDATE fuel_tanks
            SET initialStockLitres = MAX(
              0.0,
              currentStockLitres
                - COALESCE((SELECT SUM(litresReceived) FROM fuel_deliveries WHERE fuel_deliveries.fuelType = fuel_tanks.fuelType), 0.0)
                + COALESCE((SELECT SUM(litresSold) FROM fuel_sales WHERE fuel_sales.fuelType = fuel_tanks.fuelType), 0.0)
                - COALESCE((SELECT SUM(deltaLitres) FROM stock_adjustments WHERE stock_adjustments.fuelType = fuel_tanks.fuelType), 0.0)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE app_settings ADD COLUMN initialSetupCompleted INTEGER NOT NULL DEFAULT 1"
          )
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `fuel_tanks_new` (
              `fuelType` TEXT NOT NULL,
              `capacityLitres` REAL NOT NULL,
              `openingStockLitres` REAL NOT NULL,
              `currentStockLitres` REAL NOT NULL,
              `lowStockLimitLitres` REAL NOT NULL,
              `defaultPricePerLitre` REAL NOT NULL,
              `lastUpdatedMillis` INTEGER NOT NULL,
              PRIMARY KEY(`fuelType`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO `fuel_tanks_new` (
              `fuelType`, `capacityLitres`, `openingStockLitres`, `currentStockLitres`,
              `lowStockLimitLitres`, `defaultPricePerLitre`, `lastUpdatedMillis`
            )
            SELECT
              `fuelType`,
              `capacityLitres`,
              CASE
                WHEN `initialStockLitres` > 0.0 THEN `initialStockLitres`
                WHEN `currentStockLitres` > 0.0 AND ABS(
                  `currentStockLitres` - (
                    COALESCE((SELECT SUM(`litresReceived`) FROM `fuel_deliveries` WHERE `fuel_deliveries`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                    - COALESCE((SELECT SUM(`litresSold`) FROM `fuel_sales` WHERE `fuel_sales`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                    + COALESCE((SELECT SUM(`deltaLitres`) FROM `stock_adjustments` WHERE `stock_adjustments`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                  )
                ) > 0.01 THEN MAX(
                  0.0,
                  `currentStockLitres` - (
                    COALESCE((SELECT SUM(`litresReceived`) FROM `fuel_deliveries` WHERE `fuel_deliveries`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                    - COALESCE((SELECT SUM(`litresSold`) FROM `fuel_sales` WHERE `fuel_sales`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                    + COALESCE((SELECT SUM(`deltaLitres`) FROM `stock_adjustments` WHERE `stock_adjustments`.`fuelType` = `fuel_tanks`.`fuelType`), 0.0)
                  )
                )
                ELSE `initialStockLitres`
              END,
              `currentStockLitres`,
              `lowStockLimitLitres`,
              `defaultPricePerLitre`,
              `lastUpdatedMillis`
            FROM `fuel_tanks`
            """.trimIndent()
          )
          db.execSQL("DROP TABLE `fuel_tanks`")
          db.execSQL("ALTER TABLE `fuel_tanks_new` RENAME TO `fuel_tanks`")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `app_settings_new` (
              `id` INTEGER NOT NULL,
              `stationName` TEXT NOT NULL,
              `currencySymbol` TEXT NOT NULL,
              `themeMode` TEXT NOT NULL,
              `setupCompleted` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO `app_settings_new` (`id`, `stationName`, `currencySymbol`, `themeMode`, `setupCompleted`)
            SELECT `id`, `stationName`, `currencySymbol`, `themeMode`, `initialSetupCompleted`
            FROM `app_settings`
            """.trimIndent()
          )
          db.execSQL("DROP TABLE `app_settings`")
          db.execSQL("ALTER TABLE `app_settings_new` RENAME TO `app_settings`")
        }
      }

    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `credit_records` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `personName` TEXT NOT NULL,
              `phoneNumber` TEXT NOT NULL,
              `creditAmount` REAL NOT NULL,
              `creditDateMillis` INTEGER NOT NULL,
              `description` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `credit_payments` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `creditRecordId` INTEGER NOT NULL,
              `amountPaid` REAL NOT NULL,
              `paymentDateMillis` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              FOREIGN KEY(`creditRecordId`) REFERENCES `credit_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_credit_payments_creditRecordId` ON `credit_payments` (`creditRecordId`)"
          )
        }
      }

    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        private fun addSyncColumns(db: SupportSQLiteDatabase, table: String) {
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `workspaceScope` TEXT NOT NULL DEFAULT 'LOCAL'")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncState` TEXT NOT NULL DEFAULT 'LOCAL_ONLY'")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `clientCreatedAtMillis` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `clientUpdatedAtMillis` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `serverUpdatedAtMillis` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `createdByUid` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `createdByName` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedByUid` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedByName` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `deletedAtMillis` INTEGER DEFAULT NULL")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `deletedByUid` TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncErrorMessage` TEXT DEFAULT NULL")
        }

        override fun migrate(db: SupportSQLiteDatabase) {
          // 1. Create workspace_configs and preserve existing LOCAL station config
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `workspace_configs` (
              `workspaceScope` TEXT NOT NULL,
              `stationName` TEXT NOT NULL,
              `setupCompleted` INTEGER NOT NULL,
              `lastSyncAtMillis` INTEGER NOT NULL,
              `initialSyncCompleted` INTEGER NOT NULL,
              `localMigrationPromptDismissed` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`workspaceScope`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT OR IGNORE INTO `workspace_configs` (
              `workspaceScope`, `stationName`, `setupCompleted`, `lastSyncAtMillis`,
              `initialSyncCompleted`, `localMigrationPromptDismissed`, `updatedAtMillis`
            )
            SELECT
              'LOCAL', `stationName`, `setupCompleted`, 0, 0, 0, 0
            FROM `app_settings`
            WHERE `id` = 1
            """.trimIndent()
          )

          // 2. Rebuild fuel_tanks with syncId PK and workspace-scoped indices
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `fuel_tanks_new` (
              `fuelType` TEXT NOT NULL,
              `capacityLitres` REAL NOT NULL,
              `openingStockLitres` REAL NOT NULL,
              `currentStockLitres` REAL NOT NULL,
              `lowStockLimitLitres` REAL NOT NULL,
              `defaultPricePerLitre` REAL NOT NULL,
              `lastUpdatedMillis` INTEGER NOT NULL,
              `workspaceScope` TEXT NOT NULL,
              `syncId` TEXT NOT NULL,
              `syncState` TEXT NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `clientCreatedAtMillis` INTEGER NOT NULL,
              `clientUpdatedAtMillis` INTEGER NOT NULL,
              `serverUpdatedAtMillis` INTEGER NOT NULL,
              `createdByUid` TEXT NOT NULL,
              `createdByName` TEXT NOT NULL,
              `updatedByUid` TEXT NOT NULL,
              `updatedByName` TEXT NOT NULL,
              `deletedAtMillis` INTEGER,
              `deletedByUid` TEXT,
              `syncErrorMessage` TEXT,
              PRIMARY KEY(`syncId`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO `fuel_tanks_new` (
              `fuelType`, `capacityLitres`, `openingStockLitres`, `currentStockLitres`,
              `lowStockLimitLitres`, `defaultPricePerLitre`, `lastUpdatedMillis`,
              `workspaceScope`, `syncId`, `syncState`, `isDeleted`,
              `clientCreatedAtMillis`, `clientUpdatedAtMillis`, `serverUpdatedAtMillis`,
              `createdByUid`, `createdByName`, `updatedByUid`, `updatedByName`,
              `deletedAtMillis`, `deletedByUid`, `syncErrorMessage`
            )
            SELECT
              `fuelType`, `capacityLitres`, `openingStockLitres`, `currentStockLitres`,
              `lowStockLimitLitres`, `defaultPricePerLitre`, `lastUpdatedMillis`,
              'LOCAL', 'LOCAL_' || `fuelType`, 'LOCAL_ONLY', 0,
              `lastUpdatedMillis`, `lastUpdatedMillis`, 0,
              '', '', '', '', NULL, NULL, NULL
            FROM `fuel_tanks`
            """.trimIndent()
          )
          db.execSQL("DROP TABLE `fuel_tanks`")
          db.execSQL("ALTER TABLE `fuel_tanks_new` RENAME TO `fuel_tanks`")
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_tanks_workspaceScope_fuelType` ON `fuel_tanks` (`workspaceScope`, `fuelType`)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_tanks_workspaceScope_syncId` ON `fuel_tanks` (`workspaceScope`, `syncId`)"
          )

          // 3. Rebuild daily_closings with syncId PK and workspace-scoped indices
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `daily_closings_new` (
              `dateKey` TEXT NOT NULL,
              `dateMillis` INTEGER NOT NULL,
              `petrolOpening` REAL NOT NULL,
              `petrolReceived` REAL NOT NULL,
              `petrolSold` REAL NOT NULL,
              `petrolClosing` REAL NOT NULL,
              `dieselOpening` REAL NOT NULL,
              `dieselReceived` REAL NOT NULL,
              `dieselSold` REAL NOT NULL,
              `dieselClosing` REAL NOT NULL,
              `totalSalesAmount` REAL NOT NULL,
              `cashSales` REAL NOT NULL,
              `upiSales` REAL NOT NULL,
              `cardSales` REAL NOT NULL,
              `creditSales` REAL NOT NULL,
              `totalExpenses` REAL NOT NULL,
              `closedAtMillis` INTEGER NOT NULL,
              `note` TEXT NOT NULL,
              `workspaceScope` TEXT NOT NULL,
              `syncId` TEXT NOT NULL,
              `syncState` TEXT NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `clientCreatedAtMillis` INTEGER NOT NULL,
              `clientUpdatedAtMillis` INTEGER NOT NULL,
              `serverUpdatedAtMillis` INTEGER NOT NULL,
              `createdByUid` TEXT NOT NULL,
              `createdByName` TEXT NOT NULL,
              `updatedByUid` TEXT NOT NULL,
              `updatedByName` TEXT NOT NULL,
              `deletedAtMillis` INTEGER,
              `deletedByUid` TEXT,
              `syncErrorMessage` TEXT,
              PRIMARY KEY(`syncId`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO `daily_closings_new` (
              `dateKey`, `dateMillis`, `petrolOpening`, `petrolReceived`, `petrolSold`, `petrolClosing`,
              `dieselOpening`, `dieselReceived`, `dieselSold`, `dieselClosing`, `totalSalesAmount`,
              `cashSales`, `upiSales`, `cardSales`, `creditSales`, `totalExpenses`, `closedAtMillis`, `note`,
              `workspaceScope`, `syncId`, `syncState`, `isDeleted`,
              `clientCreatedAtMillis`, `clientUpdatedAtMillis`, `serverUpdatedAtMillis`,
              `createdByUid`, `createdByName`, `updatedByUid`, `updatedByName`,
              `deletedAtMillis`, `deletedByUid`, `syncErrorMessage`
            )
            SELECT
              `dateKey`, `dateMillis`, `petrolOpening`, `petrolReceived`, `petrolSold`, `petrolClosing`,
              `dieselOpening`, `dieselReceived`, `dieselSold`, `dieselClosing`, `totalSalesAmount`,
              `cashSales`, `upiSales`, `cardSales`, `creditSales`, `totalExpenses`, `closedAtMillis`, `note`,
              'LOCAL', 'LOCAL_' || `dateKey`, 'LOCAL_ONLY', 0,
              `closedAtMillis`, `closedAtMillis`, 0,
              '', '', '', '', NULL, NULL, NULL
            FROM `daily_closings`
            """.trimIndent()
          )
          db.execSQL("DROP TABLE `daily_closings`")
          db.execSQL("ALTER TABLE `daily_closings_new` RENAME TO `daily_closings`")
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_closings_workspaceScope_dateKey` ON `daily_closings` (`workspaceScope`, `dateKey`)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_closings_workspaceScope_syncId` ON `daily_closings` (`workspaceScope`, `syncId`)"
          )

          // 4. Update fuel_margin_configs columns and scoped unique index
          db.execSQL("DROP INDEX IF EXISTS `index_fuel_margin_configs_effectiveDateKey`")
          addSyncColumns(db, "fuel_margin_configs")
          db.execSQL(
            """
            UPDATE `fuel_margin_configs`
            SET `syncId` = 'LOCAL_' || `effectiveDateKey`,
                `clientCreatedAtMillis` = `updatedAtMillis`,
                `clientUpdatedAtMillis` = `updatedAtMillis`
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_workspaceScope_effectiveDateKey` ON `fuel_margin_configs` (`workspaceScope`, `effectiveDateKey`)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_workspaceScope_syncId` ON `fuel_margin_configs` (`workspaceScope`, `syncId`)"
          )

          // 5. Update auto-generated ID ledger tables in place
          addSyncColumns(db, "fuel_sales")
          db.execSQL(
            "UPDATE `fuel_sales` SET `syncId` = 'local_sale_' || `id`, `clientCreatedAtMillis` = `timestampMillis`, `clientUpdatedAtMillis` = `timestampMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_sales_workspaceScope_syncId` ON `fuel_sales` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "fuel_deliveries")
          db.execSQL(
            "UPDATE `fuel_deliveries` SET `syncId` = 'local_delivery_' || `id`, `clientCreatedAtMillis` = `timestampMillis`, `clientUpdatedAtMillis` = `timestampMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_deliveries_workspaceScope_syncId` ON `fuel_deliveries` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "stock_adjustments")
          db.execSQL(
            "UPDATE `stock_adjustments` SET `syncId` = 'local_adj_' || `id`, `clientCreatedAtMillis` = `timestampMillis`, `clientUpdatedAtMillis` = `timestampMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_adjustments_workspaceScope_syncId` ON `stock_adjustments` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "expenses")
          db.execSQL(
            "UPDATE `expenses` SET `syncId` = 'local_expense_' || `id`, `clientCreatedAtMillis` = `dateMillis`, `clientUpdatedAtMillis` = `dateMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_expenses_workspaceScope_syncId` ON `expenses` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "employees")
          db.execSQL(
            "UPDATE `employees` SET `syncId` = 'local_emp_' || `id`, `clientCreatedAtMillis` = `joinedDateMillis`, `clientUpdatedAtMillis` = `joinedDateMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_employees_workspaceScope_syncId` ON `employees` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "other_incomes")
          db.execSQL(
            "UPDATE `other_incomes` SET `syncId` = 'local_income_' || `id`, `clientCreatedAtMillis` = `dateMillis`, `clientUpdatedAtMillis` = `dateMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_other_incomes_workspaceScope_syncId` ON `other_incomes` (`workspaceScope`, `syncId`)"
          )

          addSyncColumns(db, "credit_records")
          db.execSQL(
            "UPDATE `credit_records` SET `syncId` = 'local_credit_' || `id`, `clientCreatedAtMillis` = `createdAtMillis`, `clientUpdatedAtMillis` = `createdAtMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_records_workspaceScope_syncId` ON `credit_records` (`workspaceScope`, `syncId`)"
          )

          db.execSQL("ALTER TABLE `credit_payments` ADD COLUMN `creditSyncId` TEXT NOT NULL DEFAULT ''")
          addSyncColumns(db, "credit_payments")
          db.execSQL(
            "UPDATE `credit_payments` SET `syncId` = 'local_pay_' || `id`, `creditSyncId` = 'local_credit_' || `creditRecordId`, `clientCreatedAtMillis` = `paymentDateMillis`, `clientUpdatedAtMillis` = `paymentDateMillis`"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_payments_workspaceScope_syncId` ON `credit_payments` (`workspaceScope`, `syncId`)"
          )
        }
      }

    val MIGRATION_8_9 =
      object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `customerKey` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `billNumber` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `fuelType` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `quantityLitres` REAL NOT NULL DEFAULT 0.0"
          )
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `vehicleNumber` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE `credit_records` ADD COLUMN `notes` TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "UPDATE `credit_records` SET `billNumber` = 'CR-' || printf('%04d', `id`) WHERE `billNumber` = ''"
          )
        }
      }

    fun getInstance(context: Context): FuelDeskDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                FuelDeskDatabase::class.java,
                "fueldesk_offline.db",
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
              )
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
