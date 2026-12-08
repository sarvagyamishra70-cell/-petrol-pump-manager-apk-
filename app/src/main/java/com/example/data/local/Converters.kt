package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.EmployeeStatus
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.SyncState
import com.example.data.model.ThemeMode

class Converters {
  @TypeConverter fun fromFuelType(value: FuelType): String = value.name

  @TypeConverter
  fun toFuelType(value: String): FuelType =
    FuelType.entries.firstOrNull { it.name == value } ?: FuelType.PETROL

  @TypeConverter fun fromPaymentMethod(value: PaymentMethod): String = value.name

  @TypeConverter
  fun toPaymentMethod(value: String): PaymentMethod =
    PaymentMethod.entries.firstOrNull { it.name == value } ?: PaymentMethod.CASH

  @TypeConverter fun fromEmployeeStatus(value: EmployeeStatus): String = value.name

  @TypeConverter
  fun toEmployeeStatus(value: String): EmployeeStatus =
    EmployeeStatus.entries.firstOrNull { it.name == value } ?: EmployeeStatus.ACTIVE

  @TypeConverter fun fromThemeMode(value: ThemeMode): String = value.name

  @TypeConverter
  fun toThemeMode(value: String): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == value } ?: ThemeMode.SYSTEM

  @TypeConverter fun fromSyncState(value: SyncState): String = value.name

  @TypeConverter
  fun toSyncState(value: String): SyncState =
    SyncState.entries.firstOrNull { it.name == value } ?: SyncState.LOCAL_ONLY
}
