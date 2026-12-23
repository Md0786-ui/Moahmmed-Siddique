package com.example.util

import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import org.json.JSONArray
import org.json.JSONObject

data class BackupArchiveData(
  val items: List<StockItem>,
  val transactions: List<StockTransaction>,
)

object BackupExporter {
  fun serializeBackup(
    businessName: String,
    items: List<StockItem>,
    transactions: List<StockTransaction>,
  ): String {
    val root = JSONObject()
    root.put("app", "Tabani Digital Stock")
    root.put("businessName", businessName)
    root.put("archiveSpan", "2025-2036")
    root.put("exportedAtEpochMs", System.currentTimeMillis())

    val itemsArray = JSONArray()
    items.forEach { item ->
      itemsArray.put(
        JSONObject().apply {
          put("id", item.id)
          put("name", item.name)
          put("bagWeightKg", item.bagWeightKg)
          put("totalKg", item.totalKg)
          put("pudaCount", item.pudaCount)
          put("pudaWeightKg", item.pudaWeightKg)
          put("unitLabel", item.unitLabel)
          put("notes", item.notes)
        }
      )
    }
    root.put("stockItems", itemsArray)

    val txArray = JSONArray()
    transactions.forEach { tx ->
      txArray.put(
        JSONObject().apply {
          put("id", tx.id)
          put("itemId", tx.itemId)
          put("itemName", tx.itemName)
          put("txType", tx.txType)
          put("bagWeightKg", tx.bagWeightKg)
          put("deltaKg", tx.deltaKg)
          put("inputNotation", tx.inputNotation)
          put("pudaCount", tx.pudaCount)
          put("pudaWeightKg", tx.pudaWeightKg)
          put("balanceAfterKg", tx.balanceAfterKg)
          put("balanceAfterNotation", tx.balanceAfterNotation)
          put("remarks", tx.remarks)
          put("entryYear", tx.entryYear)
          put("entryEpochMs", tx.entryEpochMs)
        }
      )
    }
    root.put("stockTransactions", txArray)
    return root.toString(2)
  }

  fun parseBackup(jsonString: String): BackupArchiveData {
    val root = JSONObject(jsonString)
    val itemsArr = root.optJSONArray("stockItems") ?: JSONArray()
    val txArr = root.optJSONArray("stockTransactions") ?: JSONArray()

    val items = buildList {
      for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue
        val name = obj.optString("name", "").trim()
        if (name.isNotEmpty()) {
          add(
            StockItem(
              id = obj.optString("id", ""),
              name = name,
              nameLower = name.lowercase(),
              bagWeightKg = obj.optDouble("bagWeightKg", 30.0).coerceAtLeast(0.01),
              totalKg = obj.optDouble("totalKg", 0.0),
              pudaCount = obj.optLong("pudaCount", 0L),
              pudaWeightKg = obj.optDouble("pudaWeightKg", 0.0).coerceAtLeast(0.0),
              unitLabel = obj.optString("unitLabel", "Katta"),
              notes = obj.optString("notes", ""),
            )
          )
        }
      }
    }

    val transactions = buildList {
      for (i in 0 until txArr.length()) {
        val obj = txArr.optJSONObject(i) ?: continue
        val itemName = obj.optString("itemName", "").trim()
        val itemId = obj.optString("itemId", "").trim()
        if (itemName.isNotEmpty() && itemId.isNotEmpty()) {
          add(
            StockTransaction(
              id = obj.optString("id", ""),
              itemId = itemId,
              itemName = itemName,
              itemNameLower = itemName.lowercase(),
              txType = obj.optString("txType", "ADD"),
              bagWeightKg = obj.optDouble("bagWeightKg", 30.0).coerceAtLeast(0.01),
              deltaKg = obj.optDouble("deltaKg", 0.0),
              inputNotation = obj.optString("inputNotation", "0"),
              pudaCount = obj.optLong("pudaCount", 0L),
              pudaWeightKg = obj.optDouble("pudaWeightKg", 0.0),
              balanceAfterKg = obj.optDouble("balanceAfterKg", 0.0),
              balanceAfterNotation = obj.optString("balanceAfterNotation", "0.0"),
              remarks = obj.optString("remarks", ""),
              entryYear = obj.optLong("entryYear", 2026L).coerceIn(2025L, 2036L),
              entryEpochMs = obj.optLong("entryEpochMs", System.currentTimeMillis()),
            )
          )
        }
      }
    }

    return BackupArchiveData(items = items, transactions = transactions)
  }
}
