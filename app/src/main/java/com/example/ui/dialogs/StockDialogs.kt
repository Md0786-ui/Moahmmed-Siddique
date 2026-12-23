package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.StockItem
import com.example.domain.StockMath
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.abs

private enum class AddWeightMode {
  AUTOMATIC,
  CUSTOM_TOTAL,
}

private enum class AutoSubMode {
  KATTA_LOOSE,
  BAGS_AND_KG,
}

private enum class MovementMode {
  AUTO_KATTA_LOOSE,
  AUTO_BAGS_AND_KG,
  MANUAL_DELTA_KG,
  SET_TOTAL_KG,
}

@Composable
fun AddStockItemDialog(
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    bagWeightKg: Double,
    initialTotalKg: Double,
    initialNotation: String,
    initialPudaCount: Long,
    initialPudaWeightKg: Double,
    notes: String,
  ) -> Unit,
) {
  // All fields start completely empty — no pre-filled names or numbers
  var name by remember { mutableStateOf("") }
  var weightMode by remember { mutableStateOf(AddWeightMode.AUTOMATIC) }
  var autoSubMode by remember { mutableStateOf(AutoSubMode.KATTA_LOOSE) }

  var bagWeightStr by remember { mutableStateOf("") }
  var kattaLooseStr by remember { mutableStateOf("") }
  var bagsStr by remember { mutableStateOf("") }
  var looseKgStr by remember { mutableStateOf("") }
  var customTotalKgStr by remember { mutableStateOf("") }

  // Separate Puda section (all empty)
  var pudaCountStr by remember { mutableStateOf("") }
  var pudaWeightStr by remember { mutableStateOf("") }

  var notes by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val bagWeightInput = bagWeightStr.trim().toDoubleOrNull()?.takeIf { it > 0.0 }

  val computedAuto =
    remember(weightMode, autoSubMode, kattaLooseStr, bagsStr, looseKgStr, bagWeightInput) {
      if (weightMode != AddWeightMode.AUTOMATIC || bagWeightInput == null) null
      else {
        when (autoSubMode) {
          AutoSubMode.KATTA_LOOSE -> {
            if (kattaLooseStr.isBlank()) StockMath.decomposeTotalKg(0.0, bagWeightInput)
            else StockMath.parseKattaLoose(kattaLooseStr, bagWeightInput)
          }
          AutoSubMode.BAGS_AND_KG -> {
            val b = bagsStr.trim().ifEmpty { "0" }.toIntOrNull()
            val l = looseKgStr.trim().ifEmpty { "0" }.toDoubleOrNull()
            if (b != null && l != null) StockMath.fromBagsAndLoose(b, l, bagWeightInput) else null
          }
        }
      }
    }

  val customTotalKgVal = customTotalKgStr.trim().ifEmpty { "0" }.toDoubleOrNull()
  val activeKattaTotalKg =
    when (weightMode) {
      AddWeightMode.AUTOMATIC -> computedAuto?.totalKg
      AddWeightMode.CUSTOM_TOTAL -> customTotalKgVal
    }

  val pudaCount = pudaCountStr.trim().ifEmpty { "0" }.toLongOrNull()
  val pudaWeightKg = pudaWeightStr.trim().ifEmpty { "0" }.toDoubleOrNull()
  val pudaTotalKg =
    if (pudaCount != null && pudaWeightKg != null && pudaCount != 0L && pudaWeightKg > 0.0) {
      StockMath.roundWeight(pudaCount * pudaWeightKg)
    } else 0.0

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text("Add New Commodity", style = MaterialTheme.typography.titleLarge)
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            errorText = null
          },
          label = { Text("Item Name") },
          placeholder = { Text("e.g. Badam, Chana Dal") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_item_name_input"),
        )

        // SECTION 1: WEIGHT MODE (AUTOMATIC vs CUSTOM TOTAL)
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "1. Weight Entry (Auto / Manual)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = weightMode == AddWeightMode.AUTOMATIC,
                onClick = {
                  weightMode = AddWeightMode.AUTOMATIC
                  errorText = null
                },
                label = { Text("Automatic (Katta)") },
                modifier = Modifier.testTag("mode_automatic_chip"),
              )
              FilterChip(
                selected = weightMode == AddWeightMode.CUSTOM_TOTAL,
                onClick = {
                  weightMode = AddWeightMode.CUSTOM_TOTAL
                  errorText = null
                },
                label = { Text("Custom Total Kg") },
                modifier = Modifier.testTag("mode_custom_total_chip"),
              )
            }

            if (weightMode == AddWeightMode.AUTOMATIC) {
              OutlinedTextField(
                value = bagWeightStr,
                onValueChange = {
                  bagWeightStr = it
                  errorText = null
                },
                label = { Text("1 Katta kitne kg ka hai?") },
                placeholder = { Text("Enter bag kg") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_item_bag_weight_input"),
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = autoSubMode == AutoSubMode.KATTA_LOOSE,
                  onClick = { autoSubMode = AutoSubMode.KATTA_LOOSE },
                  label = { Text("Katta.Kg") },
                )
                FilterChip(
                  selected = autoSubMode == AutoSubMode.BAGS_AND_KG,
                  onClick = { autoSubMode = AutoSubMode.BAGS_AND_KG },
                  label = { Text("Bags + Kg") },
                )
              }

              when (autoSubMode) {
                AutoSubMode.KATTA_LOOSE -> {
                  OutlinedTextField(
                    value = kattaLooseStr,
                    onValueChange = {
                      kattaLooseStr = it
                      errorText = null
                    },
                    label = { Text("Katta.Kg Quantity") },
                    placeholder = { Text("e.g. 5.15 or 3") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_item_katta_input"),
                  )
                }
                AutoSubMode.BAGS_AND_KG -> {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                      value = bagsStr,
                      onValueChange = { bagsStr = it },
                      label = { Text("Kitne Katte?") },
                      placeholder = { Text("e.g. 3") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      modifier = Modifier.weight(1f).testTag("add_item_bags_count_input"),
                    )
                    OutlinedTextField(
                      value = looseKgStr,
                      onValueChange = { looseKgStr = it },
                      label = { Text("Loose (kg)") },
                      placeholder = { Text("0") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }

              if (computedAuto != null && computedAuto.totalKg > 0.0) {
                Text(
                  text =
                    "Auto Total: ${computedAuto.readableSummary()} = ${StockMath.formatKg(computedAuto.totalKg)} kg",
                  fontFamily = JetBrainsMonoFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            } else {
              OutlinedTextField(
                value = customTotalKgStr,
                onValueChange = {
                  customTotalKgStr = it
                  errorText = null
                },
                label = { Text("Apne Hisab Se Total Weight (kg)") },
                placeholder = { Text("Enter any total kg") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_item_custom_total_input"),
              )
              OutlinedTextField(
                value = bagWeightStr,
                onValueChange = {
                  bagWeightStr = it
                  errorText = null
                },
                label = { Text("1 Katta (kg) — Optional") },
                placeholder = { Text("Leave blank for pure kg mode") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              if (customTotalKgVal != null && customTotalKgVal != 0.0) {
                val previewTxt =
                  if (bagWeightInput != null) {
                    val b = StockMath.decomposeTotalKg(customTotalKgVal, bagWeightInput)
                    "Total: ${StockMath.formatKg(customTotalKgVal)} kg (${b.readableSummary()})"
                  } else {
                    "Custom Total Weight: ${StockMath.formatKg(customTotalKgVal)} kg"
                  }
                Text(
                  text = previewTxt,
                  fontFamily = JetBrainsMonoFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        // SECTION 2: PUDA STOCK (SEPARATE)
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "2. Puda Stock (Alag / Optional)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = pudaCountStr,
                onValueChange = {
                  pudaCountStr = it
                  errorText = null
                },
                label = { Text("Kitne Pude?") },
                placeholder = { Text("e.g. 3") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("add_item_puda_count_input"),
              )
              OutlinedTextField(
                value = pudaWeightStr,
                onValueChange = {
                  pudaWeightStr = it
                  errorText = null
                },
                label = { Text("1 Puda (kg)") },
                placeholder = { Text("e.g. 5") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("add_item_puda_weight_input"),
              )
            }
            if (pudaTotalKg != 0.0) {
              Text(
                text =
                  "Puda: $pudaCount Pude × ${StockMath.formatKg(pudaWeightKg ?: 0.0)} kg = ${StockMath.formatKg(pudaTotalKg)} kg",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }
        }

        if (activeKattaTotalKg != null) {
          val combined = StockMath.roundWeight(activeKattaTotalKg + pudaTotalKg)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Total Opening Weight: ${StockMath.formatKg(combined)} kg",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Remarks / Godown") },
          placeholder = { Text("Optional notes") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        if (errorText != null) {
          Text(
            text = errorText.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cleanName = name.trim()
          if (cleanName.isEmpty()) {
            errorText = "Please enter an item name."
            return@Button
          }

          val finalBagWeightKg: Double
          val finalTotalKg: Double
          val finalNotation: String

          if (weightMode == AddWeightMode.AUTOMATIC) {
            if (bagWeightInput == null || bagWeightInput <= 0.0) {
              errorText = "Enter 1 Katta weight in kg."
              return@Button
            }
            if (computedAuto == null) {
              errorText = "Enter a valid Katta quantity (or leave blank for 0)."
              return@Button
            }
            finalBagWeightKg = bagWeightInput
            finalTotalKg = computedAuto.totalKg
            finalNotation = computedAuto.notation
          } else {
            if (customTotalKgVal == null || customTotalKgVal < 0.0) {
              errorText = "Enter a valid Total Weight (kg)."
              return@Button
            }
            finalBagWeightKg = bagWeightInput ?: 1.0
            finalTotalKg = StockMath.roundWeight(customTotalKgVal)
            finalNotation =
              if (bagWeightInput != null) {
                StockMath.decomposeTotalKg(finalTotalKg, bagWeightInput).notation
              } else {
                "${StockMath.formatKg(finalTotalKg)} kg"
              }
          }

          val finalPudaCount = pudaCount ?: -1L
          val finalPudaWeight = pudaWeightKg ?: -1.0
          if (finalPudaCount < 0L || finalPudaWeight < 0.0) {
            errorText = "Enter valid Puda numbers."
            return@Button
          }
          if (finalPudaCount > 0L && finalPudaWeight <= 0.0) {
            errorText = "Enter weight (kg) for 1 Puda."
            return@Button
          }

          onSave(
            cleanName,
            finalBagWeightKg,
            finalTotalKg,
            finalNotation,
            finalPudaCount,
            finalPudaWeight,
            notes,
          )
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("confirm_add_item_button"),
      ) {
        Text(if (isBusy) "Saving..." else "Save Item")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
    },
  )
}

@Composable
fun StockMovementDialog(
  item: StockItem,
  isAddition: Boolean,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
    isDirectSetTotal: Boolean,
    deltaKg: Double,
    notation: String,
    remarks: String,
  ) -> Unit,
) {
  val isCustomItem = item.bagWeightKg <= 1.0
  var mode by remember {
    mutableStateOf(
      if (isCustomItem) MovementMode.MANUAL_DELTA_KG else MovementMode.AUTO_KATTA_LOOSE
    )
  }
  var kattaInput by remember { mutableStateOf("") }
  var bagsStr by remember { mutableStateOf("") }
  var looseStr by remember { mutableStateOf("") }
  var manualDeltaKgStr by remember { mutableStateOf("") }
  var setFinalTotalStr by remember { mutableStateOf("") }
  var remarks by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val signedChangeKg: Double? =
    remember(mode, isAddition, kattaInput, bagsStr, looseStr, manualDeltaKgStr, setFinalTotalStr, item.bagWeightKg, item.totalKg) {
      when (mode) {
        MovementMode.AUTO_KATTA_LOOSE -> {
          val parsed = StockMath.parseKattaLoose(kattaInput, item.bagWeightKg)
          parsed?.totalKg?.takeIf { it > 0.0 }?.let { if (isAddition) it else -it }
        }
        MovementMode.AUTO_BAGS_AND_KG -> {
          val b = bagsStr.trim().ifEmpty { "0" }.toIntOrNull()
          val l = looseStr.trim().ifEmpty { "0" }.toDoubleOrNull()
          val parsed = if (b != null && l != null) StockMath.fromBagsAndLoose(b, l, item.bagWeightKg) else null
          parsed?.totalKg?.takeIf { it > 0.0 }?.let { if (isAddition) it else -it }
        }
        MovementMode.MANUAL_DELTA_KG -> {
          val kg = manualDeltaKgStr.trim().toDoubleOrNull()
          if (kg != null && kg > 0.0) StockMath.roundWeight(if (isAddition) kg else -kg) else null
        }
        MovementMode.SET_TOTAL_KG -> {
          val targetKg = setFinalTotalStr.trim().toDoubleOrNull()
          if (targetKg != null) StockMath.roundWeight(targetKg - item.totalKg) else null
        }
      }
    }

  val projectedKg =
    if (signedChangeKg != null) StockMath.roundWeight(item.totalKg + signedChangeKg)
    else item.totalKg
  val currentBreakdown = StockMath.decomposeTotalKg(item.totalKg, item.bagWeightKg)
  val projectedBreakdown = StockMath.decomposeTotalKg(projectedKg, item.bagWeightKg)

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      val headerPrefix =
        when {
          mode == MovementMode.SET_TOTAL_KG -> "Set Total Weight"
          isAddition -> "Add Weight (+)"
          else -> "Minus Weight (-)"
        }
      Text(
        text = "$headerPrefix: ${item.name}",
        style = MaterialTheme.typography.titleLarge,
        color =
          if (mode == MovementMode.SET_TOTAL_KG) MaterialTheme.colorScheme.primary
          else if (isAddition) MaterialTheme.colorScheme.tertiary
          else MaterialTheme.colorScheme.error,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text(
              text =
                if (isCustomItem) "Current Weight: ${StockMath.formatKg(item.totalKg)} kg"
                else "Current Katta: ${currentBreakdown.notation} (${currentBreakdown.readableSummary()})",
              style = MaterialTheme.typography.labelLarge,
            )
            Text(
              text =
                if (isCustomItem) "Mode: Custom Total Weight"
                else "Weight: ${StockMath.formatKg(item.totalKg)} kg  •  1 Katta = ${StockMath.formatKg(item.bagWeightKg)} kg",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (!isCustomItem) {
            item {
              FilterChip(
                selected = mode == MovementMode.AUTO_KATTA_LOOSE,
                onClick = {
                  mode = MovementMode.AUTO_KATTA_LOOSE
                  errorText = null
                },
                label = { Text("Auto Katta.Kg") },
              )
            }
            item {
              FilterChip(
                selected = mode == MovementMode.AUTO_BAGS_AND_KG,
                onClick = {
                  mode = MovementMode.AUTO_BAGS_AND_KG
                  errorText = null
                },
                label = { Text("Auto Bags+Kg") },
              )
            }
          }
          item {
            FilterChip(
              selected = mode == MovementMode.MANUAL_DELTA_KG,
              onClick = {
                mode = MovementMode.MANUAL_DELTA_KG
                errorText = null
              },
              label = { Text(if (isAddition) "Manual +Kg" else "Manual -Kg") },
            )
          }
          item {
            FilterChip(
              selected = mode == MovementMode.SET_TOTAL_KG,
              onClick = {
                mode = MovementMode.SET_TOTAL_KG
                errorText = null
              },
              label = { Text("Set Total Kg") },
            )
          }
        }

        when (mode) {
          MovementMode.AUTO_KATTA_LOOSE -> {
            OutlinedTextField(
              value = kattaInput,
              onValueChange = {
                kattaInput = it
                errorText = null
              },
              label = { Text("Enter Katta.Kg (Auto)") },
              placeholder = { Text(if (isAddition) "e.g. 5.15" else "e.g. 0.5") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("movement_katta_input"),
            )
          }
          MovementMode.AUTO_BAGS_AND_KG -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = bagsStr,
                onValueChange = { bagsStr = it },
                label = { Text("Katte") },
                placeholder = { Text("e.g. 2") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = looseStr,
                onValueChange = { looseStr = it },
                label = { Text("Loose kg") },
                placeholder = { Text("0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
          }
          MovementMode.MANUAL_DELTA_KG -> {
            OutlinedTextField(
              value = manualDeltaKgStr,
              onValueChange = {
                manualDeltaKgStr = it
                errorText = null
              },
              label = {
                Text(
                  if (isAddition) "Apne Hisab Se Weight Add Karein (kg)"
                  else "Apne Hisab Se Weight Minus Karein (kg)"
                )
              },
              placeholder = { Text("Enter kg") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("movement_any_kg_input"),
            )
          }
          MovementMode.SET_TOTAL_KG -> {
            OutlinedTextField(
              value = setFinalTotalStr,
              onValueChange = {
                setFinalTotalStr = it
                errorText = null
              },
              label = { Text("Naya Total Weight Set Karein (kg)") },
              placeholder = { Text("Enter exact total kg (can be minus)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("movement_set_total_input"),
            )
          }
        }

        if (signedChangeKg != null && abs(signedChangeKg) > 1e-4) {
          val goesNegative = projectedKg < -1e-6
          val isPositiveDelta = signedChangeKg > 0.0
          Surface(
            shape = RoundedCornerShape(10.dp),
            color =
              if (goesNegative) MaterialTheme.colorScheme.errorContainer
              else if (isPositiveDelta) MaterialTheme.colorScheme.tertiaryContainer
              else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              val signPrefix = if (isPositiveDelta) "+" else "-"
              Text(
                text = "Change: $signPrefix${StockMath.formatKg(abs(signedChangeKg))} kg",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text =
                  if (isCustomItem) {
                    if (goesNegative) "New Balance (Minus): ${StockMath.formatKg(projectedKg)} kg"
                    else "New Total Weight: ${StockMath.formatKg(projectedKg)} kg"
                  } else {
                    if (goesNegative)
                      "New Balance (Minus): ${projectedBreakdown.notation} (${StockMath.formatKg(projectedKg)} kg)"
                    else
                      "New Balance: ${projectedBreakdown.notation} (${StockMath.formatKg(projectedKg)} kg)"
                  },
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }

        OutlinedTextField(
          value = remarks,
          onValueChange = { remarks = it },
          label = { Text("Party / Bill Remarks") },
          placeholder = { Text("Optional") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        if (errorText != null) {
          Text(
            text = errorText.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (signedChangeKg == null || abs(signedChangeKg) < 1e-4) {
            errorText =
              if (mode == MovementMode.SET_TOTAL_KG) "Enter a new total weight different from current."
              else "Enter a valid quantity > 0"
            return@Button
          }
          val isSetTotal = mode == MovementMode.SET_TOTAL_KG
          val notation =
            when (mode) {
              MovementMode.AUTO_KATTA_LOOSE -> kattaInput.trim()
              MovementMode.AUTO_BAGS_AND_KG ->
                StockMath.decomposeTotalKg(abs(signedChangeKg), item.bagWeightKg).notation
              MovementMode.MANUAL_DELTA_KG -> "${StockMath.formatKg(abs(signedChangeKg))} kg"
              MovementMode.SET_TOTAL_KG -> "Set ${StockMath.formatKg(projectedKg)} kg"
            }
          val amountToPass = if (isSetTotal) signedChangeKg else abs(signedChangeKg)
          onConfirm(isSetTotal, amountToPass, notation, remarks)
        },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (mode == MovementMode.SET_TOTAL_KG) MaterialTheme.colorScheme.primary
              else if (isAddition) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.error
          ),
        modifier = Modifier.testTag("confirm_movement_button"),
      ) {
        Text(
          when {
            isBusy -> "Saving..."
            mode == MovementMode.SET_TOTAL_KG -> "Set Total Weight"
            isAddition -> "Add Weight"
            else -> "Minus Weight"
          }
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
    },
  )
}

@Composable
fun PudaMovementDialog(
  item: StockItem,
  isAddition: Boolean,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
    pudaCountDelta: Long,
    pudaWeightKg: Double,
    remarks: String,
  ) -> Unit,
) {
  // Always start empty — no pre-filled count
  var pudaCountStr by remember { mutableStateOf("") }
  var pudaWeightStr by remember {
    mutableStateOf(
      if (item.pudaWeightKg > 0.0) StockMath.formatKg(item.pudaWeightKg) else ""
    )
  }
  var remarks by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val countDelta = pudaCountStr.trim().toLongOrNull()
  val weightPerPuda =
    if (!isAddition && item.pudaWeightKg > 0.0) item.pudaWeightKg
    else pudaWeightStr.trim().toDoubleOrNull() ?: 0.0

  val validPreview = countDelta != null && countDelta > 0L && weightPerPuda > 0.0
  val remainingPuda =
    if (countDelta != null) {
      if (isAddition) item.pudaCount + countDelta else item.pudaCount - countDelta
    } else item.pudaCount

  val kattaBreakdown = StockMath.decomposeTotalKg(item.totalKg, item.bagWeightKg)

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        text = if (isAddition) "Add Puda (+): ${item.name}" else "Minus Puda (-): ${item.name}",
        style = MaterialTheme.typography.titleLarge,
        color =
          if (isAddition) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color =
            if (item.pudaCount < 0L) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text =
                if (item.pudaWeightKg > 0.0)
                  "Current Puda: ${item.pudaCount} Pude × ${StockMath.formatKg(item.pudaWeightKg)} kg = ${StockMath.formatKg(item.pudaTotalKg())} kg"
                else "Current Puda: ${item.pudaCount} Pude",
              style = MaterialTheme.typography.labelLarge,
            )
            Text(
              text =
                if (isAddition) "Puda stock will update separately (Katta ${kattaBreakdown.notation} unchanged)."
                else "Sirf Puda minus hoga — Katta (${kattaBreakdown.notation}) unchanged; minus mein ja sakta hai.",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        OutlinedTextField(
          value = pudaCountStr,
          onValueChange = {
            pudaCountStr = it
            errorText = null
          },
          label = {
            Text(if (isAddition) "Kitne Pude add karne hain?" else "Kitne Pude minus karne hain?")
          },
          placeholder = { Text("e.g. 2 or 8") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("puda_count_input"),
        )

        if (isAddition || item.pudaWeightKg <= 0.0) {
          OutlinedTextField(
            value = pudaWeightStr,
            onValueChange = {
              pudaWeightStr = it
              errorText = null
            },
            label = { Text("1 Puda kitne kg ka hai?") },
            placeholder = { Text("e.g. 5") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("puda_weight_input"),
          )
        }

        if (validPreview && countDelta != null) {
          val deltaKg = StockMath.roundWeight(countDelta * weightPerPuda)
          val goesNegative = remainingPuda < 0L
          Surface(
            shape = RoundedCornerShape(10.dp),
            color =
              if (goesNegative) MaterialTheme.colorScheme.errorContainer
              else if (isAddition) MaterialTheme.colorScheme.tertiaryContainer
              else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                text =
                  if (isAddition) "+$countDelta Pude × ${StockMath.formatKg(weightPerPuda)} kg = +${StockMath.formatKg(deltaKg)} kg"
                  else "-$countDelta Pude × ${StockMath.formatKg(weightPerPuda)} kg = -${StockMath.formatKg(deltaKg)} kg",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text =
                  if (goesNegative)
                    "New Puda Balance (Minus): $remainingPuda Pude (${StockMath.formatKg(remainingPuda * weightPerPuda)} kg)"
                  else
                    "New Puda Balance: $remainingPuda Pude (${StockMath.formatKg(remainingPuda * weightPerPuda)} kg)",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }

        OutlinedTextField(
          value = remarks,
          onValueChange = { remarks = it },
          label = { Text("Remarks") },
          placeholder = { Text("Optional") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        if (errorText != null) {
          Text(
            text = errorText.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (countDelta == null || countDelta <= 0L) {
            errorText = "Enter valid Puda count > 0."
            return@Button
          }
          if (weightPerPuda <= 0.0) {
            errorText = "Enter weight (kg) per Puda."
            return@Button
          }
          onConfirm(countDelta, weightPerPuda, remarks)
        },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (isAddition) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.error
          ),
        modifier = Modifier.testTag("confirm_puda_button"),
      ) {
        Text(
          if (isBusy) "Saving..."
          else if (isAddition) "Add Puda" else "Minus Puda"
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
    },
  )
}

@Composable
fun EditItemDialog(
  item: StockItem,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    bagWeightKg: Double,
    pudaWeightKg: Double,
    notes: String,
  ) -> Unit,
  onDelete: () -> Unit,
) {
  var name by remember { mutableStateOf(item.name) }
  var bagWeightStr by remember {
    mutableStateOf(if (item.bagWeightKg <= 1.0) "" else StockMath.formatKg(item.bagWeightKg))
  }
  var pudaWeightStr by remember {
    mutableStateOf(if (item.pudaWeightKg > 0.0) StockMath.formatKg(item.pudaWeightKg) else "")
  }
  var notes by remember { mutableStateOf(item.notes) }
  var confirmDelete by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = { Text("Edit Commodity Details") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Commodity Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = bagWeightStr,
            onValueChange = { bagWeightStr = it },
            label = { Text("1 Katta (kg)") },
            placeholder = { Text("Optional") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = pudaWeightStr,
            onValueChange = { pudaWeightStr = it },
            label = { Text("1 Puda (kg)") },
            placeholder = { Text("Optional") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes / Rack") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (!confirmDelete) {
          OutlinedButton(
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Delete Item & History", color = MaterialTheme.colorScheme.error)
          }
        } else {
          Button(
            onClick = onDelete,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Confirm Permanent Delete")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val bw = bagWeightStr.trim().ifEmpty { "1" }.toDoubleOrNull() ?: 1.0
          val pw = pudaWeightStr.trim().ifEmpty { "0" }.toDoubleOrNull() ?: 0.0
          if (name.isNotBlank() && bw > 0.0) {
            onSave(name.trim(), bw, pw, notes.trim())
          }
        },
        enabled = !isBusy,
      ) {
        Text("Update")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Close") }
    },
  )
}

@Composable
fun ChangePinDialog(
  onDismiss: () -> Unit,
  onSavePin: (String) -> Unit,
  onResetDefault: () -> Unit,
) {
  var pinInput by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Update App Passcode") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Set a 6-digit numeric passcode (default is 001984).",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
          value = pinInput,
          onValueChange = {
            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
              pinInput = it
              errorText = null
            }
          },
          label = { Text("New 6-Digit PIN") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (errorText != null) {
          Text(
            text = errorText.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
          )
        }
        TextButton(onClick = {
          onResetDefault()
          onDismiss()
        }) {
          Text("Reset to Default (001984)")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (pinInput.length == 6) {
            onSavePin(pinInput)
            onDismiss()
          } else {
            errorText = "Passcode must be exactly 6 digits."
          }
        }
      ) {
        Text("Save PIN")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
