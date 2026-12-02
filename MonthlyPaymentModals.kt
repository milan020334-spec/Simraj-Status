package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Contribution
import com.example.data.model.EXTRA_ENTRY_TYPE_LABELS
import com.example.data.model.House
import com.example.data.model.HouseLedgerSummary
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.PriorDueMonth
import com.example.data.model.ReceiptData
import com.example.data.model.STATUS_LABELS
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.formatHouseCode
import com.example.data.model.formatHouseId
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.formatMultiMonthNoteTag
import com.example.data.model.getTodayIsoDate
import com.example.data.model.shiftMonthKey
import com.example.ui.theme.MonoFontFamily
import com.example.utils.WhatsAppHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPaymentDialog(
    houseNum: Int,
    monthKey: String,
    society: Society,
    row: HouseLedgerSummary,
    existingContrib: Contribution?,
    house: House?,
    savedPhone: String,
    priorDues: List<PriorDueMonth>,
    availableExtraTitles: List<String>,
    onAddDynamicTitle: (String, (String) -> Unit) -> Unit,
    onJumpToMonth: (String) -> Unit,
    onOpenReceipt: (ReceiptData) -> Unit,
    onSave: suspend (
        startMonthKey: String,
        monthCount: Int,
        house: House,
        paidAmount: Long,
        expectedAmount: Long,
        status: String,
        paymentMode: String,
        paidDate: String,
        note: String,
        receiptNo: String,
        extraAmount: Long,
        extraEntryType: String,
        extraTitle: String,
    ) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    fun suggestReceiptNo(num: Int): String =
        "RCP-${monthKey.replace("-", "")}-${num.toString().padStart(2, '0')}"

    var formStatus by remember(houseNum, monthKey) {
        mutableStateOf(if (row.status == "pending") "paid" else row.status)
    }
    var formExpected by remember(houseNum, monthKey) {
        mutableStateOf(row.expectedAmount.toString())
    }
    var formPaid by remember(houseNum, monthKey) {
        mutableStateOf((if (row.status == "pending") row.expectedAmount else row.paidAmount).toString())
    }
    var formMode by remember(houseNum, monthKey) {
        mutableStateOf(if (row.paymentMode == "none") "cash" else row.paymentMode)
    }
    var formDate by remember(houseNum, monthKey) {
        mutableStateOf(row.paidDate.ifBlank { getTodayIsoDate() })
    }
    var formReceiptNo by remember(houseNum, monthKey) {
        mutableStateOf(
            existingContrib?.receiptNo?.ifBlank { null }
                ?: row.receiptNo.ifBlank { null }
                ?: suggestReceiptNo(houseNum)
        )
    }
    var formNote by remember(houseNum, monthKey) {
        mutableStateOf(existingContrib?.note.orEmpty())
    }
    var formMonthCount by remember(houseNum, monthKey) { mutableIntStateOf(1) }
    var formAddExtra by remember(houseNum, monthKey) { mutableStateOf(false) }
    var formExtraType by remember(houseNum, monthKey) { mutableStateOf("extra_falo") }
    var formExtraTitle by remember(houseNum, monthKey) { mutableStateOf("વધારાનો ફાળો") }
    var formExtraAmount by remember(houseNum, monthKey) { mutableStateOf("") }
    var inlineNewTitle by remember(houseNum, monthKey) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatMonthLabel(monthKey),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${formatHouseCode(houseNum)} — ફાળો અને રસીદ નોંધો",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_payment_close_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "બંધ કરો")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 580.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (priorDues.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "આ મકાનનો આગળના મહિનાનો ફાળો બાકી છે: ${formatINR(priorDues.sumOf { it.pendingAmount })}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    priorDues.forEach { due ->
                                        OutlinedButton(
                                            onClick = {
                                                onDismiss()
                                                onJumpToMonth(due.monthKey)
                                            },
                                            modifier = Modifier.height(40.dp),
                                            shape = MaterialTheme.shapes.small,
                                        ) {
                                            Text(
                                                text = "${formatMonthLabel(due.monthKey)} (${formatINR(due.pendingAmount)}) →",
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "સ્થિતિ પસંદ કરો",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("paid", "partial", "pending").forEach { st ->
                            val selected = formStatus == st
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    formStatus = st
                                    if (st == "paid") {
                                        formPaid = formExpected
                                        if (formReceiptNo.isBlank()) formReceiptNo = suggestReceiptNo(houseNum)
                                    } else if (st == "pending") {
                                        formPaid = "0"
                                    }
                                },
                                label = { Text(STATUS_LABELS[st] ?: st) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_status_chip_$st"),
                            )
                        }
                    }

                    if (formStatus != "pending") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "કેટલા મહિનાનો ફાળો?",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(1, 2, 3, 6, 12).forEach { cnt ->
                                        FilterChip(
                                            selected = formMonthCount == cnt,
                                            onClick = { formMonthCount = cnt },
                                            label = { Text("$cnt મહિના") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                            modifier = Modifier.testTag("admin_month_count_$cnt"),
                                        )
                                    }
                                }
                                if (formMonthCount > 1) {
                                    val endMk = shiftMonthKey(monthKey, formMonthCount - 1)
                                    val perMonthPaid = formPaid.toLongOrNull() ?: 0L
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${formatMonthLabel(monthKey)} થી ${formatMonthLabel(endMk)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "કુલ: ${formatINR(perMonthPaid * formMonthCount)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(formExpected, "500", "1000", "1500", "2000")
                                .distinct()
                                .filter { (it.toLongOrNull() ?: 0L) > 0L }
                                .forEach { amt ->
                                    FilterChip(
                                        selected = formPaid == amt,
                                        onClick = {
                                            formPaid = amt
                                            if ((amt.toLongOrNull() ?: 0L) > (formExpected.toLongOrNull() ?: 0L)) {
                                                formExpected = amt
                                            }
                                            if (formReceiptNo.isBlank()) formReceiptNo = suggestReceiptNo(houseNum)
                                        },
                                        label = { Text("₹$amt", fontFamily = MonoFontFamily) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    )
                                }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = formExpected,
                            onValueChange = { v -> formExpected = v.filter { it.isDigit() }.take(6) },
                            label = { Text(if (formMonthCount > 1) "મહિના દીઠ નક્કી" else "નક્કી ફાળો (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_expected_input"),
                        )
                        OutlinedTextField(
                            value = formPaid,
                            onValueChange = { v -> formPaid = v.filter { it.isDigit() }.take(6) },
                            label = { Text(if (formMonthCount > 1) "મહિના દીઠ ભરેલ" else "ભરેલ રકમ (₹)") },
                            enabled = formStatus != "pending",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_paid_input"),
                        )
                    }

                    if (formStatus != "pending") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "રસીદ નંબર (Receipt No.)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { formReceiptNo = suggestReceiptNo(houseNum) }) {
                                Text("ઓટો નંબર ભરો", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedTextField(
                            value = formReceiptNo,
                            onValueChange = { formReceiptNo = it.take(SchemaLimits.RECEIPT_NO_MAX) },
                            placeholder = { Text("દા.ત. RCP-202611-01") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_receipt_input"),
                        )

                        Text(
                            text = "ચુકવણીનું માધ્યમ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("cash" to "રોકડ", "upi" to "UPI", "bank" to "બેંક").forEach { (key, lbl) ->
                                FilterChip(
                                    selected = formMode == key,
                                    onClick = { formMode = key },
                                    label = { Text(lbl) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("admin_mode_$key"),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = formDate,
                            onValueChange = { formDate = it.take(20) },
                            label = { Text("તારીખ (YYYY-MM-DD)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = formNote,
                        onValueChange = { formNote = it.take(SchemaLimits.NOTE_MAX) },
                        label = { Text("રસીદ / ચુકવણી નોંધ (UTR / બુક નં.)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (formStatus != "pending") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "આ સાથે વધારાનો ફાળો / બીજી રકમ ઉમેરવી છે?",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Checkbox(
                                        checked = formAddExtra,
                                        onCheckedChange = { formAddExtra = it },
                                        modifier = Modifier.testTag("admin_inline_extra_checkbox"),
                                    )
                                }

                                if (formAddExtra) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("extra_falo", "other_amount").forEach { et ->
                                            FilterChip(
                                                selected = formExtraType == et,
                                                onClick = {
                                                    formExtraType = et
                                                    formExtraTitle = EXTRA_ENTRY_TYPE_LABELS[et] ?: "વધારાનો ફાળો"
                                                },
                                                label = { Text(EXTRA_ENTRY_TYPE_LABELS[et] ?: et) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = formExtraTitle,
                                            onValueChange = { formExtraTitle = it.take(SchemaLimits.EXPENSE_TITLE_MAX) },
                                            label = { Text("વિગત") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = formExtraAmount,
                                            onValueChange = { v -> formExtraAmount = v.filter { it.isDigit() }.take(6) },
                                            label = { Text("રકમ (₹)") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        availableExtraTitles.forEach { chip ->
                                            FilterChip(
                                                selected = formExtraTitle == chip,
                                                onClick = { formExtraTitle = chip },
                                                label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            value = inlineNewTitle,
                                            onValueChange = { inlineNewTitle = it.take(SchemaLimits.EXPENSE_TITLE_MAX) },
                                            placeholder = { Text("+ નવો પ્રકાર ઉમેરો") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = {
                                                onAddDynamicTitle(inlineNewTitle) { added ->
                                                    formExtraTitle = added
                                                    inlineNewTitle = ""
                                                }
                                            },
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("ઉમેરો")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                val targetHouse = house ?: House(
                                    houseId = formatHouseId(houseNum),
                                    houseNumber = houseNum,
                                    houseCode = formatHouseCode(houseNum),
                                    residentName = row.residentName,
                                    monthlyAmount = row.expectedAmount,
                                )
                                val exp = (formExpected.toLongOrNull() ?: targetHouse.monthlyAmount).coerceAtLeast(0L)
                                val paid = if (formStatus == "pending") 0L else (formPaid.toLongOrNull() ?: 0L)
                                val finalStatus = when {
                                    formStatus == "pending" || paid <= 0L -> "pending"
                                    paid < exp -> "partial"
                                    else -> "paid"
                                }
                                val finalReceipt = if (finalStatus == "pending") {
                                    ""
                                } else {
                                    formReceiptNo.trim().ifBlank { suggestReceiptNo(houseNum) }
                                }
                                val extraAmt = if (finalStatus != "pending" && formAddExtra) {
                                    formExtraAmount.toLongOrNull() ?: 0L
                                } else 0L
                                val count = if (finalStatus == "pending") 1 else formMonthCount.coerceIn(1, 12)

                                saving = true
                                scope.launch {
                                    val res = onSave(
                                        monthKey,
                                        count,
                                        targetHouse,
                                        paid,
                                        exp,
                                        finalStatus,
                                        if (finalStatus == "pending") "none" else formMode,
                                        if (finalStatus == "pending") "" else formDate,
                                        formNote,
                                        finalReceipt,
                                        extraAmt,
                                        formExtraType,
                                        formExtraTitle.ifBlank { EXTRA_ENTRY_TYPE_LABELS[formExtraType] ?: "વધારાનો ફાળો" },
                                    )
                                    saving = false
                                    if (res.isSuccess) {
                                        onDismiss()
                                        if (count > 1) {
                                            val endMk = shiftMonthKey(monthKey, count - 1)
                                            onOpenReceipt(
                                                ReceiptData(
                                                    societyName = society.name,
                                                    houseNumber = houseNum,
                                                    houseCode = targetHouse.houseCode,
                                                    residentName = targetHouse.residentName,
                                                    monthKey = monthKey,
                                                    paidAmount = paid * count,
                                                    paymentMode = formMode,
                                                    paidDate = formDate.ifBlank { getTodayIsoDate() },
                                                    receiptNo = finalReceipt,
                                                    note = formNote,
                                                    phone = savedPhone,
                                                    subtitle = "$count મહિનાનો ફાળો (${formatMonthLabel(monthKey)} થી ${formatMonthLabel(endMk)})",
                                                )
                                            )
                                        }
                                    }
                                }
                            },
                            enabled = !saving,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("admin_payment_save_button"),
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                val perPaid = formPaid.toLongOrNull() ?: 0L
                                Text(
                                    text = if (formStatus != "pending" && formMonthCount > 1) {
                                        "$formMonthCount મહિના (${formatINR(perPaid * formMonthCount)}) સેવ કરો"
                                    } else {
                                        "સેવ અને રસીદ અપડેટ"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }

                        if (existingContrib != null && existingContrib.status != "pending") {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenReceipt(
                                        ReceiptData(
                                            societyName = society.name,
                                            houseNumber = existingContrib.houseNumber,
                                            houseCode = formatHouseCode(existingContrib.houseNumber),
                                            residentName = existingContrib.residentName,
                                            monthKey = existingContrib.monthKey,
                                            paidAmount = existingContrib.paidAmount,
                                            paymentMode = existingContrib.paymentMode,
                                            paidDate = existingContrib.paidDate,
                                            receiptNo = existingContrib.receiptNo,
                                            note = existingContrib.note,
                                            phone = savedPhone,
                                        )
                                    )
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("admin_payment_view_receipt_button"),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = "રસીદ")
                                Spacer(Modifier.width(4.dp))
                                Text("રસીદ")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StandaloneExtraDialog(
    monthKey: String,
    initialType: String,
    houseRows: List<HouseLedgerSummary>,
    existingExtrasCount: Int,
    availableExtraTitles: List<String>,
    onAddDynamicTitle: (String, (String) -> Unit) -> Unit,
    onSave: suspend (
        houseNumber: Int,
        contributorName: String,
        entryType: String,
        title: String,
        amount: Long,
        paymentMode: String,
        receiptNo: String,
        entryDate: String,
        note: String,
    ) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    fun suggestExReceipt(num: Int): String {
        val tag = if (num > 0) num.toString().padStart(2, '0') else (existingExtrasCount + 1).toString().padStart(2, '0')
        return "EX-${monthKey.replace("-", "")}-$tag"
    }

    var exType by remember(initialType) { mutableStateOf(initialType) }
    var exHouseNum by remember { mutableIntStateOf(0) }
    var houseMenuOpen by remember { mutableStateOf(false) }
    var exName by remember { mutableStateOf("") }
    var exTitle by remember(initialType) {
        mutableStateOf(if (initialType == "extra_falo") "વધારાનો ફાળો" else "અન્ય રકમ")
    }
    var newTitleInput by remember { mutableStateOf("") }
    var exAmount by remember { mutableStateOf("") }
    var exMode by remember { mutableStateOf("cash") }
    var exDate by remember { mutableStateOf(getTodayIsoDate()) }
    var exReceiptNo by remember { mutableStateOf(suggestExReceipt(0)) }
    var exNote by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(formatMonthLabel(monthKey), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("વધારાનો ફાળો / બીજી રકમ ઉમેરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "બંધ કરો")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 580.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("extra_falo", "other_amount").forEach { t ->
                            FilterChip(
                                selected = exType == t,
                                onClick = {
                                    exType = t
                                    exTitle = if (t == "extra_falo") "વધારાનો ફાળો" else "અન્ય રકમ"
                                },
                                label = { Text(EXTRA_ENTRY_TYPE_LABELS[t] ?: t) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { houseMenuOpen = true },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("extra_house_picker_button"),
                        ) {
                            val selectedLabel = if (exHouseNum == 0) {
                                "અન્ય / બહારની વ્યક્તિ કે સામાન્ય ફંડ"
                            } else {
                                val r = houseRows.find { it.houseNumber == exHouseNum }
                                "${formatHouseCode(exHouseNum)} — ${r?.residentName.orEmpty()}"
                            }
                            Text(selectedLabel, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "મકાન પસંદ કરો")
                        }
                        DropdownMenu(
                            expanded = houseMenuOpen,
                            onDismissRequest = { houseMenuOpen = false },
                            modifier = Modifier.heightIn(max = 320.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text("અન્ય / બહારની વ્યક્તિ કે સામાન્ય ફંડ") },
                                onClick = {
                                    exHouseNum = 0
                                    exName = ""
                                    exReceiptNo = suggestExReceipt(0)
                                    houseMenuOpen = false
                                },
                            )
                            houseRows.forEach { hr ->
                                DropdownMenuItem(
                                    text = { Text("${hr.houseCode} — ${hr.residentName}") },
                                    onClick = {
                                        exHouseNum = hr.houseNumber
                                        exName = hr.residentName
                                        exReceiptNo = suggestExReceipt(hr.houseNumber)
                                        houseMenuOpen = false
                                    },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = exName,
                        onValueChange = { exName = it.take(SchemaLimits.RESIDENT_NAME_MAX) },
                        label = { Text("આપનારનું નામ / દાતા") },
                        placeholder = { Text("દા.ત. મહેશભાઈ પટેલ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extra_donor_name_input"),
                    )

                    OutlinedTextField(
                        value = exTitle,
                        onValueChange = { exTitle = it.take(SchemaLimits.EXPENSE_TITLE_MAX) },
                        label = { Text("વિગત / શેની રકમ છે?") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extra_title_input"),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableExtraTitles.forEach { chip ->
                            FilterChip(
                                selected = exTitle == chip,
                                onClick = { exTitle = chip },
                                label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newTitleInput,
                            onValueChange = { newTitleInput = it.take(SchemaLimits.EXPENSE_TITLE_MAX) },
                            placeholder = { Text("+ નવો પ્રકાર ઉમેરો") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                onAddDynamicTitle(newTitleInput) { added ->
                                    exTitle = added
                                    newTitleInput = ""
                                }
                            },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("ઉમેરો")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = exAmount,
                            onValueChange = { v -> exAmount = v.filter { it.isDigit() }.take(6) },
                            label = { Text("રકમ (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extra_amount_input"),
                        )
                        OutlinedTextField(
                            value = exDate,
                            onValueChange = { exDate = it.take(20) },
                            label = { Text("તારીખ") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cash" to "રોકડ", "upi" to "UPI", "bank" to "બેંક").forEach { (k, lbl) ->
                            FilterChip(
                                selected = exMode == k,
                                onClick = { exMode = k },
                                label = { Text(lbl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = exReceiptNo,
                        onValueChange = { exReceiptNo = it.take(SchemaLimits.RECEIPT_NO_MAX) },
                        label = { Text("રસીદ નંબર") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = exNote,
                        onValueChange = { exNote = it.take(SchemaLimits.NOTE_MAX) },
                        label = { Text("નોંધ (વૈકલ્પિક)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            val amt = exAmount.toLongOrNull() ?: 0L
                            if (amt <= 0L || exName.trim().isEmpty() || exTitle.trim().length < 2) return@Button
                            saving = true
                            scope.launch {
                                val res = onSave(
                                    exHouseNum,
                                    exName.trim(),
                                    exType,
                                    exTitle.trim(),
                                    amt,
                                    exMode,
                                    exReceiptNo.trim().ifBlank { suggestExReceipt(exHouseNum) },
                                    exDate.ifBlank { getTodayIsoDate() },
                                    exNote,
                                )
                                saving = false
                                if (res.isSuccess) onDismiss()
                            }
                        },
                        enabled = !saving && (exAmount.toLongOrNull() ?: 0L) > 0L && exName.isNotBlank() && exTitle.trim().length >= 2,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("extra_save_button"),
                    ) {
                        if (saving) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        } else {
                            Text("વધારાનો ફાળો સેવ કરો")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberPaymentRequestDialog(
    houseNum: Int,
    monthKey: String,
    society: Society,
    unitAmount: Long,
    onCopyUpi: (String) -> Unit,
    onSubmit: suspend (
        houseNumber: Int,
        amount: Long,
        paymentMode: String,
        referenceNo: String,
        note: String,
        monthCount: Int,
    ) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    val context = LocalContext.current
    var reqMonthCount by remember(houseNum, monthKey) { mutableIntStateOf(1) }
    var reqAmount by remember(houseNum, monthKey) { mutableStateOf(unitAmount.toString()) }
    var reqMode by remember(houseNum, monthKey) { mutableStateOf("upi") }
    var reqRefNo by remember(houseNum, monthKey) { mutableStateOf("") }
    var reqNote by remember(houseNum, monthKey) { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(formatMonthLabel(monthKey), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${formatHouseCode(houseNum)} — ફાળો ભર્યાની જાણ કરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "બંધ કરો")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (society.upiId.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("સોસાયટી UPI ID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = society.upiId,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        WhatsAppHelper.copyToClipboard(context, "UPI ID", society.upiId)
                                        onCopyUpi("UPI ID કોપી થઈ ગયો.")
                                    },
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("કોપી")
                                }
                            }
                        }
                    }

                    Text("કેટલા મહિનાનો ફાળો આપવો છે?", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(1, 2, 3, 6, 12).forEach { cnt ->
                            FilterChip(
                                selected = reqMonthCount == cnt,
                                onClick = {
                                    reqMonthCount = cnt
                                    reqAmount = (unitAmount * cnt).toString()
                                },
                                label = { Text("$cnt મહિના") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                    if (reqMonthCount > 1) {
                        Text(
                            text = "${formatMonthLabel(monthKey)} થી ${formatMonthLabel(shiftMonthKey(monthKey, reqMonthCount - 1))} ($reqMonthCount મહિના)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    OutlinedTextField(
                        value = reqAmount,
                        onValueChange = { v -> reqAmount = v.filter { it.isDigit() }.take(6) },
                        label = { Text(if (reqMonthCount > 1) "કુલ રકમ ($reqMonthCount મહિના) ₹" else "રકમ (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_req_amount_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("upi" to "UPI", "cash" to "રોકડ", "bank" to "બેંક").forEach { (k, lbl) ->
                            FilterChip(
                                selected = reqMode == k,
                                onClick = { reqMode = k },
                                label = { Text(lbl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = reqRefNo,
                        onValueChange = { reqRefNo = it.take(SchemaLimits.REF_NO_MAX) },
                        label = { Text("ટ્રાન્ઝેક્શન / UTR નંબર (જો હોય તો)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = reqNote,
                        onValueChange = { reqNote = it.take(SchemaLimits.NOTE_MAX) },
                        label = { Text("નોંધ") },
                        placeholder = { Text("કોને રોકડ આપી અથવા અન્ય વિગત") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            val amt = (reqAmount.toLongOrNull() ?: unitAmount).coerceAtLeast(1L)
                            submitting = true
                            scope.launch {
                                val res = onSubmit(
                                    houseNum,
                                    amt,
                                    reqMode,
                                    reqRefNo,
                                    formatMultiMonthNoteTag(reqMonthCount, reqNote),
                                    reqMonthCount,
                                )
                                submitting = false
                                if (res.isSuccess) onDismiss()
                            }
                        },
                        enabled = !submitting,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("member_req_submit_button"),
                    ) {
                        if (submitting) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("એડમિનને જાણ મોકલો")
                        }
                    }
                }
            }
        }
    }
}
