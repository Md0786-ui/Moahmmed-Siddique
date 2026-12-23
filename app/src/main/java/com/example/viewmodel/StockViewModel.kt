package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.data.model.UiState
import com.example.data.repository.StockRepository
import com.example.domain.StockMath
import com.example.util.BackupExporter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StockViewModel(
  private val repository: StockRepository,
  private val currentUserId: String,
) : ViewModel() {

  companion object {
    private const val TAG = "StockViewModel"
    private const val STOP_TIMEOUT_MILLIS = 5000L
    val BACKUP_YEARS: List<Long> = (2025L..2036L).toList()
  }

  val itemsState: StateFlow<UiState<List<StockItem>>> =
    repository
      .observeStockItems(currentUserId)
      .map<List<StockItem>, UiState<List<StockItem>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing stock items", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load stock items"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val transactionsState: StateFlow<UiState<List<StockTransaction>>> =
    repository
      .observeTransactions(currentUserId)
      .map<List<StockTransaction>, UiState<List<StockTransaction>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing transactions", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load ledger entries"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  private val _searchQuery = MutableStateFlow("")
  val searchQuery = _searchQuery.asStateFlow()

  private val _selectedYear = MutableStateFlow<Long?>(null)
  val selectedYear = _selectedYear.asStateFlow()

  private val _selectedTypeFilter = MutableStateFlow<StockTxType?>(null)
  val selectedTypeFilter = _selectedTypeFilter.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy = _isBusy.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage = _statusMessage.asStateFlow()

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setSelectedYear(year: Long?) {
    _selectedYear.value = year
  }

  fun setSelectedTypeFilter(type: StockTxType?) {
    _selectedTypeFilter.value = type
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun createStockItem(
    name: String,
    bagWeightKg: Double,
    initialTotalKg: Double,
    initialNotation: String,
    initialPudaCount: Long,
    initialPudaWeightKg: Double,
    notes: String,
    entryEpochMs: Long,
    entryYearOverride: Long?,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.createStockItem(
          name = name,
          bagWeightKg = bagWeightKg,
          initialTotalKg = initialTotalKg,
          initialNotation = initialNotation,
          initialPudaCount = initialPudaCount,
          initialPudaWeightKg = initialPudaWeightKg,
          notes = notes,
          entryEpochMs = entryEpochMs,
          entryYearOverride = entryYearOverride,
        )
      _isBusy.value = false
      result
        .onSuccess {
          val totalCombined = initialTotalKg + (initialPudaCount * initialPudaWeightKg)
          _statusMessage.value = "$name added (${StockMath.formatKg(totalCombined)} kg total)"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to add stock item"
        }
    }
  }

  fun recordAddKatta(
    item: StockItem,
    addedKg: Double,
    notation: String,
    remarks: String,
    entryEpochMs: Long,
    entryYearOverride: Long?,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.recordKattaMovement(
          item = item,
          txType = StockTxType.ADD,
          deltaKg = addedKg,
          inputNotation = notation,
          remarks = remarks,
          entryEpochMs = entryEpochMs,
          entryYearOverride = entryYearOverride,
        )
      _isBusy.value = false
      result
        .onSuccess {
          _statusMessage.value = "+${StockMath.formatKg(addedKg)} kg added to ${item.name} Katta"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to add Katta stock"
        }
    }
  }

  fun recordMinusKatta(
    item: StockItem,
    minusKg: Double,
    notation: String,
    remarks: String,
    entryEpochMs: Long,
    entryYearOverride: Long?,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.recordKattaMovement(
          item = item,
          txType = StockTxType.MINUS,
          deltaKg = -minusKg,
          inputNotation = notation,
          remarks = remarks,
          entryEpochMs = entryEpochMs,
          entryYearOverride = entryYearOverride,
        )
      _isBusy.value = false
      result
        .onSuccess {
          val after = StockMath.decomposeTotalKg(item.totalKg - minusKg, item.bagWeightKg)
          _statusMessage.value =
            "-${StockMath.formatKg(minusKg)} kg Katta deducted • Left: ${after.notation} (${StockMath.formatKg(after.totalKg)} kg)"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to minus Katta stock"
        }
    }
  }

  fun recordAdjustKatta(
    item: StockItem,
    signedDeltaKg: Double,
    notation: String,
    remarks: String,
    entryEpochMs: Long,
    entryYearOverride: Long?,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.recordKattaMovement(
          item = item,
          txType = StockTxType.ADJUST,
          deltaKg = signedDeltaKg,
          inputNotation = notation,
          remarks = remarks,
          entryEpochMs = entryEpochMs,
          entryYearOverride = entryYearOverride,
        )
      _isBusy.value = false
      result
        .onSuccess {
          val newTotal = StockMath.roundWeight(item.totalKg + signedDeltaKg)
          _statusMessage.value =
            "${item.name} total weight set to ${StockMath.formatKg(newTotal)} kg"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to update total weight"
        }
    }
  }

  fun recordPudaMovement(
    item: StockItem,
    isAddition: Boolean,
    pudaCountDelta: Long,
    pudaWeightKg: Double,
    remarks: String,
    entryEpochMs: Long,
    entryYearOverride: Long?,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.recordPudaMovement(
          item = item,
          isAddition = isAddition,
          pudaCountDelta = pudaCountDelta,
          pudaWeightKg = pudaWeightKg,
          remarks = remarks,
          entryEpochMs = entryEpochMs,
          entryYearOverride = entryYearOverride,
        )
      _isBusy.value = false
      result
        .onSuccess {
          val newCount =
            if (isAddition) item.pudaCount + pudaCountDelta else item.pudaCount - pudaCountDelta
          val actionWord = if (isAddition) "added" else "minus"
          _statusMessage.value =
            "$pudaCountDelta Pude $actionWord (${StockMath.formatKg(pudaCountDelta * pudaWeightKg)} kg) • Puda left: $newCount"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to update Puda stock"
        }
    }
  }

  fun updateItemDetails(
    itemId: String,
    name: String,
    bagWeightKg: Double,
    pudaWeightKg: Double,
    notes: String,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val result =
        repository.updateItemDetails(itemId, name, bagWeightKg, pudaWeightKg, notes)
      _isBusy.value = false
      result
        .onSuccess {
          _statusMessage.value = "$name updated"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to update item"
        }
    }
  }

  fun deleteItem(item: StockItem, onSuccess: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val result = repository.deleteStockItemWithHistory(item.id)
      _isBusy.value = false
      result
        .onSuccess {
          _statusMessage.value = "${item.name} removed from register"
          onSuccess()
        }
        .onFailure { e ->
          _statusMessage.value = e.localizedMessage ?: "Failed to delete item"
        }
    }
  }

  fun restoreFromBackupJson(jsonContent: String) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val archive = BackupExporter.parseBackup(jsonContent)
        if (archive.items.isEmpty() && archive.transactions.isEmpty()) {
          _statusMessage.value = "Backup file contains no stock records."
        } else {
          val res = repository.restoreBackup(archive.items, archive.transactions)
          res
            .onSuccess { restored ->
              _statusMessage.value = "Restored $restored records (2025–2036 archive synced)"
            }
            .onFailure { e ->
              _statusMessage.value = e.localizedMessage ?: "Backup restore failed"
            }
        }
      } catch (e: Exception) {
        _statusMessage.value = "Invalid backup file: ${e.localizedMessage ?: "parse error"}"
      } finally {
        _isBusy.value = false
      }
    }
  }
}
