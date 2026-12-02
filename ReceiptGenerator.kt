package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.ReceiptData
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import java.io.File
import java.io.FileOutputStream

object ReceiptGenerator {

    private fun wrapTextLines(
        paint: Paint,
        text: String,
        maxWidth: Float,
        maxLines: Int = 3,
    ): List<String> {
        val words = text.trim().ifBlank { "-" }.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("-")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    if (lines.size >= maxLines) {
                        current = ""
                        break
                    }
                    current = word
                } else {
                    lines.add(word)
                    if (lines.size >= maxLines) {
                        current = ""
                        break
                    }
                    current = ""
                }
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines.add(current)
        }
        return lines.ifEmpty { listOf("-") }
    }

    fun renderReceiptBitmap(context: Context, receipt: ReceiptData): Bitmap {
        val scale = 2
        val width = 800f

        val gujTypeface = ResourcesCompat.getFont(context, R.font.noto_sans_gujarati) ?: Typeface.DEFAULT
        val monoTypeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

        val rows = mutableListOf<Pair<String, String>>().apply {
            if (receipt.subtitle.isNotBlank()) add("વિગત / પ્રકાર" to receipt.subtitle)
            add("મકાન / સ્ત્રોત" to receipt.houseCode)
            add("નામ / રહેવાસી" to receipt.residentName)
            add("માસ / વર્ષ" to formatMonthLabel(receipt.monthKey))
            add("ભર્યાની તારીખ" to receipt.paidDate.ifBlank { "-" })
            add("ચુકવણીનું માધ્યમ" to (PAYMENT_MODE_LABELS[receipt.paymentMode] ?: "-"))
            if (receipt.note.isNotBlank()) add("નોંધ" to receipt.note)
        }

        val valueMeasurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
            textSize = 20f
        }
        val wrappedRows = rows.map { (label, value) ->
            label to wrapTextLines(valueMeasurePaint, value, 410f, 3)
        }

        val rowsHeight = wrappedRows.sumOf { (_, lines) ->
            maxOf(54, 28 + lines.size * 26)
        }.toFloat()
        val headerHeight = 148f
        val totalBoxTop = headerHeight + 36f + rowsHeight + 16f
        val height = maxOf(680f, totalBoxTop + 144f)

        val bitmap = Bitmap.createBitmap(
            (width * scale).toInt(),
            (height * scale).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale.toFloat(), scale.toFloat())

        // Background
        canvas.drawColor(Color.WHITE)

        // Subtle outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 2f
        }
        canvas.drawRect(1f, 1f, width - 1f, height - 1f, borderPaint)

        // Header band
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
        }
        canvas.drawRect(0f, 0f, width, headerHeight, headerPaint)

        // Society logo badge top-right
        runCatching {
            val logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.img_society_logo)
            if (logoBmp != null) {
                val badgeW = 100f
                val badgeH = 56f
                val badgeX = width - 44f - badgeW
                val badgeY = 42f
                val rect = RectF(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawRoundRect(rect, 10f, 10f, bgPaint)
                canvas.drawBitmap(logoBmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }

        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFBF1")
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
            textSize = 18f
        }
        val subtitleText = if (receipt.subtitle.isNotBlank()) {
            "મંજૂર રસીદ · ${receipt.subtitle}"
        } else {
            "મંજૂર રસીદ · ફાળો જમા"
        }
        canvas.drawText(subtitleText, 44f, 48f, headerSubPaint)

        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
            textSize = 27f
        }
        canvas.drawText(receipt.societyName, 44f, 88f, headerTitlePaint)

        val headerReceiptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            typeface = monoTypeface
            textSize = 16f
        }
        canvas.drawText("રસીદ નં: ${receipt.receiptNo.ifBlank { "-" }}", 44f, 120f, headerReceiptPaint)

        // Detail rows
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            typeface = gujTypeface
            textSize = 19f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
            textSize = 19f
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        var y = headerHeight + 52f
        for ((label, lines) in wrappedRows) {
            canvas.drawText(label, 44f, y, labelPaint)
            lines.forEachIndexed { idx, line ->
                canvas.drawText(line, width - 44f, y + idx * 25f, valuePaint)
            }
            val rowH = maxOf(54, 28 + lines.size * 26).toFloat()
            val divY = y + rowH - 28f
            canvas.drawLine(44f, divY, width - 44f, divY, dividerPaint)
            y += rowH
        }

        // Total box
        val boxY = maxOf(y + 10f, totalBoxTop)
        val boxRect = RectF(44f, boxY, width - 44f, boxY + 88f)
        val boxFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F0FDFA") }
        val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#99F6E4")
            strokeWidth = 2f
        }
        canvas.drawRoundRect(boxRect, 14f, 14f, boxFill)
        canvas.drawRoundRect(boxRect, 14f, 14f, boxStroke)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
            textSize = 20f
        }
        canvas.drawText("જમા થયેલ કુલ રકમ", 68f, boxY + 52f, totalLabelPaint)

        val totalValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            typeface = Typeface.create(monoTypeface, Typeface.BOLD)
            textSize = 32f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(formatINR(receipt.paidAmount), width - 68f, boxY + 56f, totalValuePaint)

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            typeface = gujTypeface
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "${receipt.societyName} · સત્તાવાર ડિજિટલ રસીદ",
            width / 2f,
            height - 20f,
            footerPaint
        )

        return bitmap
    }

    fun shareReceiptPng(context: Context, receipt: ReceiptData, preferWhatsApp: Boolean): Boolean {
        return runCatching {
            val bitmap = renderReceiptBitmap(context, receipt)
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val houseTag = if (receipt.houseNumber > 0) "M${receipt.houseNumber}" else "Extra"
            val file = File(dir, "Receipt_${receipt.monthKey}_$houseTag.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (preferWhatsApp) {
                val waIntent = Intent(shareIntent).setPackage("com.whatsapp")
                val pm = context.packageManager
                if (waIntent.resolveActivity(pm) != null) {
                    context.startActivity(waIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    return@runCatching true
                }
            }
            val chooser = Intent.createChooser(shareIntent, "રસીદ ફોટો મોકલો / સેવ કરો").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun printReceiptPdf(context: Context, receipt: ReceiptData) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Receipt_${receipt.monthKey}_M${receipt.houseNumber}"
        val bitmap = renderReceiptBitmap(context, receipt)

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                val pdfDoc = PrintedPdfDocument(
                    context,
                    PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                )
                try {
                    val page = pdfDoc.startPage(0)
                    val pageCanvas = page.canvas
                    val margin = 36f
                    val availW = pageCanvas.width - margin * 2
                    val scale = availW / bitmap.width.toFloat()
                    val destH = bitmap.height * scale
                    val destRect = RectF(margin, margin, margin + availW, margin + destH)
                    pageCanvas.drawBitmap(bitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                    pdfDoc.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdfDoc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    pdfDoc.close()
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
