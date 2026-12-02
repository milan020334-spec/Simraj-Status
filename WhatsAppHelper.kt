package com.example.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.PriorDueMonth
import com.example.data.model.formatHouseCode
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import java.net.URLEncoder
import java.util.Calendar

const val DEFAULT_MONTH_END_NOTICE =
    "દરેક સભ્યને વિનંતી છે કે દર મહિનાની 10 તારીખ સુધીમાં માસિક ફાળો જમા કરાવવો."

object WhatsAppHelper {

    fun formatWhatsAppPhone(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        if (digits.length == 10) return "91$digits"
        if (digits.length == 11 && digits.startsWith("0")) return "91${digits.drop(1)}"
        return digits
    }

    fun isMonthEndPeriod(): Boolean {
        val cal = Calendar.getInstance()
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return cal.get(Calendar.DAY_OF_MONTH) >= lastDay - 4
    }

    fun buildPendingReminderMessage(
        societyName: String,
        houseNumber: Int,
        residentName: String,
        monthKey: String,
        pendingAmount: Long,
        upiId: String = "",
        priorDues: List<PriorDueMonth> = emptyList(),
    ): String {
        val houseCode = formatHouseCode(houseNumber)
        val upiLine = if (upiId.isNotBlank()) "\nUPI ID: $upiId" else ""
        val priorTotal = priorDues.sumOf { it.pendingAmount }
        val priorSummary = priorDues.joinToString(", ") {
            "${formatMonthLabel(it.monthKey)} (${formatINR(it.pendingAmount)})"
        }

        if (pendingAmount <= 0L && priorTotal > 0L) {
            return buildString {
                append("નમસ્તે $residentName ($houseCode),\n")
                append("*$societyName* નો આગળના બાકી મહિના ($priorSummary) નો કુલ માસિક ફાળો *${formatINR(priorTotal)}* જમા કરાવવાનો બાકી છે.\n")
                append("કૃપા કરીને વહેલી તકે ફાળો જમા કરાવવા વિનંતી.$upiLine\n")
                append("આભાર.")
            }
        }

        val priorLine = if (priorTotal > 0L) {
            "\nસાથે આગળના બાકી મહિના: $priorSummary.\nકુલ બાકી રકમ: *${formatINR(pendingAmount + priorTotal)}*."
        } else ""

        return buildString {
            append("નમસ્તે $residentName ($houseCode),\n")
            append("*$societyName* નો *${formatMonthLabel(monthKey)}* મહિનાનો માસિક ફાળો *${formatINR(pendingAmount)}* જમા કરાવવાનો બાકી છે.$priorLine\n")
            append("કૃપા કરીને વહેલી તકે ફાળો જમા કરાવવા વિનંતી.$upiLine\n")
            append("આભાર.")
        }
    }

    fun buildMonthEndAnnouncementMessage(
        societyName: String,
        upcomingMonthKey: String,
        messageText: String,
        upiId: String,
        includeHeaderAndUpi: Boolean,
    ): String {
        val coreText = messageText.trim().ifBlank { DEFAULT_MONTH_END_NOTICE }
        if (!includeHeaderAndUpi) return coreText
        val upiLine = if (upiId.isNotBlank()) "\nUPI ID: $upiId" else ""
        return buildString {
            append("*$societyName*\n")
            append("*${formatMonthLabel(upcomingMonthKey)} — માસિક ફાળાની સૂચના*\n\n")
            append("$coreText$upiLine\n")
            append("આભાર.")
        }
    }

    fun buildReceiptWhatsAppMessage(
        societyName: String,
        houseNumber: Int,
        houseCode: String,
        residentName: String,
        monthKey: String,
        paidAmount: Long,
        paymentMode: String,
        paidDate: String,
        receiptNo: String,
        subtitle: String = "",
    ): String {
        val houseLabel = if (houseNumber > 0) formatHouseCode(houseNumber) else houseCode.ifBlank { "અન્ય / ખાસ ફાળો" }
        val titleLine = if (subtitle.isNotBlank()) "વિગત: $subtitle\n" else ""
        val modeLabel = PAYMENT_MODE_LABELS[paymentMode] ?: paymentMode
        return buildString {
            append("*$societyName — ફાળાની રસીદ*\n")
            append("રસીદ નં: ${receiptNo.ifBlank { "-" }}\n")
            append(titleLine)
            append("મકાન / સ્ત્રોત: $houseLabel ($residentName)\n")
            append("માસ: ${formatMonthLabel(monthKey)}\n")
            append("જમા રકમ: *${formatINR(paidAmount)}* ($modeLabel)\n")
            append("તારીખ: ${paidDate.ifBlank { "-" }}\n")
            append("આભાર!")
        }
    }

    fun openWhatsAppUrl(context: Context, rawPhone: String, message: String? = null) {
        val cleanPhone = formatWhatsAppPhone(rawPhone)
        val url = if (message.isNullOrBlank()) {
            if (cleanPhone.isNotEmpty()) "https://wa.me/$cleanPhone" else "https://wa.me/"
        } else {
            val encoded = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
            if (cleanPhone.isNotEmpty()) "https://wa.me/$cleanPhone?text=$encoded"
            else "https://wa.me/?text=$encoded"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
