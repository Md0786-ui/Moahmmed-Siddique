package com.example

import com.example.domain.StockMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class StockMathTest {
  @Test
  fun chanaDal_kattaLooseAndMinusZeroPointFive_calculatesAccurately() {
    val bagWeight = 30.0
    val added = StockMath.parseKattaLoose("5.15", bagWeight)
    assertNotNull(added)
    assertEquals(5, added!!.bags)
    assertEquals(15.0, added.looseKg, 0.001)
    assertEquals(165.0, added.totalKg, 0.001)
    assertEquals("5.15", added.notation)

    // Subtract 0.5 -> means 5 kg loose, NOT 50 kg
    val minus = StockMath.parseKattaLoose("0.5", bagWeight)
    assertNotNull(minus)
    assertEquals(0, minus!!.bags)
    assertEquals(5.0, minus.looseKg, 0.001)
    assertEquals(5.0, minus.totalKg, 0.001)

    val remaining = StockMath.decomposeTotalKg(added.totalKg - minus.totalKg, bagWeight)
    assertEquals(5, remaining.bags)
    assertEquals(10.0, remaining.looseKg, 0.001)
    assertEquals(160.0, remaining.totalKg, 0.001)
    assertEquals("5.10", remaining.notation)
  }

  @Test
  fun badam_threeKattasAndPudaDeduction_deductsAutomatically() {
    val bagWeight = 15.0
    val opening = StockMath.fromBagsAndLoose(bags = 3, looseKg = 0.0, bagWeightKg = bagWeight)
    assertNotNull(opening)
    assertEquals(45.0, opening!!.totalKg, 0.001)
    assertEquals("3.0", opening.notation)

    val puda = StockMath.calculatePuda(pudaCount = 3, pudaWeightKg = 5.0, bagWeightKg = bagWeight)
    assertNotNull(puda)
    assertEquals(15.0, puda!!.totalDeductedKg, 0.001)
    assertEquals(1.0, puda.equivalentKatta, 0.001)

    val remaining = StockMath.decomposeTotalKg(opening.totalKg - puda.totalDeductedKg, bagWeight)
    assertEquals(2, remaining.bags)
    assertEquals(0.0, remaining.looseKg, 0.001)
    assertEquals(30.0, remaining.totalKg, 0.001)
    assertEquals("2.0", remaining.notation)
  }

  @Test
  fun negativeKattaAndFlexible40Or60KgBags_decomposeAccurately() {
    // 1 katta of 60 kg minus 75 kg = -15 kg -> -0.15
    val afterMinus = StockMath.decomposeTotalKg(60.0 - 75.0, 60.0)
    assertEquals(true, afterMinus.isNegative)
    assertEquals(0, afterMinus.bags)
    assertEquals(-15.0, afterMinus.looseKg, 0.001)
    assertEquals(-15.0, afterMinus.totalKg, 0.001)
    assertEquals("-0.15", afterMinus.notation)

    // Add 40 kg back -> +25 kg -> 0.25 of 40kg bag
    val afterAdd = StockMath.decomposeTotalKg(afterMinus.totalKg + 40.0, 40.0)
    assertEquals(false, afterAdd.isNegative)
    assertEquals(0, afterAdd.bags)
    assertEquals(25.0, afterAdd.looseKg, 0.001)
    assertEquals("0.25", afterAdd.notation)
  }
}
