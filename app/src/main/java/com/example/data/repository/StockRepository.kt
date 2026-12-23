package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.domain.StockMath
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StockRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun userItemsCol(uid: String) =
    db.collection("users").document(uid).collection("stock_items")

  private fun userTxCol(uid: String) =
    db.collection("users").document(uid).collection("stock_transactions")

  fun observeStockItems(userId: String): Flow<List<StockItem>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "User mismatch" }
    val path = "users/$uid/stock_items"
    emitAll(
      userItemsCol(uid)
        .orderBy("nameLower", Query.Direction.ASCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            StockItem::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeTransactions(userId: String): Flow<List<StockTransaction>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "User mismatch" }
    val path = "users/$uid/stock_transactions"
    emitAll(
      userTxCol(uid)
        .orderBy("entryEpochMs", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            StockTransaction::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  private fun resolveBackupYear(epochMs: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
    return cal.get(Calendar.YEAR).toLong().coerceIn(2025L, 2036L)
  }

  private fun formatCombinedNotation(
    kattaTotalKg: Double,
    bagWeightKg: Double,
    pudaCount: Long,
  ): String {
    val kattaPart =
      if (bagWeightKg <= 1.0) "${StockMath.formatKg(kattaTotalKg)} kg"
      else StockMath.decomposeTotalKg(kattaTotalKg, bagWeightKg).notation
    return when {
      pudaCount > 0L -> "$kattaPart + ${pudaCount}P"
      pudaCount < 0L -> "$kattaPart (${pudaCount}P)"
      else -> kattaPart
    }
  }

  suspend fun createStockItem(
    name: String,
    bagWeightKg: Double,
    initialTotalKg: Double,
    initialNotation: String,
    initialPudaCount: Long = 0L,
    initialPudaWeightKg: Double = 0.0,
    notes: String = "",
    entryEpochMs: Long = System.currentTimeMillis(),
    entryYearOverride: Long? = null,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(80)
      require(cleanName.isNotEmpty()) { "Item name cannot be empty." }
      require(bagWeightKg > 0.0 && bagWeightKg <= 10000.0) {
        "Bag weight must be between 0.01 and 10,000 kg."
      }
      val safeTotalKg = StockMath.roundWeight(initialTotalKg.coerceAtLeast(0.0))
      require(safeTotalKg <= 10000000.0) { "Total weight exceeds maximum allowed limit." }

      val safePudaCount = initialPudaCount.coerceIn(0L, 1000000L)
      val safePudaWeightKg =
        if (safePudaCount > 0L || initialPudaWeightKg > 0.0) {
          StockMath.roundWeight(initialPudaWeightKg.coerceIn(0.0, 10000.0))
        } else 0.0

      val cleanNotes = notes.trim().take(200)
      val itemRef = userItemsCol(uid).document()
      docPath = itemRef.path

      val year = (entryYearOverride ?: resolveBackupYear(entryEpochMs)).coerceIn(2025L, 2036L)
      val safeEpoch = entryEpochMs.coerceAtLeast(1L)
      val breakdown = StockMath.decomposeTotalKg(safeTotalKg, bagWeightKg)
      val cleanNotation = initialNotation.trim().ifEmpty { breakdown.notation }.take(40)
      val pudaTotalKg = StockMath.roundWeight(safePudaCount * safePudaWeightKg)

      val itemPayload =
        mapOf(
          "userId" to uid,
          "name" to cleanName,
          "nameLower" to cleanName.lowercase(),
          "bagWeightKg" to StockMath.roundWeight(bagWeightKg),
          "totalKg" to safeTotalKg,
          "pudaCount" to safePudaCount,
          "pudaWeightKg" to safePudaWeightKg,
          "unitLabel" to "Katta",
          "notes" to cleanNotes,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val batch = db.batch()
      batch.set(itemRef, itemPayload)

      if (safeTotalKg > 0.0) {
        val txRef = userTxCol(uid).document()
        val txPayload =
          mapOf(
            "userId" to uid,
            "itemId" to itemRef.id,
            "itemName" to cleanName,
            "itemNameLower" to cleanName.lowercase(),
            "txType" to StockTxType.OPENING.name,
            "bagWeightKg" to StockMath.roundWeight(bagWeightKg),
            "deltaKg" to safeTotalKg,
            "inputNotation" to cleanNotation,
            "pudaCount" to 0L,
            "pudaWeightKg" to 0.0,
            "balanceAfterKg" to safeTotalKg,
            "balanceAfterNotation" to breakdown.notation.take(40),
            "remarks" to cleanNotes.ifEmpty { "Opening Katta stock" },
            "entryYear" to year,
            "entryEpochMs" to safeEpoch,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        batch.set(txRef, txPayload)
      }

      if (safePudaCount > 0L && safePudaWeightKg > 0.0) {
        val pudaTxRef = userTxCol(uid).document()
        val combinedBal = StockMath.roundWeight(safeTotalKg + pudaTotalKg)
        val combinedNot = formatCombinedNotation(safeTotalKg, bagWeightKg, safePudaCount)
        val pudaTxPayload =
          mapOf(
            "userId" to uid,
            "itemId" to itemRef.id,
            "itemName" to cleanName,
            "itemNameLower" to cleanName.lowercase(),
            "txType" to StockTxType.PUDA_ADD.name,
            "bagWeightKg" to StockMath.roundWeight(bagWeightKg),
            "deltaKg" to pudaTotalKg,
            "inputNotation" to "$safePudaCount Pude × ${StockMath.formatKg(safePudaWeightKg)} kg".take(40),
            "pudaCount" to safePudaCount,
            "pudaWeightKg" to safePudaWeightKg,
            "balanceAfterKg" to combinedBal,
            "balanceAfterNotation" to combinedNot.take(40),
            "remarks" to cleanNotes.ifEmpty { "Opening Puda stock" },
            "entryYear" to year,
            "entryEpochMs" to safeEpoch + 1L,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        batch.set(pudaTxRef, pudaTxPayload)
      }

      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  /**
   * Adds or minuses ONLY Katta (bag + loose) stock; Puda stock remains untouched.
   */
  suspend fun recordKattaMovement(
    item: StockItem,
    txType: StockTxType,
    deltaKg: Double,
    inputNotation: String,
    remarks: String = "",
    entryEpochMs: Long = System.currentTimeMillis(),
    entryYearOverride: Long? = null,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items/${item.id}"
    return try {
      val uid = requireUserId()
      require(item.id.isNotBlank()) { "Invalid item ID." }

      val signedDelta = StockMath.roundWeight(deltaKg)
      val newKattaKg = StockMath.roundWeight(item.totalKg + signedDelta)
      require(newKattaKg >= -10000000.0 && newKattaKg <= 10000000.0) {
        "Stock exceeds allowed balance range."
      }

      val itemRef = userItemsCol(uid).document(item.id)
      docPath = itemRef.path
      val txRef = userTxCol(uid).document()

      val year = (entryYearOverride ?: resolveBackupYear(entryEpochMs)).coerceIn(2025L, 2036L)
      val safeEpoch = entryEpochMs.coerceAtLeast(1L)
      val combinedBalKg = StockMath.roundWeight(newKattaKg + item.pudaTotalKg())
      val balNotation = formatCombinedNotation(newKattaKg, item.bagWeightKg, item.pudaCount)
      val cleanRemarks = remarks.trim().take(200)
      val cleanNotation =
        inputNotation.trim().ifEmpty { StockMath.formatKg(kotlin.math.abs(signedDelta)) }.take(40)

      val batch = db.batch()
      batch.update(
        itemRef,
        mapOf(
          "totalKg" to newKattaKg,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )

      val txPayload =
        mapOf(
          "userId" to uid,
          "itemId" to item.id,
          "itemName" to item.name.take(80),
          "itemNameLower" to item.nameLower.take(80),
          "txType" to txType.name,
          "bagWeightKg" to item.bagWeightKg,
          "deltaKg" to signedDelta,
          "inputNotation" to cleanNotation,
          "pudaCount" to 0L,
          "pudaWeightKg" to 0.0,
          "balanceAfterKg" to combinedBalKg,
          "balanceAfterNotation" to balNotation.take(40),
          "remarks" to cleanRemarks,
          "entryYear" to year,
          "entryEpochMs" to safeEpoch,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      batch.set(txRef, txPayload)

      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  /**
   * Adds or minuses ONLY Puda stock; Katta stock (totalKg) stays completely untouched.
   */
  suspend fun recordPudaMovement(
    item: StockItem,
    isAddition: Boolean,
    pudaCountDelta: Long,
    pudaWeightKg: Double,
    remarks: String = "",
    entryEpochMs: Long = System.currentTimeMillis(),
    entryYearOverride: Long? = null,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items/${item.id}"
    return try {
      val uid = requireUserId()
      require(item.id.isNotBlank()) { "Invalid item ID." }
      require(pudaCountDelta > 0L && pudaCountDelta <= 1000000L) {
        "Puda count must be greater than 0."
      }
      val effectivePudaWeight =
        if (pudaWeightKg > 0.0) StockMath.roundWeight(pudaWeightKg) else item.pudaWeightKg
      require(effectivePudaWeight > 0.0 && effectivePudaWeight <= 10000.0) {
        "Puda weight must be greater than 0 kg."
      }

      val newPudaCount =
        if (isAddition) item.pudaCount + pudaCountDelta
        else item.pudaCount - pudaCountDelta
      require(newPudaCount >= -1000000L && newPudaCount <= 1000000L) {
        "Puda balance exceeds allowed range."
      }

      val itemRef = userItemsCol(uid).document(item.id)
      docPath = itemRef.path
      val txRef = userTxCol(uid).document()

      val year = (entryYearOverride ?: resolveBackupYear(entryEpochMs)).coerceIn(2025L, 2036L)
      val safeEpoch = entryEpochMs.coerceAtLeast(1L)

      val deltaKg =
        StockMath.roundWeight((if (isAddition) 1 else -1) * pudaCountDelta * effectivePudaWeight)
      val newPudaTotalKg = StockMath.roundWeight(newPudaCount * effectivePudaWeight)
      val combinedBalKg = StockMath.roundWeight(item.totalKg + newPudaTotalKg)
      val balNotation = formatCombinedNotation(item.totalKg, item.bagWeightKg, newPudaCount)
      val inputNotation = "$pudaCountDelta Pude × ${StockMath.formatKg(effectivePudaWeight)} kg".take(40)
      val txType = if (isAddition) StockTxType.PUDA_ADD else StockTxType.PUDA_OUT
      val defaultRemark =
        if (isAddition) "Puda stock added ($inputNotation)"
        else "Only Puda minus ($inputNotation) • Katta unchanged"

      val batch = db.batch()
      batch.update(
        itemRef,
        mapOf(
          "pudaCount" to newPudaCount,
          "pudaWeightKg" to effectivePudaWeight,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )

      val txPayload =
        mapOf(
          "userId" to uid,
          "itemId" to item.id,
          "itemName" to item.name.take(80),
          "itemNameLower" to item.nameLower.take(80),
          "txType" to txType.name,
          "bagWeightKg" to item.bagWeightKg,
          "deltaKg" to deltaKg,
          "inputNotation" to inputNotation,
          "pudaCount" to pudaCountDelta,
          "pudaWeightKg" to effectivePudaWeight,
          "balanceAfterKg" to combinedBalKg,
          "balanceAfterNotation" to balNotation.take(40),
          "remarks" to remarks.trim().ifEmpty { defaultRemark }.take(200),
          "entryYear" to year,
          "entryEpochMs" to safeEpoch,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      batch.set(txRef, txPayload)

      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateItemDetails(
    itemId: String,
    name: String,
    bagWeightKg: Double,
    pudaWeightKg: Double,
    notes: String,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items/$itemId"
    return try {
      val uid = requireUserId()
      require(itemId.isNotBlank()) { "Item ID required" }
      val cleanName = name.trim().take(80)
      require(cleanName.isNotEmpty()) { "Item name cannot be empty." }
      require(bagWeightKg > 0.0 && bagWeightKg <= 10000.0) { "Bag weight must be > 0." }

      val docRef = userItemsCol(uid).document(itemId)
      docPath = docRef.path
      docRef
        .update(
          mapOf(
            "name" to cleanName,
            "nameLower" to cleanName.lowercase(),
            "bagWeightKg" to StockMath.roundWeight(bagWeightKg),
            "pudaWeightKg" to StockMath.roundWeight(pudaWeightKg.coerceIn(0.0, 10000.0)),
            "unitLabel" to "Katta",
            "notes" to notes.trim().take(200),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteStockItemWithHistory(itemId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items/$itemId"
    return try {
      val uid = requireUserId()
      require(itemId.isNotBlank()) { "Item ID required" }
      val itemRef = userItemsCol(uid).document(itemId)
      docPath = itemRef.path

      val txSnapshots =
        userTxCol(uid).whereEqualTo("itemId", itemId).get().await()

      val ops = mutableListOf(itemRef)
      txSnapshots.documents.forEach { ops.add(it.reference) }

      ops.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { ref -> batch.delete(ref) }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun restoreBackup(
    items: List<StockItem>,
    transactions: List<StockTransaction>,
  ): Result<Int> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stock_items"
    return try {
      val uid = requireUserId()
      var count = 0
      val ops = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

      items.forEach { item ->
        val cleanName = item.name.trim().take(80)
        if (cleanName.isNotEmpty() && item.bagWeightKg > 0.0) {
          val ref =
            if (item.id.isNotBlank() && item.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
              userItemsCol(uid).document(item.id)
            } else {
              userItemsCol(uid).document()
            }
          val payload =
            mapOf(
              "userId" to uid,
              "name" to cleanName,
              "nameLower" to cleanName.lowercase(),
              "bagWeightKg" to StockMath.roundWeight(item.bagWeightKg.coerceIn(0.01, 10000.0)),
              "totalKg" to StockMath.roundWeight(item.totalKg.coerceIn(-10000000.0, 10000000.0)),
              "pudaCount" to item.pudaCount.coerceIn(-1000000L, 1000000L),
              "pudaWeightKg" to StockMath.roundWeight(item.pudaWeightKg.coerceIn(0.0, 10000.0)),
              "unitLabel" to "Katta",
              "notes" to item.notes.trim().take(200),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ops.add(ref to payload)
        }
      }

      transactions.forEach { tx ->
        val cleanName = tx.itemName.trim().take(80)
        val cleanItemId = tx.itemId.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) } ?: ""
        if (cleanName.isNotEmpty() && cleanItemId.isNotEmpty() && tx.bagWeightKg > 0.0) {
          val ref =
            if (tx.id.isNotBlank() && tx.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
              userTxCol(uid).document(tx.id)
            } else {
              userTxCol(uid).document()
            }
          val safeYear = tx.entryYear.coerceIn(2025L, 2036L)
          val payload =
            mapOf(
              "userId" to uid,
              "itemId" to cleanItemId,
              "itemName" to cleanName,
              "itemNameLower" to cleanName.lowercase(),
              "txType" to StockTxType.fromRaw(tx.txType).name,
              "bagWeightKg" to StockMath.roundWeight(tx.bagWeightKg.coerceIn(0.01, 10000.0)),
              "deltaKg" to StockMath.roundWeight(tx.deltaKg.coerceIn(-10000000.0, 10000000.0)),
              "inputNotation" to tx.inputNotation.ifEmpty { "0" }.take(40),
              "pudaCount" to tx.pudaCount.coerceIn(0L, 1000000L),
              "pudaWeightKg" to StockMath.roundWeight(tx.pudaWeightKg.coerceIn(0.0, 10000.0)),
              "balanceAfterKg" to StockMath.roundWeight(tx.balanceAfterKg.coerceIn(-10000000.0, 10000000.0)),
              "balanceAfterNotation" to tx.balanceAfterNotation.ifEmpty { "0.0" }.take(40),
              "remarks" to tx.remarks.take(200),
              "entryYear" to safeYear,
              "entryEpochMs" to tx.entryEpochMs.coerceAtLeast(1L),
              "createdAt" to FieldValue.serverTimestamp(),
            )
          ops.add(ref to payload)
        }
      }

      ops.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { (ref, map) ->
          batch.set(ref, map)
          count++
        }
        batch.commit().await()
      }

      Result.success(count)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }
}
