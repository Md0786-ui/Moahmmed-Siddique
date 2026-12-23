package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class StockTxType(val label: String, val shortCode: String) {
  OPENING("Opening Stock", "OPEN"),
  ADD("Katta In (+)", "KATTA+"),
  MINUS("Katta Out (-)", "KATTA-"),
  PUDA_ADD("Puda In (+)", "PUDA+"),
  PUDA_OUT("Puda Out (-)", "PUDA-"),
  ADJUST("Stock Audit", "ADJ");

  companion object {
    fun fromRaw(raw: String): StockTxType {
      return entries.firstOrNull { it.name == raw } ?: ADD
    }
  }
}

@Keep
@IgnoreExtraProperties
data class StockItem(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val nameLower: String = "",
  val bagWeightKg: Double = 30.0,
  val totalKg: Double = 0.0,
  val pudaCount: Long = 0L,
  val pudaWeightKg: Double = 0.0,
  val unitLabel: String = "Katta",
  val notes: String = "",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  fun pudaTotalKg(): Double =
    if (pudaCount != 0L && pudaWeightKg > 0.0) {
      com.example.domain.StockMath.roundWeight(pudaCount * pudaWeightKg)
    } else 0.0

  fun combinedTotalKg(): Double =
    com.example.domain.StockMath.roundWeight(totalKg + pudaTotalKg())
}

@Keep
@IgnoreExtraProperties
data class StockTransaction(
  @DocumentId val id: String = "",
  val userId: String = "",
  val itemId: String = "",
  val itemName: String = "",
  val itemNameLower: String = "",
  val txType: String = StockTxType.ADD.name,
  val bagWeightKg: Double = 30.0,
  val deltaKg: Double = 0.0,
  val inputNotation: String = "",
  val pudaCount: Long = 0L,
  val pudaWeightKg: Double = 0.0,
  val balanceAfterKg: Double = 0.0,
  val balanceAfterNotation: String = "",
  val remarks: String = "",
  val entryYear: Long = 2026L,
  val entryEpochMs: Long = 0L,
  val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
