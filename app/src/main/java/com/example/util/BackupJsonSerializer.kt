package com.example.util

import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelTankEntity
import com.example.data.model.FuelType
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
  val settings: AppSettingsEntity,
  val tanks: List<FuelTankEntity>,
  val sales: List<FuelSaleEntity>,
  val deliveries: List<FuelDeliveryEntity>,
  val adjustments: List<StockAdjustmentEntity>,
  val expenses: List<ExpenseEntity>,
  val employees: List<EmployeeEntity>,
  val closings: List<DailyClosingEntity>,
  val marginConfigs: List<FuelMarginEntity> = emptyList(),
  val otherIncomes: List<OtherIncomeEntity> = emptyList(),
  val creditRecords: List<CreditRecordEntity> = emptyList(),
  val creditPayments: List<CreditPaymentEntity> = emptyList(),
  val legacyTankTypesWithoutOpeningStock: Set<FuelType> = emptySet(),
)

object BackupJsonSerializer {
  private const val SCHEMA_VERSION = 5

  fun serialize(payload: BackupPayload): String {
    val root = JSONObject()
    root.put("schemaVersion", SCHEMA_VERSION)
    root.put("exportedAtMillis", System.currentTimeMillis())

    val settingsObj =
      JSONObject().apply {
        put("stationName", payload.settings.stationName)
        put("currencySymbol", payload.settings.currencySymbol)
        put("themeMode", payload.settings.themeMode.name)
        put("setupCompleted", payload.settings.setupCompleted)
      }
    root.put("settings", settingsObj)

    root.put(
      "tanks",
      JSONArray().apply {
        payload.tanks.forEach { t ->
          put(
            JSONObject().apply {
              put("fuelType", t.fuelType.name)
              put("capacityLitres", t.capacityLitres)
              put("openingStockLitres", t.openingStockLitres)
              put("currentStockLitres", t.currentStockLitres)
              put("lowStockLimitLitres", t.lowStockLimitLitres)
              put("defaultPricePerLitre", t.defaultPricePerLitre)
              put("lastUpdatedMillis", t.lastUpdatedMillis)
            }
          )
        }
      },
    )

    root.put(
      "sales",
      JSONArray().apply {
        payload.sales.forEach { s ->
          put(
            JSONObject().apply {
              put("id", s.id)
              put("fuelType", s.fuelType.name)
              put("litresSold", s.litresSold)
              put("totalAmount", s.totalAmount)
              put("paymentMethod", s.paymentMethod.name)
              put("timestampMillis", s.timestampMillis)
              put("note", s.note)
            }
          )
        }
      },
    )

    root.put(
      "deliveries",
      JSONArray().apply {
        payload.deliveries.forEach { d ->
          put(
            JSONObject().apply {
              put("id", d.id)
              put("fuelType", d.fuelType.name)
              put("litresReceived", d.litresReceived)
              put("purchaseAmount", d.purchaseAmount)
              put("timestampMillis", d.timestampMillis)
              put("note", d.note)
            }
          )
        }
      },
    )

    root.put(
      "adjustments",
      JSONArray().apply {
        payload.adjustments.forEach { a ->
          put(
            JSONObject().apply {
              put("id", a.id)
              put("fuelType", a.fuelType.name)
              put("previousStockLitres", a.previousStockLitres)
              put("newStockLitres", a.newStockLitres)
              put("deltaLitres", a.deltaLitres)
              put("timestampMillis", a.timestampMillis)
              put("reason", a.reason)
            }
          )
        }
      },
    )

    root.put(
      "expenses",
      JSONArray().apply {
        payload.expenses.forEach { e ->
          put(
            JSONObject().apply {
              put("id", e.id)
              put("category", e.category)
              put("amount", e.amount)
              put("paymentMethod", e.paymentMethod.name)
              put("dateMillis", e.dateMillis)
              put("description", e.description)
            }
          )
        }
      },
    )

    root.put(
      "employees",
      JSONArray().apply {
        payload.employees.forEach { emp ->
          put(
            JSONObject().apply {
              put("id", emp.id)
              put("name", emp.name)
              put("phone", emp.phone)
              put("role", emp.role)
              put("salaryAmount", emp.salaryAmount)
              put("salaryCycle", emp.salaryCycle)
              put("status", emp.status.name)
              put("joinedDateMillis", emp.joinedDateMillis)
              put("photoPath", emp.photoPath)
            }
          )
        }
      },
    )

    root.put(
      "closings",
      JSONArray().apply {
        payload.closings.forEach { c ->
          put(
            JSONObject().apply {
              put("dateKey", c.dateKey)
              put("dateMillis", c.dateMillis)
              put("petrolOpening", c.petrolOpening)
              put("petrolReceived", c.petrolReceived)
              put("petrolSold", c.petrolSold)
              put("petrolClosing", c.petrolClosing)
              put("dieselOpening", c.dieselOpening)
              put("dieselReceived", c.dieselReceived)
              put("dieselSold", c.dieselSold)
              put("dieselClosing", c.dieselClosing)
              put("totalSalesAmount", c.totalSalesAmount)
              put("cashSales", c.cashSales)
              put("upiSales", c.upiSales)
              put("cardSales", c.cardSales)
              put("creditSales", c.creditSales)
              put("totalExpenses", c.totalExpenses)
              put("closedAtMillis", c.closedAtMillis)
              put("note", c.note)
            }
          )
        }
      },
    )

    root.put(
      "marginConfigs",
      JSONArray().apply {
        payload.marginConfigs.forEach { m ->
          put(
            JSONObject().apply {
              put("id", m.id)
              put("effectiveDateKey", m.effectiveDateKey)
              put("effectiveFromMillis", m.effectiveFromMillis)
              put("petrolMarginPerLitre", m.petrolMarginPerLitre)
              put("dieselMarginPerLitre", m.dieselMarginPerLitre)
              put("updatedAtMillis", m.updatedAtMillis)
              put("note", m.note)
            }
          )
        }
      },
    )

    root.put(
      "otherIncomes",
      JSONArray().apply {
        payload.otherIncomes.forEach { inc ->
          put(
            JSONObject().apply {
              put("id", inc.id)
              put("source", inc.source)
              put("amount", inc.amount)
              put("dateMillis", inc.dateMillis)
              put("note", inc.note)
            }
          )
        }
      },
    )

    root.put(
      "creditRecords",
      JSONArray().apply {
        payload.creditRecords.forEach { cr ->
          put(
            JSONObject().apply {
              put("id", cr.id)
              put("personName", cr.personName)
              put("phoneNumber", cr.phoneNumber)
              put("creditAmount", cr.creditAmount)
              put("creditDateMillis", cr.creditDateMillis)
              put("description", cr.description)
              put("customerKey", cr.customerKey)
              put("billNumber", cr.displayBillId())
              put("fuelType", cr.fuelType)
              put("quantityLitres", cr.quantityLitres)
              put("vehicleNumber", cr.vehicleNumber)
              put("notes", cr.notes)
              put("createdAtMillis", cr.createdAtMillis)
            }
          )
        }
      },
    )

    root.put(
      "creditPayments",
      JSONArray().apply {
        payload.creditPayments.forEach { cp ->
          put(
            JSONObject().apply {
              put("id", cp.id)
              put("creditRecordId", cp.creditRecordId)
              put("amountPaid", cp.amountPaid)
              put("paymentDateMillis", cp.paymentDateMillis)
              put("note", cp.note)
            }
          )
        }
      },
    )

    return root.toString(2)
  }

  fun deserialize(jsonString: String): BackupPayload {
    require(jsonString.isNotBlank()) { "Backup file is empty" }
    val root = JSONObject(jsonString)
    val version = root.optInt("schemaVersion", 0)
    require(version in 1..SCHEMA_VERSION) { "Unsupported backup file format" }

    val settingsObj = root.getJSONObject("settings")
    val settings =
      AppSettingsEntity(
        id = 1,
        stationName = settingsObj.optString("stationName", "My Petrol Pump").ifBlank { "My Petrol Pump" },
        currencySymbol = "₹",
        themeMode =
          runCatching { ThemeMode.valueOf(settingsObj.optString("themeMode", "SYSTEM")) }
            .getOrDefault(ThemeMode.SYSTEM),
        setupCompleted =
          when {
            settingsObj.has("setupCompleted") -> settingsObj.optBoolean("setupCompleted", true)
            settingsObj.has("initialSetupCompleted") ->
              settingsObj.optBoolean("initialSetupCompleted", true)
            else -> true
          },
      )

    val tanksArray = root.getJSONArray("tanks")
    val legacyTankTypesWithoutOpeningStock = mutableSetOf<FuelType>()
    val tanks =
      (0 until tanksArray.length()).map { idx ->
        val obj = tanksArray.getJSONObject(idx)
        val fuelType = FuelType.valueOf(obj.getString("fuelType"))
        val openingStock =
          when {
            obj.has("openingStockLitres") ->
              obj.requireFiniteDouble("openingStockLitres").coerceAtLeast(0.0)
            obj.has("initialStockLitres") ->
              obj.requireFiniteDouble("initialStockLitres").coerceAtLeast(0.0)
            else -> {
              legacyTankTypesWithoutOpeningStock.add(fuelType)
              0.0
            }
          }
        FuelTankEntity(
          fuelType = fuelType,
          capacityLitres = obj.requireFiniteDouble("capacityLitres").coerceAtLeast(1.0),
          openingStockLitres = openingStock,
          currentStockLitres = obj.requireFiniteDouble("currentStockLitres"),
          lowStockLimitLitres = obj.requireFiniteDouble("lowStockLimitLitres").coerceAtLeast(0.0),
          defaultPricePerLitre =
            obj.optDouble("defaultPricePerLitre", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
          lastUpdatedMillis = obj.optLong("lastUpdatedMillis", System.currentTimeMillis()),
        )
      }

    val salesArray = root.optJSONArray("sales") ?: JSONArray()
    val sales =
      (0 until salesArray.length()).map { idx ->
        val obj = salesArray.getJSONObject(idx)
        FuelSaleEntity(
          id = obj.optLong("id", 0L),
          fuelType = FuelType.valueOf(obj.getString("fuelType")),
          litresSold = obj.requireFiniteDouble("litresSold").coerceAtLeast(0.0),
          totalAmount = obj.requireFiniteDouble("totalAmount").coerceAtLeast(0.0),
          paymentMethod = PaymentMethod.valueOf(obj.getString("paymentMethod")),
          timestampMillis = obj.getLong("timestampMillis"),
          note = obj.optString("note", ""),
        )
      }

    val deliveriesArray = root.optJSONArray("deliveries") ?: JSONArray()
    val deliveries =
      (0 until deliveriesArray.length()).map { idx ->
        val obj = deliveriesArray.getJSONObject(idx)
        FuelDeliveryEntity(
          id = obj.optLong("id", 0L),
          fuelType = FuelType.valueOf(obj.getString("fuelType")),
          litresReceived = obj.requireFiniteDouble("litresReceived").coerceAtLeast(0.0),
          purchaseAmount = obj.requireFiniteDouble("purchaseAmount").coerceAtLeast(0.0),
          timestampMillis = obj.getLong("timestampMillis"),
          note = obj.optString("note", ""),
        )
      }

    val adjustmentsArray = root.optJSONArray("adjustments") ?: JSONArray()
    val adjustments =
      (0 until adjustmentsArray.length()).map { idx ->
        val obj = adjustmentsArray.getJSONObject(idx)
        StockAdjustmentEntity(
          id = obj.optLong("id", 0L),
          fuelType = FuelType.valueOf(obj.getString("fuelType")),
          previousStockLitres = obj.requireFiniteDouble("previousStockLitres"),
          newStockLitres = obj.requireFiniteDouble("newStockLitres"),
          deltaLitres = obj.requireFiniteDouble("deltaLitres"),
          timestampMillis = obj.getLong("timestampMillis"),
          reason = obj.optString("reason", ""),
        )
      }

    val expensesArray = root.optJSONArray("expenses") ?: JSONArray()
    val expenses =
      (0 until expensesArray.length()).map { idx ->
        val obj = expensesArray.getJSONObject(idx)
        ExpenseEntity(
          id = obj.optLong("id", 0L),
          category = obj.getString("category"),
          amount = obj.requireFiniteDouble("amount").coerceAtLeast(0.0),
          paymentMethod = PaymentMethod.valueOf(obj.getString("paymentMethod")),
          dateMillis = obj.getLong("dateMillis"),
          description = obj.optString("description", ""),
        )
      }

    val employeesArray = root.optJSONArray("employees") ?: JSONArray()
    val employees =
      (0 until employeesArray.length()).map { idx ->
        val obj = employeesArray.getJSONObject(idx)
        EmployeeEntity(
          id = obj.optLong("id", 0L),
          name = obj.getString("name"),
          phone = obj.optString("phone", ""),
          role = obj.getString("role"),
          salaryAmount = obj.requireFiniteDouble("salaryAmount").coerceAtLeast(0.0),
          salaryCycle = obj.optString("salaryCycle", "Monthly"),
          status =
            runCatching { EmployeeStatus.valueOf(obj.optString("status", "ACTIVE")) }
              .getOrDefault(EmployeeStatus.ACTIVE),
          joinedDateMillis = obj.optLong("joinedDateMillis", System.currentTimeMillis()),
          photoPath = obj.optString("photoPath", ""),
        )
      }

    val closingsArray = root.optJSONArray("closings") ?: JSONArray()
    val closings =
      (0 until closingsArray.length()).map { idx ->
        val obj = closingsArray.getJSONObject(idx)
        DailyClosingEntity(
          dateKey = obj.getString("dateKey"),
          dateMillis = obj.getLong("dateMillis"),
          petrolOpening = obj.requireFiniteDouble("petrolOpening"),
          petrolReceived = obj.requireFiniteDouble("petrolReceived"),
          petrolSold = obj.requireFiniteDouble("petrolSold"),
          petrolClosing = obj.requireFiniteDouble("petrolClosing"),
          dieselOpening = obj.requireFiniteDouble("dieselOpening"),
          dieselReceived = obj.requireFiniteDouble("dieselReceived"),
          dieselSold = obj.requireFiniteDouble("dieselSold"),
          dieselClosing = obj.requireFiniteDouble("dieselClosing"),
          totalSalesAmount = obj.requireFiniteDouble("totalSalesAmount"),
          cashSales = obj.requireFiniteDouble("cashSales"),
          upiSales = obj.requireFiniteDouble("upiSales"),
          cardSales = obj.requireFiniteDouble("cardSales"),
          creditSales = obj.requireFiniteDouble("creditSales"),
          totalExpenses = obj.requireFiniteDouble("totalExpenses"),
          closedAtMillis = obj.getLong("closedAtMillis"),
          note = obj.optString("note", ""),
        )
      }

    val marginsArray = root.optJSONArray("marginConfigs") ?: JSONArray()
    val marginConfigs =
      (0 until marginsArray.length()).map { idx ->
        val obj = marginsArray.getJSONObject(idx)
        FuelMarginEntity(
          id = obj.optLong("id", 0L),
          effectiveDateKey = obj.getString("effectiveDateKey"),
          effectiveFromMillis = obj.getLong("effectiveFromMillis"),
          petrolMarginPerLitre = obj.requireFiniteDouble("petrolMarginPerLitre").coerceAtLeast(0.0),
          dieselMarginPerLitre = obj.requireFiniteDouble("dieselMarginPerLitre").coerceAtLeast(0.0),
          updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
          note = obj.optString("note", ""),
        )
      }

    val otherIncomesArray = root.optJSONArray("otherIncomes") ?: JSONArray()
    val otherIncomes =
      (0 until otherIncomesArray.length()).map { idx ->
        val obj = otherIncomesArray.getJSONObject(idx)
        OtherIncomeEntity(
          id = obj.optLong("id", 0L),
          source = obj.getString("source"),
          amount = obj.requireFiniteDouble("amount").coerceAtLeast(0.0),
          dateMillis = obj.getLong("dateMillis"),
          note = obj.optString("note", ""),
        )
      }

    val creditRecordsArray = root.optJSONArray("creditRecords") ?: JSONArray()
    val creditRecords =
      (0 until creditRecordsArray.length()).map { idx ->
        val obj = creditRecordsArray.getJSONObject(idx)
        CreditRecordEntity(
          id = obj.optLong("id", 0L),
          personName = obj.getString("personName"),
          phoneNumber = obj.optString("phoneNumber", ""),
          creditAmount = obj.requireFiniteDouble("creditAmount").coerceAtLeast(0.0),
          creditDateMillis = obj.getLong("creditDateMillis"),
          description = obj.optString("description", ""),
          customerKey = obj.optString("customerKey", ""),
          billNumber = obj.optString("billNumber", ""),
          fuelType = obj.optString("fuelType", ""),
          quantityLitres =
            obj.optDouble("quantityLitres", 0.0)
              .let { if (it.isFinite() && it >= 0.0) it else 0.0 },
          vehicleNumber = obj.optString("vehicleNumber", ""),
          notes = obj.optString("notes", ""),
          createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
        )
      }

    val creditPaymentsArray = root.optJSONArray("creditPayments") ?: JSONArray()
    val creditPayments =
      (0 until creditPaymentsArray.length()).map { idx ->
        val obj = creditPaymentsArray.getJSONObject(idx)
        CreditPaymentEntity(
          id = obj.optLong("id", 0L),
          creditRecordId = obj.getLong("creditRecordId"),
          amountPaid = obj.requireFiniteDouble("amountPaid").coerceAtLeast(0.0),
          paymentDateMillis = obj.getLong("paymentDateMillis"),
          note = obj.optString("note", ""),
        )
      }

    return BackupPayload(
      settings = settings,
      tanks = tanks,
      sales = sales,
      deliveries = deliveries,
      adjustments = adjustments,
      expenses = expenses,
      employees = employees,
      closings = closings,
      marginConfigs = marginConfigs,
      otherIncomes = otherIncomes,
      creditRecords = creditRecords,
      creditPayments = creditPayments,
      legacyTankTypesWithoutOpeningStock = legacyTankTypesWithoutOpeningStock,
    )
  }

  private fun JSONObject.requireFiniteDouble(key: String): Double {
    val value = getDouble(key)
    require(value.isFinite()) { "Invalid numeric value for $key" }
    return value
  }
}
