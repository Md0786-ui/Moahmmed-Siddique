package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.biometric.BiometricManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import com.example.data.model.UiState
import com.example.domain.StockMath
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.BackupExporter
import com.example.util.BiometricAuthHelper
import com.example.util.BiometricAuthHelper.findFragmentActivity
import com.example.util.BiometricAvailability
import com.example.util.GeneratedPdfResult
import com.example.util.PdfStatementGenerator
import com.example.util.RewardedAdManager
import com.example.util.ShopLogoStorage
import com.example.viewmodel.StockViewModel
import java.io.FileInputStream
import java.util.Calendar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfStatementScreen(
  businessName: String,
  userEmail: String,
  itemsState: UiState<List<StockItem>>,
  transactionsState: UiState<List<StockTransaction>>,
  onMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val allItems = (itemsState as? UiState.Success)?.data ?: emptyList()
  val allTx = (transactionsState as? UiState.Success)?.data ?: emptyList()

  var selectedItemId by remember { mutableStateOf<String?>(null) }
  var selectedYear by remember { mutableStateOf<Long?>(null) }
  var selectedDateFilter by remember { mutableStateOf<String>("ALL") }
  var dropdownExpanded by remember { mutableStateOf(false) }
  var generatedPdf by remember { mutableStateOf<GeneratedPdfResult?>(null) }

  val todayStartMs = remember { statementDayStartMs(System.currentTimeMillis()) }

  val selectedItem = allItems.firstOrNull { it.id == selectedItemId }
  val scopedItems = if (selectedItem == null) allItems else listOf(selectedItem)
  val scopedTx =
    allTx.filter { tx ->
      val itemMatch = selectedItemId == null || tx.itemId == selectedItemId
      val yearMatch = selectedYear == null || tx.entryYear == selectedYear
      val dateMatch =
        when (selectedDateFilter) {
          "TODAY" -> statementDayStartMs(tx.entryEpochMs) == todayStartMs
          else -> true
        }
      itemMatch && yearMatch && dateMatch
    }

  val savePdfLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
      val currentPdf = generatedPdf
      if (destUri != null && currentPdf != null) {
        try {
          context.contentResolver.openOutputStream(destUri)?.use { out ->
            FileInputStream(currentPdf.file).use { input -> input.copyTo(out) }
          }
          onMessage("PDF Statement saved successfully")
        } catch (e: Exception) {
          onMessage("Failed to save PDF: ${e.localizedMessage}")
        }
      }
    }

  val totalIn = scopedTx.filter { it.deltaKg > 0 }.sumOf { it.deltaKg }
  val totalOut = scopedTx.filter { it.deltaKg < 0 }.sumOf { -it.deltaKg }
  val closingKg = scopedItems.sumOf { it.combinedTotalKg() }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text(
          text = "Bank-Style Stock Statement (PDF)",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Generate an official passbook-format statement with date, time, credit (+), debit (-), and closing balance.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ExposedDropdownMenuBox(
              expanded = dropdownExpanded,
              onExpandedChange = { dropdownExpanded = !dropdownExpanded },
            ) {
              OutlinedTextField(
                value = selectedItem?.name ?: "All Commodities (${allItems.size})",
                onValueChange = {},
                readOnly = true,
                label = { Text("Statement Commodity Scope") },
                trailingIcon = {
                  ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                },
                modifier =
                  Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
              )
              ExposedDropdownMenu(
                expanded = dropdownExpanded,
                onDismissRequest = { dropdownExpanded = false },
              ) {
                DropdownMenuItem(
                  text = { Text("All Commodities (${allItems.size})") },
                  onClick = {
                    selectedItemId = null
                    dropdownExpanded = false
                  },
                )
                allItems.forEach { item ->
                  val kattaStr =
                    if (item.bagWeightKg <= 1.0) "${StockMath.formatKg(item.totalKg)} kg"
                    else StockMath.decomposeTotalKg(item.totalKg, item.bagWeightKg).notation
                  val pudaStr = if (item.pudaCount != 0L) " + ${item.pudaCount}P" else ""
                  DropdownMenuItem(
                    text = {
                      Text("${item.name} ($kattaStr$pudaStr)")
                    },
                    onClick = {
                      selectedItemId = item.id
                      dropdownExpanded = false
                    },
                  )
                }
              }
            }

            Text(
              text = "Statement Year (2025–2036 Archive)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = selectedYear == null,
                  onClick = { selectedYear = null },
                  label = { Text("All 2025–36") },
                )
              }
              items(StockViewModel.BACKUP_YEARS) { year ->
                FilterChip(
                  selected = selectedYear == year,
                  onClick = { selectedYear = if (selectedYear == year) null else year },
                  label = { Text("$year") },
                )
              }
            }

            Text(
              text = "Date Filter (All / Aaj)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = selectedDateFilter == "ALL",
                  onClick = { selectedDateFilter = "ALL" },
                  label = { Text("All Dates") },
                )
              }
              item {
                FilterChip(
                  selected = selectedDateFilter == "TODAY",
                  onClick = { selectedDateFilter = "TODAY" },
                  label = { Text("Aaj (Today)") },
                )
              }
            }

            Button(
              onClick = {
                try {
                  val basePeriod = selectedYear?.toString() ?: "Archive 2025–2036"
                  val dateSuffix =
                    when (selectedDateFilter) {
                      "TODAY" -> " • Aaj"
                      else -> ""
                    }
                  val res =
                    PdfStatementGenerator.generateBankStyleStatement(
                      context = context,
                      businessName = businessName,
                      accountHolderEmail = userEmail,
                      scopeTitle = selectedItem?.name ?: "All Commodities",
                      periodLabel = "$basePeriod$dateSuffix",
                      items = scopedItems,
                      transactions = scopedTx,
                    )
                  generatedPdf = res
                  onMessage("Official PDF ready (${res.pageCount} page${if (res.pageCount > 1) "s" else ""})")
                } catch (e: Exception) {
                  onMessage("PDF generation failed: ${e.localizedMessage}")
                }
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("generate_pdf_button"),
            ) {
              Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Generate Bank-Style PDF")
            }
          }
        }
      }

      // Live Bank Passbook Preview Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Column {
                Text(
                  text = businessName.uppercase(),
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "Statement Preview • ${selectedItem?.name ?: "All Commodities"}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            HorizontalDivider()

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text("Entries", style = MaterialTheme.typography.labelMedium)
                Text("${scopedTx.size}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
              }
              Column {
                Text("Inward (+)", style = MaterialTheme.typography.labelMedium)
                Text(
                  "+${StockMath.formatKg(totalIn)} kg",
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.tertiary,
                )
              }
              Column {
                Text("Outward (-)", style = MaterialTheme.typography.labelMedium)
                Text(
                  "-${StockMath.formatKg(totalOut)} kg",
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text("Closing", style = MaterialTheme.typography.labelMedium)
                Text(
                  "${StockMath.formatKg(closingKg)} kg",
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold,
                )
              }
            }

            if (generatedPdf != null) {
              HorizontalDivider()
              val pdfResult = generatedPdf!!
              Text(
                text = "Ready: ${pdfResult.file.name} (${pdfResult.pageCount} page)",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilledTonalButton(
                  onClick = {
                    val viewIntent =
                      Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(pdfResult.contentUri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                    runCatching { context.startActivity(viewIntent) }
                      .onFailure { onMessage("No PDF viewer installed; use Save PDF instead.") }
                  },
                  modifier = Modifier.weight(1f).testTag("open_pdf_button"),
                ) {
                  Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Open")
                }

                OutlinedButton(
                  onClick = {
                    val shareIntent =
                      Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, pdfResult.contentUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Stock Statement PDF"))
                  },
                  modifier = Modifier.weight(1f).testTag("share_pdf_button"),
                ) {
                  Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Share")
                }

                OutlinedButton(
                  onClick = { savePdfLauncher.launch(pdfResult.file.name) },
                  modifier = Modifier.weight(1f).testTag("save_pdf_button"),
                ) {
                  Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Save")
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
fun BackupSettingsScreen(
  businessName: String,
  shopLogoUpdatedAt: Long,
  userEmail: String,
  itemsState: UiState<List<StockItem>>,
  transactionsState: UiState<List<StockTransaction>>,
  appLockEnabled: Boolean,
  fingerprintEnabled: Boolean,
  onShopLogoUpdated: (Long) -> Unit,
  onBusinessNameChange: (String) -> Unit,
  onAppLockEnabledChange: (Boolean) -> Unit,
  onFingerprintEnabledChange: (Boolean) -> Unit,
  onChangePinClick: () -> Unit,
  onLockAppNow: () -> Unit,
  onSignOutClick: () -> Unit,
  onRestoreBackupJson: (String) -> Unit,
  onMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current
  val fragmentActivity = remember(context) { context.findFragmentActivity() }
  var shopNameDraft by remember(businessName) { mutableStateOf(businessName) }
  var biometricAvailability by remember(context) {
    mutableStateOf(BiometricAuthHelper.checkAvailability(context))
  }
  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        biometricAvailability = BiometricAuthHelper.checkAvailability(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  val allItems = (itemsState as? UiState.Success)?.data ?: emptyList()
  val allTx = (transactionsState as? UiState.Success)?.data ?: emptyList()

  val pickLogoLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) {
        scope.launch {
          ShopLogoStorage.saveLogoFromUri(context, uri)
            .onSuccess { updatedAt ->
              onShopLogoUpdated(updatedAt)
              onMessage("Shop logo saved! Ab app kholne par yahi logo samne aayega.")
            }
            .onFailure { err ->
              onMessage("Logo upload failed: ${err.localizedMessage ?: "Invalid image"}")
            }
        }
      }
    }

  val exportJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
      if (uri != null) {
        try {
          val json = BackupExporter.serializeBackup(businessName, allItems, allTx)
          context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
          }
          onMessage("2025–2036 JSON backup saved (${allItems.size} items, ${allTx.size} entries)")
        } catch (e: Exception) {
          onMessage("Backup export failed: ${e.localizedMessage}")
        }
      }
    }

  val importJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        try {
          val json =
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          if (!json.isNullOrBlank()) {
            onRestoreBackupJson(json)
          }
        } catch (e: Exception) {
          onMessage("Could not read backup file: ${e.localizedMessage}")
        }
      }
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.Storefront,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
              )
              Text(
                text = "Shop Logo & Name",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              ShopLogoBadge(
                logoUpdatedAt = shopLogoUpdatedAt,
                size = 76.dp,
                cornerRadius = 16.dp,
                contentDescription = "Uploaded shop logo preview",
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text =
                    if (shopLogoUpdatedAt > 0L)
                      "App kholne par aur PDF header mein yahi shop logo dikhega."
                    else "Apni shop ka logo gallery se upload karein taaki app kholne par samne aaye.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      pickLogoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                      )
                    },
                    modifier = Modifier.weight(1f).testTag("upload_shop_logo_button"),
                  ) {
                    Icon(
                      Icons.Filled.Upload,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (shopLogoUpdatedAt > 0L) "Change" else "Upload Logo")
                  }
                  if (shopLogoUpdatedAt > 0L) {
                    OutlinedButton(
                      onClick = {
                        scope.launch {
                          ShopLogoStorage.deleteLogo(context)
                          onShopLogoUpdated(0L)
                          onMessage("Shop logo removed")
                        }
                      },
                      modifier = Modifier.testTag("remove_shop_logo_button"),
                    ) {
                      Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Remove logo",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }

            HorizontalDivider()

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = shopNameDraft,
                onValueChange = { if (it.length <= 50) shopNameDraft = it },
                label = { Text("App / Shop Name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("shop_name_input"),
              )
              FilledTonalButton(
                onClick = {
                  val clean = shopNameDraft.trim()
                  if (clean.isNotEmpty()) {
                    onBusinessNameChange(clean)
                    onMessage("Shop name updated")
                  }
                },
                modifier = Modifier.testTag("save_shop_name_button"),
              ) {
                Text("Save")
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.Filled.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(34.dp),
            )
            Column {
              Text(
                text = "2025–2036 Cloud Backup Active",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Text(
                text = "Synced account: ${userEmail.ifBlank { "Google Account" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      item {
        Text(
          text = "Multi-Year Archive Vault (2025–2036)",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        val countsByYear = allTx.groupingBy { it.entryYear }.eachCount()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          StockViewModel.BACKUP_YEARS.chunked(4).forEach { rowYears ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowYears.forEach { yr ->
                val count = countsByYear[yr] ?: 0
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color =
                    if (count > 0) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.surface,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.weight(1f),
                ) {
                  Column(
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = "$yr",
                      fontFamily = JetBrainsMonoFamily,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "$count rec",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Portable Archive File Backup",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Download a local JSON archive of your 2025–2036 stock records or restore from a saved file.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = { exportJsonLauncher.launch("Digital_Stock_Backup_2025_2036.json") },
                modifier = Modifier.weight(1f).testTag("export_backup_button"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export JSON")
              }
              OutlinedButton(
                onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.weight(1f).testTag("restore_backup_button"),
              ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore")
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.Fingerprint,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
              )
              Text(
                text = "App Lock (Password & Fingerprint)",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = "Require Lock on App Open",
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text =
                    if (appLockEnabled)
                      "ON — App kholne par PIN ya Fingerprint mangega"
                    else "OFF — App seedha khulega (Password/Fingerprint hata diya gaya hai)",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = appLockEnabled,
                onCheckedChange = { checked ->
                  onAppLockEnabledChange(checked)
                  onMessage(
                    if (checked) "App Lock ON — agli baar PIN ya Fingerprint mangega"
                    else "App Lock OFF — ab app bina password khulega"
                  )
                },
                modifier = Modifier.testTag("switch_app_lock_enabled"),
              )
            }

            HorizontalDivider()

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = "Fingerprint Unlock",
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text =
                    when (biometricAvailability) {
                      BiometricAvailability.AVAILABLE ->
                        "Scan your finger to unlock Digital Stock"
                      BiometricAvailability.NONE_ENROLLED ->
                        "No fingerprint enrolled on this phone yet"
                      BiometricAvailability.NO_HARDWARE ->
                        "This device has no fingerprint sensor"
                      BiometricAvailability.UNAVAILABLE ->
                        "Fingerprint sensor currently unavailable"
                    },
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = fingerprintEnabled && biometricAvailability == BiometricAvailability.AVAILABLE,
                enabled = biometricAvailability == BiometricAvailability.AVAILABLE,
                onCheckedChange = { checked ->
                  onFingerprintEnabledChange(checked)
                  onMessage(
                    if (checked) "Fingerprint unlock enabled"
                    else "Fingerprint unlock disabled"
                  )
                },
                modifier = Modifier.testTag("switch_fingerprint_unlock"),
              )
            }

            if (biometricAvailability == BiometricAvailability.NONE_ENROLLED) {
              FilledTonalButton(
                onClick = {
                  val enrollIntent =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                      Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                        putExtra(
                          Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                          BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.BIOMETRIC_WEAK,
                        )
                      }
                    } else {
                      Intent(Settings.ACTION_SECURITY_SETTINGS)
                    }
                  runCatching { context.startActivity(enrollIntent) }
                    .onFailure { onMessage("Open Phone Settings > Security to add Fingerprint.") }
                },
                modifier = Modifier.fillMaxWidth().testTag("enroll_fingerprint_button"),
              ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Register Fingerprint in Phone Settings")
              }
            }

            HorizontalDivider()

            OutlinedButton(
              onClick = onChangePinClick,
              modifier = Modifier.fillMaxWidth().testTag("change_pin_button"),
            ) {
              Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Change App Passcode (Default: 001984)")
            }
            FilledTonalButton(
              onClick = onLockAppNow,
              modifier = Modifier.fillMaxWidth().testTag("lock_app_button"),
            ) {
              Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Lock Ledger Now")
            }
            OutlinedButton(
              onClick = onSignOutClick,
              modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Sign Out", color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }

      item {
        val adState by RewardedAdManager.uiState.collectAsStateWithLifecycle()
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(24.dp),
              )
              Text(
                text = "Rewarded Ad (Test)",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Text(
              text =
                when {
                  adState.isLoading -> "Loading Google test rewarded ad..."
                  adState.isReady ->
                    "Test ad is ready to watch. Rewards earned this session: ${adState.rewardCount}"
                  adState.lastError != null -> "Ad failed to load: ${adState.lastError}"
                  else -> "Tap Reload to fetch the Google test rewarded ad."
                },
              style = MaterialTheme.typography.bodyMedium,
              color =
                if (adState.lastError != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  val activity = fragmentActivity
                  if (activity == null) {
                    onMessage("Unable to open ad right now.")
                  } else {
                    RewardedAdManager.showAd(
                      activity = activity,
                      onMessage = onMessage,
                    )
                  }
                },
                enabled = adState.isReady,
                modifier = Modifier.weight(1f).testTag("watch_rewarded_ad_button"),
              ) {
                if (adState.isLoading) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                } else {
                  Icon(
                    Icons.Filled.PlayCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (adState.isLoading) "Loading..." else "Watch Ad")
              }
              OutlinedButton(
                onClick = { RewardedAdManager.loadAd(context) },
                enabled = !adState.isLoading,
                modifier = Modifier.testTag("reload_rewarded_ad_button"),
              ) {
                Icon(
                  Icons.Filled.Refresh,
                  contentDescription = "Reload ad",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

private fun statementDayStartMs(epochMs: Long): Long {
  val cal = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }
  return cal.timeInMillis
}
