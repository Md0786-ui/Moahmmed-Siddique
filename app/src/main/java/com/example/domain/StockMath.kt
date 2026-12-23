package com.example.domain

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

data class KattaBreakdown(
  val bags: Int,
  val looseKg: Double,
  val totalKg: Double,
  val bagWeightKg: Double,
  val notation: String,
) {
  val isNegative: Boolean get() = totalKg < -1e-6

  fun readableSummary(): String {
    val absB = abs(bags)
    val absL = abs(looseKg)
    val base = "$absB Katta + ${StockMath.formatKg(absL)} kg"
    return if (isNegative) "- ($base)" else base
  }
}

data class PudaCalculation(
  val pudaCount: Int,
  val pudaWeightKg: Double,
  val totalDeductedKg: Double,
  val equivalentKatta: Double,
  val summaryNotation: String,
)

object StockMath {
  private val weightFormat = DecimalFormat("#,##0.##")
  private val kattaDecimalFormat = DecimalFormat("0.##")
  private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
  private val dateOnlyFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
  private val timeOnlyFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

  fun roundWeight(value: Double): Double {
    return (value * 1000.0).roundToLong() / 1000.0
  }

  fun formatKg(kg: Double): String {
    val rounded = roundWeight(kg)
    val clean = if (abs(rounded) < 1e-4) 0.0 else rounded
    return if (abs(clean - clean.toLong()) < 1e-4) {
      DecimalFormat("#,##0").format(clean.toLong())
    } else {
      weightFormat.format(clean)
    }
  }

  fun formatDateTime(epochMs: Long): String {
    return dateTimeFormat.format(Date(epochMs))
  }

  fun formatDateOnly(epochMs: Long): String {
    return dateOnlyFormat.format(Date(epochMs))
  }

  fun formatTimeOnly(epochMs: Long): String {
    return timeOnlyFormat.format(Date(epochMs))
  }

  /**
   * Parses merchant Katta.Loose notation:
   * - "5.15" -> 5 bags + 15 kg loose
   * - "0.5"  -> 0 bags + 5 kg loose (NOT 50 kg!)
   * - "5.10" -> 5 bags + 10 kg loose
   * - "3"    -> 3 bags + 0 kg loose
   * - ".5"   -> 0 bags + 5 kg loose
   */
  fun parseKattaLoose(input: String, bagWeightKg: Double): KattaBreakdown? {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || bagWeightKg <= 0.0) return null

    val parts = trimmed.split(".")
    if (parts.size > 2) return null

    val bagsStr = parts[0]
    val looseStr = if (parts.size == 2) parts[1] else ""

    val bags =
      if (bagsStr.isEmpty()) 0
      else bagsStr.toIntOrNull() ?: return null

    val looseKg =
      if (looseStr.isEmpty()) 0.0
      else looseStr.toDoubleOrNull() ?: return null

    if (bags < 0 || looseKg < 0.0) return null

    val rawTotalKg = roundWeight(bags * bagWeightKg + looseKg)
    return decomposeTotalKg(rawTotalKg, bagWeightKg)
  }

  /**
   * Parses explicit Bags + Loose Kg inputs into normalized KattaBreakdown.
   */
  fun fromBagsAndLoose(bags: Int, looseKg: Double, bagWeightKg: Double): KattaBreakdown? {
    if (bags < 0 || looseKg < 0.0 || bagWeightKg <= 0.0) return null
    val totalKg = roundWeight(bags * bagWeightKg + looseKg)
    return decomposeTotalKg(totalKg, bagWeightKg)
  }

  /**
   * Converts canonical totalKg + bagWeightKg back into (full bags + loose kg) and clean notation,
   * preserving negative stock balances when stock goes into minus.
   */
  fun decomposeTotalKg(totalKg: Double, bagWeightKg: Double): KattaBreakdown {
    val cleanTotal = roundWeight(totalKg)
    val isNegative = cleanTotal < -1e-6
    val absTotal = abs(cleanTotal)
    if (absTotal < 1e-6) {
      return KattaBreakdown(
        bags = 0,
        looseKg = 0.0,
        totalKg = 0.0,
        bagWeightKg = bagWeightKg,
        notation = "0.0",
      )
    }
    if (bagWeightKg <= 0.0) {
      val not = if (isNegative) "-${formatKg(absTotal)}" else formatKg(absTotal)
      return KattaBreakdown(0, cleanTotal, cleanTotal, bagWeightKg, not)
    }

    val epsilon = 1e-6
    val absBags = floor((absTotal + epsilon) / bagWeightKg).toInt().coerceAtLeast(0)
    var absLoose = roundWeight(absTotal - (absBags * bagWeightKg))
    if (absLoose < 0.0 || abs(absLoose) < 1e-4) {
      absLoose = 0.0
    }

    val rawNotation = formatNotation(absBags, absLoose)
    val notation = if (isNegative) "-$rawNotation" else rawNotation
    return KattaBreakdown(
      bags = if (isNegative) -absBags else absBags,
      looseKg = if (isNegative) -absLoose else absLoose,
      totalKg = cleanTotal,
      bagWeightKg = bagWeightKg,
      notation = notation,
    )
  }

  fun formatNotation(bags: Int, looseKg: Double): String {
    val cleanLoose = roundWeight(looseKg)
    if (cleanLoose <= 0.0) return "$bags.0"
    val wholeKg = cleanLoose.toInt()
    return if (abs(cleanLoose - wholeKg) < 1e-4) {
      if (wholeKg in 1..9) "$bags.0$wholeKg" else "$bags.$wholeKg"
    } else {
      // Fractional loose kg, e.g., 2.5 kg -> show cleanly
      "$bags + ${formatKg(cleanLoose)}kg"
    }
  }

  /**
   * Computes Puda packing deduction:
   * e.g., 3 pude x 5 kg = 15 kg (1.0 Katta of 15 kg)
   */
  fun calculatePuda(pudaCount: Int, pudaWeightKg: Double, bagWeightKg: Double): PudaCalculation? {
    if (pudaCount <= 0 || pudaWeightKg <= 0.0 || bagWeightKg <= 0.0) return null
    val totalDeducted = roundWeight(pudaCount * pudaWeightKg)
    val eqKatta = roundWeight(totalDeducted / bagWeightKg)
    val summary = "$pudaCount Pude × ${formatKg(pudaWeightKg)} kg"
    return PudaCalculation(
      pudaCount = pudaCount,
      pudaWeightKg = pudaWeightKg,
      totalDeductedKg = totalDeducted,
      equivalentKatta = eqKatta,
      summaryNotation = summary,
    )
  }

  fun formatKattaDecimal(katta: Double): String = kattaDecimalFormat.format(roundWeight(katta))
}
