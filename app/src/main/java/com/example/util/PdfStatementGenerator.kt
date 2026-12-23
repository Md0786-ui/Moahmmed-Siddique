package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.StockItem
import com.example.data.model.StockTransaction
import com.example.data.model.StockTxType
import com.example.domain.StockMath
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedPdfResult(
  val file: File,
  val contentUri: android.net.Uri,
  val pageCount: Int,
)

object PdfStatementGenerator {
  private const val PAGE_WIDTH = 595 // A4 points
  private const val PAGE_HEIGHT = 842
  private const val MARGIN_X = 28f
  private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

  private val navyColor = Color.rgb(15, 41, 66)
  private val goldColor = Color.rgb(200, 138, 43)
  private val emeraldColor = Color.rgb(14, 124, 82)
  private val crimsonColor = Color.rgb(198, 40, 40)
  private val slateText = Color.rgb(72, 88, 108)
  private val darkText = Color.rgb(16, 29, 44)
  private val borderColor = Color.rgb(214, 222, 232)
  private val zebraColor = Color.rgb(246, 248, 251)
  private val headerTint = Color.rgb(237, 241, 247)

  fun generateBankStyleStatement(
    context: Context,
    businessName: String,
    accountHolderEmail: String,
    scopeTitle: String,
    periodLabel: String,
    items: List<StockItem>,
    transactions: List<StockTransaction>,
  ): GeneratedPdfResult {
    val dir = File(context.cacheDir, "statements").apply { mkdirs() }
    val timestampSlug = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val outFile = File(dir, "Digital_Stock_Statement_$timestampSlug.pdf")
    val shopLogoBitmap = ShopLogoStorage.loadLogoBitmap(context)

    val pdf = PdfDocument()
    val sortedTx = transactions.sortedBy { it.entryEpochMs }

    val totalInKg = sortedTx.filter { it.deltaKg > 0 }.sumOf { it.deltaKg }
    val totalOutKg = sortedTx.filter { it.deltaKg < 0 }.sumOf { -it.deltaKg }
    val closingTotalKg = items.sumOf { it.combinedTotalKg() }

    var pageNumber = 1
    var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
    var page = pdf.startPage(pageInfo)
    var canvas = page.canvas

    var y =
      drawFullHeader(
        canvas = canvas,
        businessName = businessName,
        accountHolderEmail = accountHolderEmail,
        scopeTitle = scopeTitle,
        periodLabel = periodLabel,
        itemCount = items.size,
        closingTotalKg = closingTotalKg,
        totalInKg = totalInKg,
        totalOutKg = totalOutKg,
        txCount = sortedTx.size,
        shopLogo = shopLogoBitmap,
      )

    y = drawTableHeader(canvas, y)

    val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val linePaint = Paint().apply {
      color = borderColor
      strokeWidth = 0.7f
    }

    if (sortedTx.isEmpty()) {
      rowPaint.color = slateText
      rowPaint.textSize = 10f
      rowPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
      canvas.drawText(
        "No stock movements recorded for the selected filter/period.",
        MARGIN_X + 8f,
        y + 22f,
        rowPaint,
      )
    } else {
      sortedTx.forEachIndexed { index, tx ->
        val rowHeight = if (tx.remarks.isNotBlank() || tx.pudaCount > 0L) 32f else 24f
        if (y + rowHeight > PAGE_HEIGHT - 56f) {
          drawFooter(canvas, pageNumber)
          pdf.finishPage(page)

          pageNumber++
          pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
          page = pdf.startPage(pageInfo)
          canvas = page.canvas

          y = drawContinuationHeader(canvas, businessName, scopeTitle, periodLabel)
          y = drawTableHeader(canvas, y)
        }

        if (index % 2 == 1) {
          rowPaint.color = zebraColor
          canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + rowHeight, rowPaint)
        }

        drawTransactionRow(canvas, tx, y, rowHeight)
        canvas.drawLine(MARGIN_X, y + rowHeight, PAGE_WIDTH - MARGIN_X, y + rowHeight, linePaint)
        y += rowHeight
      }
    }

    // Closing Summary Banner at end of statement
    if (y + 52f > PAGE_HEIGHT - 48f) {
      drawFooter(canvas, pageNumber)
      pdf.finishPage(page)
      pageNumber++
      pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
      page = pdf.startPage(pageInfo)
      canvas = page.canvas
      y = 40f
    }
    drawClosingSummaryBox(canvas, y + 10f, items, totalInKg, totalOutKg, closingTotalKg)
    drawFooter(canvas, pageNumber)
    pdf.finishPage(page)

    FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
    pdf.close()

    val uri =
      FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        outFile,
      )
    return GeneratedPdfResult(file = outFile, contentUri = uri, pageCount = pageNumber)
  }

  private fun drawFullHeader(
    canvas: Canvas,
    businessName: String,
    accountHolderEmail: String,
    scopeTitle: String,
    periodLabel: String,
    itemCount: Int,
    closingTotalKg: Double,
    totalInKg: Double,
    totalOutKg: Double,
    txCount: Int,
    shopLogo: Bitmap?,
  ): Float {
    val bgPaint = Paint().apply { color = navyColor }
    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 84f, bgPaint)

    val goldPaint = Paint().apply { color = goldColor }
    canvas.drawRect(0f, 84f, PAGE_WIDTH.toFloat(), 88f, goldPaint)

    val textStartX =
      if (shopLogo != null) {
        val logoRect = RectF(MARGIN_X, 18f, MARGIN_X + 48f, 66f)
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(logoRect, 8f, 8f, whitePaint)
        canvas.drawBitmap(shopLogo, null, RectF(logoRect.left + 2f, logoRect.top + 2f, logoRect.right - 2f, logoRect.bottom - 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        MARGIN_X + 60f
      } else {
        MARGIN_X
      }

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 17f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    canvas.drawText(businessName.uppercase(Locale.getDefault()), textStartX, 34f, titlePaint)

    val subPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(218, 227, 238)
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    canvas.drawText(
      "OFFICIAL STOCK ACCOUNT STATEMENT  •  CERTIFIED DIGITAL LEDGER",
      textStartX,
      52f,
      subPaint,
    )

    val generatedStr =
      "Generated: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}"
    canvas.drawText(generatedStr, textStartX, 68f, subPaint)

    // Statement Metadata Box
    var y = 102f
    val boxPaint = Paint().apply {
      color = headerTint
      style = Paint.Style.FILL
    }
    val strokePaint = Paint().apply {
      color = borderColor
      style = Paint.Style.STROKE
      strokeWidth = 1f
    }
    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 66f, boxPaint)
    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 66f, strokePaint)

    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateText
        textSize = 8.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val valPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkText
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val monoBold =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navyColor
        textSize = 10f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }

    val colMid = MARGIN_X + CONTENT_WIDTH * 0.52f
    canvas.drawText("ACCOUNT HOLDER:", MARGIN_X + 10f, y + 16f, labelPaint)
    canvas.drawText(accountHolderEmail.ifBlank { "Authorized Merchant" }, MARGIN_X + 10f, y + 29f, valPaint)
    canvas.drawText("STATEMENT SCOPE:", MARGIN_X + 10f, y + 45f, labelPaint)
    canvas.drawText(scopeTitle, MARGIN_X + 10f, y + 58f, valPaint)

    canvas.drawText("STATEMENT PERIOD:", colMid, y + 16f, labelPaint)
    canvas.drawText(periodLabel, colMid, y + 29f, valPaint)
    canvas.drawText("TOTAL CLOSING STOCK ($itemCount Items / $txCount Entries):", colMid, y + 45f, labelPaint)
    canvas.drawText(
      "${StockMath.formatKg(closingTotalKg)} kg   (In: +${StockMath.formatKg(totalInKg)} | Out: -${StockMath.formatKg(totalOutKg)})",
      colMid,
      y + 58f,
      monoBold,
    )

    return y + 78f
  }

  private fun drawContinuationHeader(
    canvas: Canvas,
    businessName: String,
    scopeTitle: String,
    periodLabel: String,
  ): Float {
    val bgPaint = Paint().apply { color = navyColor }
    canvas.drawRect(MARGIN_X, 24f, PAGE_WIDTH - MARGIN_X, 50f, bgPaint)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 10f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    canvas.drawText(
      "$businessName — Stock Statement ($scopeTitle | $periodLabel)",
      MARGIN_X + 10f,
      40f,
      paint,
    )
    return 60f
  }

  private fun drawTableHeader(canvas: Canvas, y: Float): Float {
    val h = 24f
    val bgPaint = Paint().apply { color = navyColor }
    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + h, bgPaint)

    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 8.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }

    // Column X offsets within 539pt width (28..567)
    canvas.drawText("DATE & TIME", MARGIN_X + 6f, y + 15f, paint)
    canvas.drawText("COMMODITY / PARTICULARS", MARGIN_X + 114f, y + 15f, paint)
    canvas.drawText("IN (+)", MARGIN_X + 308f, y + 15f, paint)
    canvas.drawText("OUT (-)", MARGIN_X + 368f, y + 15f, paint)
    canvas.drawText("BALANCE (KATTA / KG)", MARGIN_X + 430f, y + 15f, paint)

    return y + h
  }

  private fun drawTransactionRow(canvas: Canvas, tx: StockTransaction, y: Float, rowHeight: Float) {
    val datePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkText
        textSize = 7.8f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
      }
    val itemPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkText
        textSize = 8.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val notePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateText
        textSize = 7.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val creditPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = emeraldColor
        textSize = 8.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }
    val debitPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = crimsonColor
        textSize = 8.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }
    val balPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navyColor
        textSize = 8.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }

    val dateStr = StockMath.formatDateOnly(tx.entryEpochMs)
    val timeStr = StockMath.formatTimeOnly(tx.entryEpochMs)
    canvas.drawText(dateStr, MARGIN_X + 6f, y + 11f, datePaint)
    canvas.drawText(timeStr, MARGIN_X + 6f, y + 21f, notePaint)

    val txEnum = StockTxType.fromRaw(tx.txType)
    val title = "${tx.itemName.take(22)} (${txEnum.shortCode})"
    canvas.drawText(title, MARGIN_X + 114f, y + 11f, itemPaint)

    val detailLine =
      buildString {
        append("Entry: ${tx.inputNotation} • Bag ${StockMath.formatKg(tx.bagWeightKg)}kg")
        if (tx.remarks.isNotBlank()) {
          append(" • ${tx.remarks.take(26)}")
        }
      }
    canvas.drawText(detailLine.take(44), MARGIN_X + 114f, y + 22f, notePaint)

    if (tx.deltaKg >= 0) {
      canvas.drawText("+${StockMath.formatKg(tx.deltaKg)}kg", MARGIN_X + 308f, y + 14f, creditPaint)
      canvas.drawText("—", MARGIN_X + 368f, y + 14f, notePaint)
    } else {
      canvas.drawText("—", MARGIN_X + 308f, y + 14f, notePaint)
      canvas.drawText("-${StockMath.formatKg(-tx.deltaKg)}kg", MARGIN_X + 368f, y + 14f, debitPaint)
    }

    canvas.drawText(
      "${tx.balanceAfterNotation} (${StockMath.formatKg(tx.balanceAfterKg)}kg)",
      MARGIN_X + 430f,
      y + 14f,
      balPaint,
    )
  }

  private fun drawClosingSummaryBox(
    canvas: Canvas,
    y: Float,
    items: List<StockItem>,
    totalInKg: Double,
    totalOutKg: Double,
    closingTotalKg: Double,
  ) {
    val bg = Paint().apply { color = headerTint }
    val stroke = Paint().apply {
      color = navyColor
      style = Paint.Style.STROKE
      strokeWidth = 1f
    }
    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 40f, bg)
    canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 40f, stroke)

    val boldPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navyColor
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val monoPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkText
        textSize = 9.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }
    canvas.drawText("STATEMENT TOTALS (${items.size} Active Commodities)", MARGIN_X + 10f, y + 15f, boldPaint)
    canvas.drawText(
      "Total Inward: +${StockMath.formatKg(totalInKg)} kg    |    Total Outward: -${StockMath.formatKg(totalOutKg)} kg    |    Closing Balance: ${StockMath.formatKg(closingTotalKg)} kg",
      MARGIN_X + 10f,
      y + 30f,
      monoPaint,
    )
  }

  private fun drawFooter(canvas: Canvas, pageNumber: Int) {
    val linePaint = Paint().apply {
      color = borderColor
      strokeWidth = 0.8f
    }
    canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 36f, linePaint)
    val footerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateText
        textSize = 8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    canvas.drawText(
      "Digital Stock • Computerized Stock Statement • Valid for 2025–2036 Ledger Archive",
      MARGIN_X,
      PAGE_HEIGHT - 20f,
      footerPaint,
    )
    canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN_X - 40f, PAGE_HEIGHT - 20f, footerPaint)
  }
}
