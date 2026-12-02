package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

val BOOTSTRAP_ADMIN_EMAILS = setOf(
    "milan.020334@gmail.com",
)

object SchemaLimits {
    const val SOCIETY_NAME_MAX = 80
    const val UPI_ID_MAX = 80
    const val NOTICE_MAX = 300
    const val DISPLAY_NAME_MAX = 80
    const val HOUSE_CODE_MAX = 16
    const val RESIDENT_NAME_MAX = 80
    const val PHONE_MAX = 20
    const val NOTE_MAX = 200
    const val RECEIPT_NO_MAX = 32
    const val REF_NO_MAX = 60
    const val EXPENSE_TITLE_MAX = 100
    const val AMOUNT_MAX = 100000
    const val EXPENSE_AMOUNT_MAX = 500000
}

val GUJARATI_MONTHS = listOf(
    "જાન્યુઆરી",
    "ફેબ્રુઆરી",
    "માર્ચ",
    "એપ્રિલ",
    "મે",
    "જૂન",
    "જુલાઈ",
    "ઓગસ્ટ",
    "સપ્ટેમ્બર",
    "ઓક્ટોબર",
    "નવેમ્બર",
    "ડિસેમ્બર",
)

val GUJARATI_SHORT_MONTHS = listOf(
    "જાન્યુ",
    "ફેબ્રુ",
    "માર્ચ",
    "એપ્રિલ",
    "મે",
    "જૂન",
    "જુલાઈ",
    "ઓગસ્ટ",
    "સપ્ટે",
    "ઓક્ટો",
    "નવે",
    "ડિસે",
)

val PAYMENT_MODE_LABELS = mapOf(
    "cash" to "રોકડ",
    "upi" to "UPI",
    "bank" to "બેંક",
    "none" to "-",
)

val STATUS_LABELS = mapOf(
    "paid" to "ભરાયેલ",
    "pending" to "બાકી",
    "partial" to "અપૂર્ણ",
)

val EXPENSE_CATEGORY_LABELS = linkedMapOf(
    "safai" to "સફાઈ",
    "light" to "લાઇટ બિલ",
    "water" to "પાણી",
    "watchman" to "વોચમેન",
    "repair" to "રિપેરિંગ",
    "other" to "અન્ય",
)

val EXTRA_ENTRY_TYPE_LABELS = mapOf(
    "extra_falo" to "વધારાનો ફાળો",
    "other_amount" to "બીજી / અન્ય રકમ",
)

val PRESET_EXTRA_TITLES = listOf(
    "વધારાનો ફાળો",
    "નવરાત્રી ઉત્સવ",
    "ગણેશ ઉત્સવ",
    "ઉત્સવ ફાળો",
    "ખાસ ફંડ",
    "સમારકામ ફાળો",
    "દાન / ભેટ",
)

@Keep
@IgnoreExtraProperties
data class Society(
    val name: String = "",
    val defaultMonthlyAmount: Long = 500L,
    val totalHouses: Long = 30L,
    val upiId: String = "",
    val adminNotice: String = "",
    val updatedBy: String = "",
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val linkedHouseNumber: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    val uid: String = "",
    val email: String = "",
    val phone: String = "",
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminRole(
    val uid: String = "",
    val label: String = "",
    val grantedBy: String = "",
    val grantedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class House(
    val houseId: String = "",
    val houseNumber: Int = 0,
    val houseCode: String = "",
    val residentName: String = "",
    val monthlyAmount: Long = 500L,
    val memberUid: String = "",
    @get:PropertyName("isActive")
    @PropertyName("isActive")
    val isActive: Boolean = true,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class HouseContact(
    val houseId: String = "",
    val phone: String = "",
    val notes: String = "",
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Contribution(
    val contributionId: String = "",
    val monthKey: String = "",
    val houseId: String = "",
    val houseNumber: Int = 0,
    val residentName: String = "",
    val memberUid: String = "",
    val expectedAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val status: String = "pending",
    val paymentMode: String = "none",
    val receiptNo: String = "",
    val note: String = "",
    val paidDate: String = "",
    val recordedBy: String = "",
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class HouseLedgerSummary(
    val houseNumber: Int = 0,
    val houseCode: String = "",
    val residentName: String = "",
    val status: String = "pending",
    val expectedAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val paymentMode: String = "none",
    val paidDate: String = "",
    val receiptNo: String = "",
)

@Keep
@IgnoreExtraProperties
data class MonthlyLedger(
    val monthKey: String = "",
    val totalExpected: Long = 0L,
    val totalCollected: Long = 0L,
    val paidCount: Int = 0,
    val pendingCount: Int = 0,
    val housesStatus: Map<String, HouseLedgerSummary> = emptyMap(),
    val updatedBy: String = "",
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentRequest(
    val requestId: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val houseId: String = "",
    val houseNumber: Int = 0,
    val monthKey: String = "",
    val amount: Long = 0L,
    val paymentMode: String = "upi",
    val referenceNo: String = "",
    val note: String = "",
    val status: String = "pending",
    val reviewedBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Expense(
    val expenseId: String = "",
    val monthKey: String = "",
    val title: String = "",
    val category: String = "safai",
    val amount: Long = 0L,
    val expenseDate: String = "",
    val note: String = "",
    val visibility: String = "society",
    val createdBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ExtraContribution(
    val entryId: String = "",
    val monthKey: String = "",
    val houseNumber: Int = 0,
    val contributorName: String = "",
    val entryType: String = "extra_falo",
    val title: String = "",
    val amount: Long = 0L,
    val paymentMode: String = "cash",
    val receiptNo: String = "",
    val entryDate: String = "",
    val note: String = "",
    val visibility: String = "society",
    val createdBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

data class ReceiptData(
    val societyName: String,
    val houseNumber: Int,
    val houseCode: String,
    val residentName: String,
    val monthKey: String,
    val paidAmount: Long,
    val paymentMode: String,
    val paidDate: String,
    val receiptNo: String,
    val note: String = "",
    val phone: String = "",
    val subtitle: String = "",
)

data class PriorDueMonth(
    val monthKey: String,
    val pendingAmount: Long,
)

data class HousePriorPending(
    val row: HouseLedgerSummary,
    val totalPending: Long,
    val months: List<PriorDueMonth>,
)

data class SixMonthChartPoint(
    val monthKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val regular: Long,
    val extra: Long,
    val total: Long,
    val paidCount: Int,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun formatHouseId(num: Int): String {
    val clamped = num.coerceIn(1, 30)
    return "house_${clamped.toString().padStart(2, '0')}"
}

fun formatHouseCode(num: Int): String {
    val clamped = num.coerceIn(1, 30)
    return "મકાન ${clamped.toString().padStart(2, '0')}"
}

fun getCurrentMonthKey(): String {
    val cal = Calendar.getInstance()
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    return "$y-${m.toString().padStart(2, '0')}"
}

fun formatMonthLabel(monthKey: String): String {
    val parts = monthKey.split("-")
    if (parts.size != 2) return monthKey
    val yStr = parts[0]
    val mIdx = (parts[1].toIntOrNull() ?: 1) - 1
    val monthName = GUJARATI_MONTHS.getOrNull(mIdx) ?: parts[1]
    return "$monthName $yStr"
}

fun formatShortMonthLabel(monthKey: String): String {
    val parts = monthKey.split("-")
    if (parts.size != 2) return monthKey
    val yStr = parts[0].takeLast(2)
    val mIdx = ((parts[1].toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
    val name = GUJARATI_MONTHS[mIdx]
    return "$name '$yStr"
}

fun shiftMonthKey(monthKey: String, delta: Int): String {
    val parts = monthKey.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
    val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m)
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, delta)
    }
    val ny = cal.get(Calendar.YEAR)
    val nm = cal.get(Calendar.MONTH) + 1
    return "$ny-${nm.toString().padStart(2, '0')}"
}

private val indianNumberFormat: NumberFormat by lazy {
    NumberFormat.getNumberInstance(Locale("en", "IN"))
}

fun formatINR(amount: Number): String {
    return "₹${indianNumberFormat.format(amount.toLong())}"
}

fun getTodayIsoDate(): String {
    val cal = Calendar.getInstance()
    val y = cal.get(Calendar.YEAR)
    val m = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
    val d = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
    return "$y-$m-$d"
}

fun clampStr(value: String, maxLen: Int): String {
    return value.trim().take(maxLen)
}

fun formatMultiMonthNoteTag(monthCount: Int, userNote: String): String {
    val count = monthCount.coerceIn(1, 12)
    val trimmed = userNote.trim()
    if (count <= 1) return clampStr(trimmed, SchemaLimits.NOTE_MAX)
    val prefix = "[$count મહિના]"
    return clampStr(if (trimmed.isNotEmpty()) "$prefix $trimmed" else prefix, SchemaLimits.NOTE_MAX)
}

private val MULTI_MONTH_TAG_REGEX = Regex("""^\[(\d{1,2})\s*મહિના\]\s*(.*)$""")

fun parseMultiMonthNoteTag(note: String): Pair<Int, String> {
    val raw = note.trim()
    val match = MULTI_MONTH_TAG_REGEX.matchEntire(raw) ?: return 1 to raw
    val count = (match.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 12)
    val clean = match.groupValues[2].trim()
    return count to clean
}
