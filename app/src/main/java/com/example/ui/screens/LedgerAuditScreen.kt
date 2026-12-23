package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.data.model.UiState
import com.example.domain.StockMath
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.StockViewModel
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerAuditScreen(
  transactionsState: UiState<List<StockTransaction>>,
  searchQuery: String,
  selectedYear: Long?,
  selectedType: StockTxType?,
  onSearchChange: (String) -> Unit,
  onYearSelected: (Long?) -> Unit,
  onTypeSelected: (StockTxType?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val allTx = (transactionsState as? UiState.Success)?.data ?: emptyList()
  val query = searchQuery.trim().lowercase()

  val todayStartMs = remember { ledgerDayStartMs(System.currentTimeMillis()) }
  var selectedDateStartMs by remember { mutableStateOf<Long?>(null) }
  var showDateFilterPicker by remember { mutableStateOf(false) }

  val filteredTx =
    allTx.filter { tx ->
      val matchesQuery =
        query.isEmpty() ||
          tx.itemNameLower.contains(query) ||
          tx.remarks.lowercase().contains(query) ||
          tx.inputNotation.lowercase().contains(query)
      val matchesYear = selectedYear == null || tx.entryYear == selectedYear
      val matchesType = selectedType == null || StockTxType.fromRaw(tx.txType) == selectedType
      val matchesDate =
        selectedDateStartMs == null || ledgerDayStartMs(tx.entryEpochMs) == selectedDateStartMs
      matchesQuery && matchesYear && matchesType && matchesDate
    }

  val totalIn = filteredTx.filter { it.deltaKg > 0 }.sumOf { it.deltaKg }
  val totalOut = filteredTx.filter { it.deltaKg < 0 }.sumOf { -it.deltaKg }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Text(
          text = "Stock Audit Ledger (Stock Milana)",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Search any commodity to inspect date, time, katta/puda entries, and balance.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text("Search item (e.g. Chana Dal, Badam)...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search ledger") },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("ledger_search_input"),
        )
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedDateStartMs == null,
              onClick = { selectedDateStartMs = null },
              label = { Text("All Dates") },
              modifier = Modifier.testTag("ledger_filter_all_dates"),
            )
          }
          item {
            FilterChip(
              selected = selectedDateStartMs == todayStartMs,
              onClick = {
                selectedDateStartMs = if (selectedDateStartMs == todayStartMs) null else todayStartMs
              },
              label = { Text("Aaj (Today)") },
              modifier = Modifier.testTag("ledger_filter_today"),
            )
          }
          item {
            val isCustomDate =
              selectedDateStartMs != null && selectedDateStartMs != todayStartMs
            FilterChip(
              selected = isCustomDate,
              onClick = { showDateFilterPicker = true },
              label = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                  Text(
                    if (isCustomDate) StockMath.formatDateOnly(selectedDateStartMs!!)
                    else "Pick Date"
                  )
                }
              },
              modifier = Modifier.testTag("ledger_filter_pick_date"),
            )
          }
        }
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedYear == null,
              onClick = { onYearSelected(null) },
              label = { Text("All 2025–2036") },
            )
          }
          items(StockViewModel.BACKUP_YEARS) { year ->
            FilterChip(
              selected = selectedYear == year,
              onClick = { onYearSelected(if (selectedYear == year) null else year) },
              label = { Text("$year") },
            )
          }
        }
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedType == null,
              onClick = { onTypeSelected(null) },
              label = { Text("All Types") },
            )
          }
          items(
            listOf(
              StockTxType.ADD,
              StockTxType.MINUS,
              StockTxType.PUDA_ADD,
              StockTxType.PUDA_OUT,
              StockTxType.OPENING,
            )
          ) { type ->
            FilterChip(
              selected = selectedType == type,
              onClick = { onTypeSelected(if (selectedType == type) null else type) },
              label = { Text(type.label) },
            )
          }
        }
      }

      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text("Entries", style = MaterialTheme.typography.labelMedium)
              Text(
                "${filteredTx.size}",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("Total In (+)", style = MaterialTheme.typography.labelMedium)
              Text(
                "+${StockMath.formatKg(totalIn)} kg",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Total Out (-)", style = MaterialTheme.typography.labelMedium)
              Text(
                "-${StockMath.formatKg(totalOut)} kg",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }

      when (transactionsState) {
        is UiState.Loading -> {
          item {
            Box(
              modifier = Modifier.fillMaxWidth().padding(40.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
        }
        is UiState.Error -> {
          item {
            Text(
              text = transactionsState.message,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
        is UiState.Success -> {
          if (filteredTx.isEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(28.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    Icons.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                  )
                  Text("No ledger movements match this filter", style = MaterialTheme.typography.titleMedium)
                }
              }
            }
          } else {
            items(filteredTx, key = { it.id }) { tx ->
              LedgerTransactionRowCard(tx = tx)
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }

  if (showDateFilterPicker) {
    val initUtc = remember(selectedDateStartMs) {
      val base = selectedDateStartMs ?: todayStartMs
      val local = Calendar.getInstance().apply { timeInMillis = base }
      Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
      }.timeInMillis
    }
    val pickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = initUtc,
        yearRange = 2025..2036,
        selectableDates =
          object : SelectableDates {
            override fun isSelectableYear(year: Int): Boolean = year in 2025..2036
          },
      )
    DatePickerDialog(
      onDismissRequest = { showDateFilterPicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { utcMs ->
              val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
              val local = Calendar.getInstance().apply {
                set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
              }
              selectedDateStartMs = local.timeInMillis
            }
            showDateFilterPicker = false
          }
        ) {
          Text("OK")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDateFilterPicker = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
private fun LedgerTransactionRowCard(
  tx: StockTransaction,
) {
  val txType = StockTxType.fromRaw(tx.txType)
  val isCredit = tx.deltaKg >= 0
  val badgeColor =
    when (txType) {
      StockTxType.OPENING, StockTxType.ADD, StockTxType.PUDA_ADD ->
        MaterialTheme.colorScheme.tertiaryContainer
      StockTxType.PUDA_OUT -> MaterialTheme.colorScheme.secondaryContainer
      StockTxType.MINUS, StockTxType.ADJUST -> MaterialTheme.colorScheme.errorContainer
    }
  val deltaColor =
    if (isCredit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(shape = RoundedCornerShape(6.dp), color = badgeColor) {
            Text(
              text = txType.shortCode,
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
          Text(
            text = tx.itemName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Text(
          text =
            if (isCredit) "+${StockMath.formatKg(tx.deltaKg)} kg"
            else "-${StockMath.formatKg(-tx.deltaKg)} kg",
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = deltaColor,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            Icons.Filled.AccessTime,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = StockMath.formatDateTime(tx.entryEpochMs),
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Text(
          text = "Entry: ${tx.inputNotation}",
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = tx.remarks.ifBlank { "1 Katta = ${StockMath.formatKg(tx.bagWeightKg)} kg" },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        val isBalNegative = tx.balanceAfterKg < -1e-6
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            if (isBalNegative) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Text(
            text =
              "Bal: ${tx.balanceAfterNotation} (${StockMath.formatKg(tx.balanceAfterKg)} kg)",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (isBalNegative) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

private fun ledgerDayStartMs(epochMs: Long): Long {
  val cal = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }
  return cal.timeInMillis
}
