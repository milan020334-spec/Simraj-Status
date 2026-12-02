package com.example.utils

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.Contribution
import com.example.data.model.EXPENSE_CATEGORY_LABELS
import com.example.data.model.EXTRA_ENTRY_TYPE_LABELS
import com.example.data.model.Expense
import com.example.data.model.ExtraContribution
import com.example.data.model.GUJARATI_MONTHS
import com.example.data.model.GUJARATI_SHORT_MONTHS
import com.example.data.model.House
import com.example.data.model.MonthlyLedger
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.STATUS_LABELS
import com.example.data.model.Society
import com.example.data.model.formatHouseCode
import com.example.data.model.formatHouseId
import com.example.data.model.formatMonthLabel
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun xmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun buildCell(value: Any?): String = when (value) {
        is Number -> """<Cell><Data ss:Type="Number">$value</Data></Cell>"""
        else -> """<Cell><Data ss:Type="String">${xmlEscape(value?.toString().orEmpty())}</Data></Cell>"""
    }

    private fun buildSheet(name: String, rows: List<List<Any?>>): String {
        val sb = StringBuilder()
        sb.append("""<Worksheet ss:Name="${xmlEscape(name)}"><Table>""")
        for (row in rows) {
            sb.append("<Row>")
            for (cell in row) {
                sb.append(buildCell(cell))
            }
            sb.append("</Row>")
        }
        sb.append("</Table></Worksheet>")
        return sb.toString()
    }

    private fun wrapWorkbook(sheets: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append("""<?mso-application progid="Excel.Sheet"?>""")
        append("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" """)
        append("""xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
        for (sheet in sheets) append(sheet)
        append("</Workbook>")
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun exportMonthlyCsv(
        context: Context,
        society: Society,
        monthKey: String,
        houses: List<House>,
        contributionsByHouseId: Map<String, Contribution>,
        monthlyLedger: MonthlyLedger?,
        expenses: List<Expense>,
        extraContributions: List<ExtraContribution>,
    ) {
        val monthExtras = extraContributions.filter { it.monthKey == monthKey }
        val monthExpenses = expenses.filter { it.monthKey == monthKey }
        val lines = mutableListOf("મકાન નં.,રહેવાસી,નક્કી ફાળો,ભરેલ રકમ,સ્થિતિ,માધ્યમ,તારીખ,રસીદ નં.")

        for (i in 1..30) {
            val houseId = formatHouseId(i)
            val ledgerEntry = monthlyLedger?.housesStatus?.get(houseId)
            val h = houses.find { it.houseId == houseId }
            val c = contributionsByHouseId[houseId]
            val code = h?.houseCode ?: ledgerEntry?.houseCode ?: formatHouseCode(i)
            val name = (h?.residentName ?: ledgerEntry?.residentName ?: code).replace(",", " ")
            val expected = c?.expectedAmount ?: h?.monthlyAmount ?: ledgerEntry?.expectedAmount ?: society.defaultMonthlyAmount
            val paid = c?.paidAmount ?: ledgerEntry?.paidAmount ?: 0L
            val status = STATUS_LABELS[c?.status ?: ledgerEntry?.status ?: "pending"] ?: "-"
            val mode = PAYMENT_MODE_LABELS[c?.paymentMode ?: ledgerEntry?.paymentMode ?: "none"] ?: "-"
            val date = c?.paidDate ?: ledgerEntry?.paidDate ?: ""
            val receipt = c?.receiptNo ?: ledgerEntry?.receiptNo ?: ""
            lines.add("$code,$name,$expected,$paid,$status,$mode,$date,$receipt")
        }

        if (monthExtras.isNotEmpty()) {
            lines.add("")
            lines.add("પ્રકાર,મકાન/સ્ત્રોત,નામ,વિગત,રકમ,માધ્યમ,તારીખ,રસીદ નં.,નોંધ")
            for (ex in monthExtras) {
                val src = if (ex.houseNumber > 0) formatHouseCode(ex.houseNumber) else "અન્ય"
                val typeLbl = EXTRA_ENTRY_TYPE_LABELS[ex.entryType] ?: ex.entryType
                val modeLbl = PAYMENT_MODE_LABELS[ex.paymentMode] ?: ex.paymentMode
                lines.add("$typeLbl,$src,${ex.contributorName.replace(",", " ")},${ex.title.replace(",", " ")},${ex.amount},$modeLbl,${ex.entryDate},${ex.receiptNo},${ex.note.replace(",", " ")}")
            }
        }

        lines.add("")
        lines.add("ખર્ચની વિગત,કેટેગરી,રકમ,તારીખ,નોંધ")
        for (exp in monthExpenses) {
            val catLbl = EXPENSE_CATEGORY_LABELS[exp.category] ?: exp.category
            lines.add("${exp.title.replace(",", " ")},$catLbl,${exp.amount},${exp.expenseDate},${exp.note.replace(",", " ")}")
        }

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "falo-report-$monthKey.csv")
        FileOutputStream(file).use { out ->
            out.write("\uFEFF${lines.joinToString("\n")}".toByteArray(Charsets.UTF_8))
        }
        shareFile(context, file, "text/csv", "માસિક CSV રિપોર્ટ શેર/સેવ કરો")
    }

    fun exportMonthlyExcel(
        context: Context,
        society: Society,
        monthKey: String,
        houses: List<House>,
        contributionsByHouseId: Map<String, Contribution>,
        monthlyLedger: MonthlyLedger?,
        expenses: List<Expense>,
        extraContributions: List<ExtraContribution>,
    ) {
        val monthExtras = extraContributions.filter { it.monthKey == monthKey }
        val extraByHouse = mutableMapOf<Int, Long>()
        var sumExtras = 0L
        for (ex in monthExtras) {
            sumExtras += ex.amount
            if (ex.houseNumber in 1..30) {
                extraByHouse[ex.houseNumber] = (extraByHouse[ex.houseNumber] ?: 0L) + ex.amount
            }
        }

        val houseRows = mutableListOf<List<Any?>>(
            listOf(
                "મકાન નં.", "મકાન કોડ", "રહેવાસીનું નામ", "નક્કી ફાળો (₹)",
                "ભરેલ માસિક ફાળો (₹)", "વધારાનો ફાળો (₹)", "બાકી રકમ (₹)",
                "સ્થિતિ", "રસીદ નં.", "માધ્યમ", "તારીખ", "નોંધ"
            )
        )
        var sumExpected = 0L
        var sumPaid = 0L
        var sumPending = 0L

        for (i in 1..30) {
            val houseId = formatHouseId(i)
            val h = houses.find { it.houseId == houseId }
            val c = contributionsByHouseId[houseId]
            val ledgerEntry = monthlyLedger?.housesStatus?.get(houseId)
            val houseCode = h?.houseCode ?: ledgerEntry?.houseCode ?: formatHouseCode(i)
            val residentName = h?.residentName ?: ledgerEntry?.residentName ?: "$houseCode પરિવાર"
            val expected = c?.expectedAmount ?: h?.monthlyAmount ?: ledgerEntry?.expectedAmount ?: society.defaultMonthlyAmount
            val paid = c?.paidAmount ?: ledgerEntry?.paidAmount ?: 0L
            val extraForHouse = extraByHouse[i] ?: 0L
            val pending = maxOf(0L, expected - paid)
            val status = STATUS_LABELS[c?.status ?: ledgerEntry?.status ?: "pending"] ?: "-"
            val receiptNo = (c?.receiptNo ?: ledgerEntry?.receiptNo ?: "").ifBlank { "-" }
            val mode = PAYMENT_MODE_LABELS[c?.paymentMode ?: ledgerEntry?.paymentMode ?: "none"] ?: "-"
            val paidDate = (c?.paidDate ?: ledgerEntry?.paidDate ?: "").ifBlank { "-" }
            val note = c?.note ?: ""

            sumExpected += expected
            sumPaid += paid
            sumPending += pending
            houseRows.add(listOf(i, houseCode, residentName, expected, paid, extraForHouse, pending, status, receiptNo, mode, paidDate, note))
        }
        houseRows.add(listOf("કુલ", "૩૦ મકાન", formatMonthLabel(monthKey), sumExpected, sumPaid, sumExtras, sumPending, "", "", "", "", ""))

        val monthExpenses = expenses.filter { it.monthKey == monthKey }
        val totalExpenses = monthExpenses.sumOf { it.amount }
        val totalIncome = sumPaid + sumExtras

        val expenseRows = mutableListOf<List<Any?>>(
            listOf("ક્રમ", "ખર્ચની વિગત", "કેટેગરી", "રકમ (₹)", "તારીખ", "નોંધ")
        )
        monthExpenses.forEachIndexed { idx, e ->
            expenseRows.add(listOf(idx + 1, e.title, EXPENSE_CATEGORY_LABELS[e.category] ?: e.category, e.amount, e.expenseDate.ifBlank { "-" }, e.note))
        }
        expenseRows.add(listOf("", "", "", "", "", ""))
        expenseRows.add(listOf("", "માસિક નિયમિત ફાળો", formatMonthLabel(monthKey), sumPaid, "", ""))
        expenseRows.add(listOf("", "વધારાનો ફાળો અને અન્ય રકમ", formatMonthLabel(monthKey), sumExtras, "", ""))
        expenseRows.add(listOf("", "કુલ માસિક આવક", formatMonthLabel(monthKey), totalIncome, "", ""))
        expenseRows.add(listOf("", "કુલ માસિક ખર્ચ", formatMonthLabel(monthKey), totalExpenses, "", ""))
        expenseRows.add(listOf("", "ચોખ્ખી બચત", formatMonthLabel(monthKey), totalIncome - totalExpenses, "", ""))

        val extraRows = mutableListOf<List<Any?>>(
            listOf("ક્રમ", "પ્રકાર", "મકાન", "નામ", "વિગત", "રકમ (₹)", "રસીદ નં.", "માધ્યમ", "તારીખ", "નોંધ")
        )
        if (monthExtras.isEmpty()) {
            extraRows.add(listOf("-", "કોઈ એન્ટ્રી નથી", "-", "-", "-", 0, "-", "-", "-", ""))
        } else {
            monthExtras.forEachIndexed { idx, ex ->
                extraRows.add(
                    listOf(
                        idx + 1,
                        EXTRA_ENTRY_TYPE_LABELS[ex.entryType] ?: ex.entryType,
                        if (ex.houseNumber > 0) formatHouseCode(ex.houseNumber) else "અન્ય",
                        ex.contributorName,
                        ex.title,
                        ex.amount,
                        ex.receiptNo.ifBlank { "-" },
                        PAYMENT_MODE_LABELS[ex.paymentMode] ?: ex.paymentMode,
                        ex.entryDate.ifBlank { "-" },
                        ex.note,
                    )
                )
            }
        }

        val workbook = wrapWorkbook(
            listOf(
                buildSheet("મહિનાનો ફાળો", houseRows),
                buildSheet("ખર્ચ અને હિસાબ", expenseRows),
                buildSheet("વધારાનો ફાળો", extraRows),
            )
        )

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "Falo_$monthKey.xls")
        FileOutputStream(file).use { out ->
            out.write(workbook.toByteArray(Charsets.UTF_8))
        }
        shareFile(context, file, "application/vnd.ms-excel", "મહિનાની Excel ફાઇલ શેર/સેવ કરો")
    }

    fun exportAnnualExcel(
        context: Context,
        society: Society,
        year: Int,
        houses: List<House>,
        ledgersByMonth: Map<String, MonthlyLedger>,
        contributionsByMonthAndHouse: Map<String, Map<String, Contribution>>,
        expenses: List<Expense>,
        extraContributions: List<ExtraContribution>,
    ) {
        val yearExtras = extraContributions.filter { it.monthKey.startsWith("$year-") }
        val matrixHeader = mutableListOf<Any?>("મકાન નં.", "રહેવાસીનું નામ")
        matrixHeader.addAll(GUJARATI_SHORT_MONTHS)
        matrixHeader.addAll(listOf("કુલ માસિક જમા (₹)", "વધારાનો ફાળો (₹)", "વાર્ષિક અપેક્ષિત (₹)", "કુલ બાકી (₹)"))

        val matrixRows = mutableListOf<List<Any?>>(matrixHeader)
        val monthTotals = LongArray(12)
        var grandPaid = 0L
        var grandExpected = 0L
        var grandExtras = 0L

        for (i in 1..30) {
            val houseId = formatHouseId(i)
            val h = houses.find { it.houseId == houseId }
            val houseCode = h?.houseCode ?: formatHouseCode(i)
            var residentName = h?.residentName ?: "$houseCode પરિવાર"
            if (h == null) {
                for (m in 1..12) {
                    val mk = "$year-${m.toString().padStart(2, '0')}"
                    val entryName = ledgersByMonth[mk]?.housesStatus?.get(houseId)?.residentName
                    if (!entryName.isNullOrBlank()) {
                        residentName = entryName
                        break
                    }
                }
            }

            val row = mutableListOf<Any?>(i, residentName)
            var housePaidSum = 0L
            var houseExpectedSum = 0L
            for (m in 1..12) {
                val mk = "$year-${m.toString().padStart(2, '0')}"
                val contrib = contributionsByMonthAndHouse[mk]?.get(houseId)
                val ledgerEntry = ledgersByMonth[mk]?.housesStatus?.get(houseId)
                val paid = contrib?.paidAmount ?: ledgerEntry?.paidAmount ?: 0L
                val expected = contrib?.expectedAmount ?: ledgerEntry?.expectedAmount ?: h?.monthlyAmount ?: society.defaultMonthlyAmount
                row.add(paid)
                housePaidSum += paid
                houseExpectedSum += expected
                monthTotals[m - 1] += paid
            }
            val houseExtraSum = yearExtras.filter { it.houseNumber == i }.sumOf { it.amount }
            row.add(housePaidSum)
            row.add(houseExtraSum)
            row.add(houseExpectedSum)
            row.add(maxOf(0L, houseExpectedSum - housePaidSum))

            grandPaid += housePaidSum
            grandExpected += houseExpectedSum
            grandExtras += houseExtraSum
            matrixRows.add(row)
        }

        val totalRow = mutableListOf<Any?>("કુલ", "વાર્ષિક સરવાળો ($year)")
        for (m in 0 until 12) totalRow.add(monthTotals[m])
        totalRow.addAll(listOf(grandPaid, grandExtras, grandExpected, maxOf(0L, grandExpected - grandPaid)))
        matrixRows.add(totalRow)

        val summaryRows = mutableListOf<List<Any?>>(
            listOf("મહિનો", "ભરાયેલા મકાન", "બાકી મકાન", "માસિક ફાળો (₹)", "વધારાનો / અન્ય ફાળો (₹)", "કુલ આવક (₹)", "કુલ ખર્ચ (₹)", "ચોખ્ખી બચત (₹)")
        )
        var yearlyRegular = 0L
        var yearlyExtra = 0L
        var yearlyExpense = 0L

        for (m in 1..12) {
            val mk = "$year-${m.toString().padStart(2, '0')}"
            val ledger = ledgersByMonth[mk]
            val contribs = contributionsByMonthAndHouse[mk]
            var paidCount = 0
            var monthRegular = 0L
            if (!contribs.isNullOrEmpty()) {
                for (c in contribs.values) {
                    monthRegular += c.paidAmount
                    if (c.status == "paid") paidCount += 1
                }
            } else if (ledger != null) {
                monthRegular = ledger.totalCollected
                paidCount = ledger.paidCount
            }
            val monthExtra = yearExtras.filter { it.monthKey == mk }.sumOf { it.amount }
            val monthExp = expenses.filter { it.monthKey == mk }.sumOf { it.amount }
            yearlyRegular += monthRegular
            yearlyExtra += monthExtra
            yearlyExpense += monthExp
            summaryRows.add(
                listOf(
                    "${GUJARATI_MONTHS[m - 1]} $year",
                    paidCount,
                    30 - paidCount,
                    monthRegular,
                    monthExtra,
                    monthRegular + monthExtra,
                    monthExp,
                    monthRegular + monthExtra - monthExp,
                )
            )
        }
        summaryRows.add(
            listOf("કુલ વાર્ષિક ($year)", "", "", yearlyRegular, yearlyExtra, yearlyRegular + yearlyExtra, yearlyExpense, yearlyRegular + yearlyExtra - yearlyExpense)
        )

        val sheets = mutableListOf(
            buildSheet("વાર્ષિક ૩૦ મકાન", matrixRows),
            buildSheet("વાર્ષિક સારાંશ", summaryRows),
        )
        if (yearExtras.isNotEmpty()) {
            val yearExtraRows = mutableListOf<List<Any?>>(
                listOf("ક્રમ", "મહિનો", "પ્રકાર", "મકાન", "નામ", "વિગત", "રકમ (₹)", "રસીદ નં.", "માધ્યમ", "તારીખ", "નોંધ")
            )
            yearExtras.forEachIndexed { idx, ex ->
                yearExtraRows.add(
                    listOf(
                        idx + 1,
                        formatMonthLabel(ex.monthKey),
                        EXTRA_ENTRY_TYPE_LABELS[ex.entryType] ?: ex.entryType,
                        if (ex.houseNumber > 0) formatHouseCode(ex.houseNumber) else "અન્ય",
                        ex.contributorName,
                        ex.title,
                        ex.amount,
                        ex.receiptNo.ifBlank { "-" },
                        PAYMENT_MODE_LABELS[ex.paymentMode] ?: ex.paymentMode,
                        ex.entryDate.ifBlank { "-" },
                        ex.note,
                    )
                )
            }
            sheets.add(buildSheet("વધારાનો અને અન્ય ફાળો", yearExtraRows))
        }

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "Varshik_Falo_$year.xls")
        FileOutputStream(file).use { out ->
            out.write(wrapWorkbook(sheets).toByteArray(Charsets.UTF_8))
        }
        shareFile(context, file, "application/vnd.ms-excel", "વાર્ષિક Excel ફાઇલ શેર/સેવ કરો")
    }
}
