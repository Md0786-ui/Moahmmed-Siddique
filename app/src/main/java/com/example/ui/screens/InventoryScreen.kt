package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import com.example.data.model.UiState
import com.example.domain.StockMath
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NavyInk
import com.example.ui.theme.RoyalSlate
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
  itemsState: UiState<List<StockItem>>,
  transactionsState: UiState<List<StockTransaction>>,
  searchQuery: String,
  activeEntryDateMs: Long?,
  onActiveEntryDateChange: (Long?) -> Unit,
  onSearchChange: (String) -> Unit,
  onAddNewItem: () -> Unit,
  onAddKatta: (StockItem) -> Unit,
  onMinusKatta: (StockItem) -> Unit,
  onAddPuda: (StockItem) -> Unit,
  onMinusPuda: (StockItem) -> Unit,
  onEditItem: (StockItem) -> Unit,
  onInspectLedger: (StockItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val allItems = (itemsState as? UiState.Success)?.data ?: emptyList()
  val allTx = (transactionsState as? UiState.Success)?.data ?: emptyList()
  val query = searchQuery.trim().lowercase()
  val filteredItems =
    if (query.isEmpty()) allItems
    else allItems.filter { it.nameLower.contains(query) || it.notes.lowercase().contains(query) }

  val totalGodownKg = allItems.sumOf { it.combinedTotalKg() }
  val totalKattaCount =
    allItems.sumOf { item ->
      if (item.bagWeightKg <= 1.0) 0 else StockMath.decomposeTotalKg(item.totalKg, item.bagWeightKg).bags
    }
  val totalPudaCount = allItems.sumOf { it.pudaCount }
  var showEntryDatePicker by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 800.dp).fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        OfficialSummaryBanner(
          itemCount = allItems.size,
          totalGodownKg = totalGodownKg,
          totalKattaCount = totalKattaCount,
          totalPudaCount = totalPudaCount,
          ledgerEntryCount = allTx.size,
          activeEntryDateMs = activeEntryDateMs,
          onAddNewItem = onAddNewItem,
          onPickEntryDate = { showEntryDatePicker = true },
          onResetEntryDate = { onActiveEntryDateChange(null) },
        )
      }

      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text("Search commodity (e.g. Badam, Chana Dal)...") },
          leadingIcon = {
            Icon(
              Icons.Filled.Search,
              contentDescription = "Search",
              tint = MaterialTheme.colorScheme.primary,
            )
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("inventory_search_input"),
        )
      }

      when (itemsState) {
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
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = itemsState.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        }
        is UiState.Success -> {
          if (filteredItems.isEmpty()) {
            item {
              EmptyStockStateCard(
                hasSearch = query.isNotEmpty(),
                onAddNewItem = onAddNewItem,
              )
            }
          } else {
            items(filteredItems, key = { it.id }) { item ->
              StockItemCard(
                item = item,
                onAddKatta = { onAddKatta(item) },
                onMinusKatta = { onMinusKatta(item) },
                onAddPuda = { onAddPuda(item) },
                onMinusPuda = { onMinusPuda(item) },
                onEditItem = { onEditItem(item) },
                onInspectLedger = { onInspectLedger(item) },
              )
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(76.dp)) }
    }
  }

  if (showEntryDatePicker) {
    val initialUtcMillis =
      remember(activeEntryDateMs) {
        dashboardLocalToUtcMidnight(activeEntryDateMs ?: System.currentTimeMillis())
      }
    val datePickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = initialUtcMillis,
        yearRange = 2025..2036,
        selectableDates =
          object : SelectableDates {
            override fun isSelectableYear(year: Int): Boolean = year in 2025..2036
          },
      )
    DatePickerDialog(
      onDismissRequest = { showEntryDatePicker = false },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (activeEntryDateMs != null) {
            TextButton(
              onClick = {
                onActiveEntryDateChange(null)
                showEntryDatePicker = false
              }
            ) {
              Text("Reset Today")
            }
          }
          TextButton(
            onClick = {
              datePickerState.selectedDateMillis?.let { utcMs ->
                onActiveEntryDateChange(dashboardUtcToLocalDayStart(utcMs))
              }
              showEntryDatePicker = false
            }
          ) {
            Text("OK")
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showEntryDatePicker = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }
}

@Composable
private fun OfficialSummaryBanner(
  itemCount: Int,
  totalGodownKg: Double,
  totalKattaCount: Int,
  totalPudaCount: Long,
  ledgerEntryCount: Int,
  activeEntryDateMs: Long?,
  onAddNewItem: () -> Unit,
  onPickEntryDate: () -> Unit,
  onResetEntryDate: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(22.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.linearGradient(listOf(NavyInk, RoyalSlate)))
    ) {
      Column(modifier = Modifier.padding(20.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Filled.Verified,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "TOTAL GODOWN STOCK",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.82f),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "${StockMath.formatKg(totalGodownKg)} kg",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.headlineLarge,
              color = Color.White,
            )
            Text(
              text = "Katta + Puda Combined Balance",
              style = MaterialTheme.typography.labelMedium,
              color = Color.White.copy(alpha = 0.68f),
            )
          }

          Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = onAddNewItem,
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor = MaterialTheme.colorScheme.secondary,
                  contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("banner_add_item_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add Item", fontWeight = FontWeight.Bold)
            }

            Surface(
              onClick = onPickEntryDate,
              shape = RoundedCornerShape(12.dp),
              color =
                if (activeEntryDateMs != null) MaterialTheme.colorScheme.secondaryContainer
                else Color.White.copy(alpha = 0.14f),
              border =
                BorderStroke(
                  1.dp,
                  if (activeEntryDateMs != null) MaterialTheme.colorScheme.secondary
                  else Color.White.copy(alpha = 0.35f),
                ),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("dashboard_pick_date_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.CalendarMonth,
                  contentDescription = "Pick entry date",
                  tint =
                    if (activeEntryDateMs != null) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text =
                    if (activeEntryDateMs != null) StockMath.formatDateOnly(activeEntryDateMs)
                    else "Pick Date",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (activeEntryDateMs != null) MaterialTheme.colorScheme.onSecondaryContainer
                    else Color.White,
                )
                if (activeEntryDateMs != null) {
                  Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Edit date",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }

        if (activeEntryDateMs != null) {
          Spacer(modifier = Modifier.height(12.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text =
                  "Locked Date: ${StockMath.formatDateOnly(activeEntryDateMs)} • Sab entries isi date mein jayengi",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              Surface(
                onClick = onResetEntryDate,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondary,
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .testTag("dashboard_reset_date_button"),
              ) {
                Text(
                  text = "Reset",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSecondary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color.White.copy(alpha = 0.1f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            SummaryStatPill(label = "Items", value = "$itemCount")
            SummaryStatPill(label = "Katte", value = "$totalKattaCount")
            SummaryStatPill(label = "Pude", value = "$totalPudaCount")
            SummaryStatPill(label = "Entries", value = "$ledgerEntryCount")
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryStatPill(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = Color.White,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = Color.White.copy(alpha = 0.72f),
    )
  }
}

@Composable
private fun StockItemCard(
  item: StockItem,
  onAddKatta: () -> Unit,
  onMinusKatta: () -> Unit,
  onAddPuda: () -> Unit,
  onMinusPuda: () -> Unit,
  onEditItem: () -> Unit,
  onInspectLedger: () -> Unit,
) {
  val kattaBreakdown = StockMath.decomposeTotalKg(item.totalKg, item.bagWeightKg)
  val pudaKg = item.pudaTotalKg()
  val combinedKg = item.combinedTotalKg()

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth().testTag("stock_card_${item.nameLower}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Header Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  Icons.Filled.Scale,
                  contentDescription = null,
                  modifier = Modifier.size(13.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text =
                    if (item.bagWeightKg <= 1.0) "Custom Total Weight"
                    else "1 Katta = ${StockMath.formatKg(item.bagWeightKg)} kg",
                  fontFamily = JetBrainsMonoFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
            if (item.notes.isNotBlank()) {
              Text(
                text = item.notes,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Row {
          IconButton(
            onClick = onInspectLedger,
            modifier = Modifier.testTag("card_ledger_btn_${item.nameLower}"),
          ) {
            Icon(
              Icons.Filled.History,
              contentDescription = "View date and time ledger",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = onEditItem,
            modifier = Modifier.testTag("card_edit_btn_${item.nameLower}"),
          ) {
            Icon(
              Icons.Filled.Edit,
              contentDescription = "Edit item",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // TWO SEPARATE STOCK COMPARTMENTS: KATTA (LEFT) & PUDA (RIGHT)
      val isKattaNegative = item.totalKg < -1e-6
      val isPudaNegative = item.pudaCount < 0L
      val isCombinedNegative = combinedKg < -1e-6

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // 1. KATTA COMPARTMENT
        Surface(
          shape = RoundedCornerShape(14.dp),
          color =
            if (isKattaNegative) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          border =
            BorderStroke(
              1.dp,
              if (isKattaNegative) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            ),
          modifier = Modifier.weight(1f),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val isCustomWeightMode = item.bagWeightKg <= 1.0
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isCustomWeightMode) "WEIGHT STOCK" else "KATTA STOCK",
                style = MaterialTheme.typography.labelMedium,
                color =
                  if (isKattaNegative) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
              if (isKattaNegative) {
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = MaterialTheme.colorScheme.error,
                ) {
                  Text(
                    text = "MINUS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onError,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
            }
            Text(
              text =
                if (isCustomWeightMode) "${StockMath.formatKg(item.totalKg)} kg"
                else kattaBreakdown.notation,
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.headlineMedium,
              color =
                if (isKattaNegative) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                if (isCustomWeightMode) "Apne hisab se\ntotal weight mode"
                else "${kattaBreakdown.readableSummary()}\n(${StockMath.formatKg(item.totalKg)} kg)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(2.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Button(
                onClick = onAddKatta,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                  ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_add_katta_${item.nameLower}"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Katta", modifier = Modifier.size(16.dp))
                Text("+", style = MaterialTheme.typography.labelLarge)
              }
              OutlinedButton(
                onClick = onMinusKatta,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors =
                  ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_minus_katta_${item.nameLower}"),
              ) {
                Icon(Icons.Filled.Remove, contentDescription = "Minus Katta", modifier = Modifier.size(16.dp))
                Text("-", style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }

        // 2. SEPARATE PUDA COMPARTMENT
        Surface(
          shape = RoundedCornerShape(14.dp),
          color =
            if (isPudaNegative) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          border =
            BorderStroke(
              1.dp,
              if (isPudaNegative) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f),
            ),
          modifier = Modifier.weight(1f),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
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
                  Icons.Filled.ShoppingBag,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp),
                  tint =
                    if (isPudaNegative) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "PUDA STOCK",
                  style = MaterialTheme.typography.labelMedium,
                  color =
                    if (isPudaNegative) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                  fontWeight = FontWeight.Bold,
                )
              }
              if (isPudaNegative) {
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = MaterialTheme.colorScheme.error,
                ) {
                  Text(
                    text = "MINUS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onError,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
            }

            Text(
              text = "${item.pudaCount} Pude",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.headlineMedium,
              color =
                if (isPudaNegative) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSecondaryContainer,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )

            Text(
              text =
                if (item.pudaWeightKg > 0.0)
                  "1 Puda = ${StockMath.formatKg(item.pudaWeightKg)} kg\n(${StockMath.formatKg(pudaKg)} kg)"
                else "Separate packet\n(Not added yet)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(2.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Button(
                onClick = onAddPuda,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                  ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_add_puda_${item.nameLower}"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Puda", modifier = Modifier.size(16.dp))
                Text("+", style = MaterialTheme.typography.labelLarge)
              }
              OutlinedButton(
                onClick = onMinusPuda,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors =
                  ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_minus_puda_${item.nameLower}"),
              ) {
                Icon(Icons.Filled.Remove, contentDescription = "Minus Puda", modifier = Modifier.size(16.dp))
                Text("-", style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Total Item Weight (Katta + Puda)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "${StockMath.formatKg(combinedKg)} kg",
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color =
            if (isCombinedNegative) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun EmptyStockStateCard(hasSearch: Boolean, onAddNewItem: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.Inventory2,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(34.dp),
          )
        }
      }
      Text(
        text =
          if (hasSearch) "No matching commodity found"
          else "Your Tabani Digital Stock register is empty",
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text =
          if (hasSearch) "Try searching another commodity name like Badam or Chana Dal."
          else "Tap Add Item to add Katta stock and Puda stock separately.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!hasSearch) {
        Button(onClick = onAddNewItem) {
          Icon(Icons.Filled.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add First Item")
        }
      }
    }
  }
}

private fun dashboardLocalToUtcMidnight(localEpochMs: Long): Long {
  val localCal = Calendar.getInstance().apply { timeInMillis = localEpochMs }
  val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(
      localCal.get(Calendar.YEAR),
      localCal.get(Calendar.MONTH),
      localCal.get(Calendar.DAY_OF_MONTH),
    )
  }
  return utcCal.timeInMillis
}

private fun dashboardUtcToLocalDayStart(utcMillis: Long): Long {
  val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
  val localCal = Calendar.getInstance().apply {
    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }
  return localCal.timeInMillis
}
