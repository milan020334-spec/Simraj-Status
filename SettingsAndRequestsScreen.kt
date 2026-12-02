package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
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
import com.example.data.model.AdminRole
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.PaymentRequest
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.UserProfile
import com.example.data.model.formatHouseCode
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.formatMultiMonthNoteTag
import com.example.data.model.parseMultiMonthNoteTag
import com.example.data.model.shiftMonthKey
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald700
import com.example.ui.theme.MonoFontFamily
import com.example.utils.WhatsAppHelper
import kotlinx.coroutines.launch

@Composable
fun SettingsAndRequestsScreen(
    isAdminView: Boolean,
    userUid: String,
    linkedHouseNumber: Int,
    society: Society,
    monthKey: String,
    paymentRequests: List<PaymentRequest>,
    allUsers: List<UserProfile>,
    adminRoles: Map<String, AdminRole>,
    onUpdateSocietySettings: suspend (name: String, defaultMonthlyAmount: Long, upiId: String, adminNotice: String) -> Result<Unit>,
    onSubmitPaymentRequest: suspend (houseNumber: Int, amount: Long, paymentMode: String, referenceNo: String, note: String, monthCount: Int) -> Result<Unit>,
    onCancelPaymentRequest: (String) -> Unit,
    onReviewPaymentRequest: suspend (PaymentRequest, String) -> Result<Unit>,
    onToggleCoAdmin: (UserProfile, Boolean) -> Unit,
    onNotify: (String) -> Unit,
) {
    if (!isAdminView) {
        MemberRequestsView(
            linkedHouseNumber = linkedHouseNumber,
            society = society,
            monthKey = monthKey,
            paymentRequests = paymentRequests,
            onSubmitPaymentRequest = onSubmitPaymentRequest,
            onCancelPaymentRequest = onCancelPaymentRequest,
            onNotify = onNotify,
        )
    } else {
        AdminSettingsAndQueueView(
            userUid = userUid,
            society = society,
            paymentRequests = paymentRequests,
            allUsers = allUsers,
            adminRoles = adminRoles,
            onUpdateSocietySettings = onUpdateSocietySettings,
            onReviewPaymentRequest = onReviewPaymentRequest,
            onToggleCoAdmin = onToggleCoAdmin,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRequestsView(
    linkedHouseNumber: Int,
    society: Society,
    monthKey: String,
    paymentRequests: List<PaymentRequest>,
    onSubmitPaymentRequest: suspend (houseNumber: Int, amount: Long, paymentMode: String, referenceNo: String, note: String, monthCount: Int) -> Result<Unit>,
    onCancelPaymentRequest: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var reqHouseNum by remember(linkedHouseNumber) { mutableIntStateOf(if (linkedHouseNumber > 0) linkedHouseNumber else 1) }
    var houseMenuOpen by remember { mutableStateOf(false) }
    var reqMonthCount by remember { mutableIntStateOf(1) }
    var reqAmount by remember(society.defaultMonthlyAmount) { mutableStateOf(society.defaultMonthlyAmount.toString()) }
    var reqMode by remember { mutableStateOf("upi") }
    var reqRefNo by remember { mutableStateOf("") }
    var reqNote by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                val leftCol: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (society.upiId.isNotBlank()) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("સોસાયટી ઓનલાઇન ફાળો (UPI ID)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = society.upiId,
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            WhatsAppHelper.copyToClipboard(context, "UPI ID", society.upiId)
                                            onNotify("UPI ID કોપી થઈ ગયો.")
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("settings_copy_upi_button"),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("કોપી કરો")
                                    }
                                }
                            }
                        }

                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("ફાળો ભર્યાની જાણ કરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${formatMonthLabel(monthKey)} માટે UPI કે રોકડ આપ્યા પછી અહીં વિગત મોકલો.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Text("કેટલા મહિનાનો ફાળો આપવો છે?", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(1, 2, 3, 6, 12).forEach { cnt ->
                                        FilterChip(
                                            selected = reqMonthCount == cnt,
                                            onClick = {
                                                reqMonthCount = cnt
                                                reqAmount = (society.defaultMonthlyAmount * cnt).toString()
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
                                    )
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { houseMenuOpen = true },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                    ) {
                                        Text(formatHouseCode(reqHouseNum), modifier = Modifier.weight(1f))
                                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "મકાન પસંદ કરો")
                                    }
                                    DropdownMenu(
                                        expanded = houseMenuOpen,
                                        onDismissRequest = { houseMenuOpen = false },
                                        modifier = Modifier.heightIn(max = 320.dp),
                                    ) {
                                        (1..30).forEach { n ->
                                            DropdownMenuItem(
                                                text = { Text(formatHouseCode(n)) },
                                                onClick = { reqHouseNum = n; houseMenuOpen = false },
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = reqAmount,
                                    onValueChange = { v -> reqAmount = v.filter { it.isDigit() }.take(6) },
                                    label = { Text(if (reqMonthCount > 1) "કુલ રકમ ($reqMonthCount મહિના) ₹" else "રકમ (₹)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                    modifier = Modifier.fillMaxWidth(),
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
                                    label = { Text("UTR / રેફરન્સ નં. (વૈકલ્પિક)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                OutlinedTextField(
                                    value = reqNote,
                                    onValueChange = { reqNote = it.take(SchemaLimits.NOTE_MAX) },
                                    label = { Text("નોંધ") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Button(
                                    onClick = {
                                        val amt = (reqAmount.toLongOrNull() ?: society.defaultMonthlyAmount).coerceAtLeast(1L)
                                        submitting = true
                                        scope.launch {
                                            val res = onSubmitPaymentRequest(
                                                reqHouseNum,
                                                amt,
                                                reqMode,
                                                reqRefNo,
                                                formatMultiMonthNoteTag(reqMonthCount, reqNote),
                                                reqMonthCount,
                                            )
                                            submitting = false
                                            if (res.isSuccess) {
                                                reqRefNo = ""
                                                reqNote = ""
                                                reqMonthCount = 1
                                                reqAmount = society.defaultMonthlyAmount.toString()
                                            }
                                        }
                                    },
                                    enabled = !submitting,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("settings_submit_request_button"),
                                ) {
                                    if (submitting) {
                                        CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("વિનંતી મોકલો")
                                    }
                                }
                            }
                        }
                    }
                }

                val rightCol: @Composable (Modifier) -> Unit = { mod ->
                    Card(
                        modifier = mod,
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("મારી મોકલેલી વિનંતીઓ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (paymentRequests.isEmpty()) {
                                Text(
                                    text = "તમે હજુ સુધી કોઈ ચુકવણીની જાણ મોકલી નથી.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            } else {
                                paymentRequests.forEachIndexed { idx, req ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                    val (mCount, cleanNote) = parseMultiMonthNoteTag(req.note)
                                    val periodText = if (mCount > 1) {
                                        "${formatMonthLabel(req.monthKey)} થી ${formatMonthLabel(shiftMonthKey(req.monthKey, mCount - 1))} ($mCount મહિના)"
                                    } else formatMonthLabel(req.monthKey)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${formatHouseCode(req.houseNumber)} · $periodText", style = MaterialTheme.typography.titleSmall)
                                            val refPart = if (req.referenceNo.isNotBlank()) " · ${req.referenceNo}" else ""
                                            val notePart = if (cleanNote.isNotBlank()) " · $cleanNote" else ""
                                            Text(
                                                text = "${formatINR(req.amount)} · ${PAYMENT_MODE_LABELS[req.paymentMode]}$refPart$notePart",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            when (req.status) {
                                                "pending" -> {
                                                    Icon(Icons.Rounded.Schedule, contentDescription = "મંજૂરી બાકી", tint = Amber700, modifier = Modifier.size(18.dp))
                                                    Text("બાકી", style = MaterialTheme.typography.labelSmall, color = Amber700, fontWeight = FontWeight.Bold)
                                                    IconButton(onClick = { onCancelPaymentRequest(req.requestId) }, modifier = Modifier.size(48.dp)) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "રદ કરો", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                                "approved" -> {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "મંજૂર", tint = Emerald700, modifier = Modifier.size(18.dp))
                                                    Text("મંજૂર", style = MaterialTheme.typography.labelSmall, color = Emerald700, fontWeight = FontWeight.Bold)
                                                }
                                                else -> {
                                                    Icon(Icons.Rounded.Cancel, contentDescription = "નામંજૂર", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                    Text("નામંજૂર", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        leftCol(Modifier.weight(1f))
                        rightCol(Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        leftCol(Modifier.fillMaxWidth())
                        rightCol(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminSettingsAndQueueView(
    userUid: String,
    society: Society,
    paymentRequests: List<PaymentRequest>,
    allUsers: List<UserProfile>,
    adminRoles: Map<String, AdminRole>,
    onUpdateSocietySettings: suspend (name: String, defaultMonthlyAmount: Long, upiId: String, adminNotice: String) -> Result<Unit>,
    onReviewPaymentRequest: suspend (PaymentRequest, String) -> Result<Unit>,
    onToggleCoAdmin: (UserProfile, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reviewingId by remember { mutableStateOf<String?>(null) }

    var socName by remember(society.name) { mutableStateOf(society.name) }
    var socAmount by remember(society.defaultMonthlyAmount) { mutableStateOf(society.defaultMonthlyAmount.toString()) }
    var socUpi by remember(society.upiId) { mutableStateOf(society.upiId) }
    var socNotice by remember(society.adminNotice) { mutableStateOf(society.adminNotice) }
    var savingSoc by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Payment Requests Queue
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("રહેવાસીઓની ફાળાની વિનંતીઓ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (paymentRequests.isEmpty()) {
                        Text("કોઈ નવી વિનંતી પેન્ડિંગ નથી.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        paymentRequests.forEachIndexed { idx, req ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            val (mCount, cleanNote) = parseMultiMonthNoteTag(req.note)
                            val periodText = if (mCount > 1) {
                                "${formatMonthLabel(req.monthKey)} થી ${formatMonthLabel(shiftMonthKey(req.monthKey, mCount - 1))} ($mCount મહિના)"
                            } else formatMonthLabel(req.monthKey)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${formatHouseCode(req.houseNumber)} · ${req.requesterName}", style = MaterialTheme.typography.titleSmall)
                                        val refText = if (req.referenceNo.isNotBlank()) " · Ref: ${req.referenceNo}" else ""
                                        Text(
                                            text = "$periodText · ${formatINR(req.amount)} · ${PAYMENT_MODE_LABELS[req.paymentMode]}$refText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (cleanNote.isNotBlank()) {
                                            Text(cleanNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (req.status != "pending") {
                                        Text(
                                            text = if (req.status == "approved") "મંજૂર થયેલ" else "નામંજૂર",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (req.status == "approved") Emerald700 else MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                if (req.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                reviewingId = req.requestId
                                                scope.launch {
                                                    onReviewPaymentRequest(req, "approved")
                                                    reviewingId = null
                                                }
                                            },
                                            enabled = reviewingId != req.requestId,
                                            modifier = Modifier
                                                .height(44.dp)
                                                .testTag("approve_req_${req.requestId}"),
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("મંજૂર કરો")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                reviewingId = req.requestId
                                                scope.launch {
                                                    onReviewPaymentRequest(req, "rejected")
                                                    reviewingId = null
                                                }
                                            },
                                            enabled = reviewingId != req.requestId,
                                            modifier = Modifier
                                                .height(44.dp)
                                                .testTag("reject_req_${req.requestId}"),
                                        ) {
                                            Text("નામંજૂર", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Registered Users & Co-Admins
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("રજિસ્ટર્ડ યુઝર્સ અને સહ-એડમિન", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("અન્ય વિશ્વસનીય સભ્યને એડમિન અધિકાર આપી અથવા દૂર કરી શકો છો.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (allUsers.isEmpty()) {
                        Text("હજુ કોઈ અન્ય સભ્ય લૉગિન થયા નથી.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        allUsers.forEachIndexed { idx, u ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            val isCoAdmin = adminRoles.containsKey(u.uid)
                            val isSelf = u.uid == userUid
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isSelf) "${u.displayName} (તમે)" else u.displayName, style = MaterialTheme.typography.titleSmall)
                                    val houseLabel = if (u.linkedHouseNumber > 0) formatHouseCode(u.linkedHouseNumber) else "મકાન લિંક નથી"
                                    val roleLabel = if (isCoAdmin) "સહ-એડમિન" else "સામાન્ય યુઝર"
                                    Text("$houseLabel · $roleLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!isSelf) {
                                    OutlinedButton(
                                        onClick = { onToggleCoAdmin(u, !isCoAdmin) },
                                        modifier = Modifier.height(44.dp),
                                    ) {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = if (isCoAdmin) "એડમિન હટાવો" else "એડમિન બનાવો",
                                            color = if (isCoAdmin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Society Settings Form
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Settings, contentDescription = "સોસાયટી સેટિંગ્સ", tint = MaterialTheme.colorScheme.primary)
                        Text("સોસાયટી સેટિંગ્સ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    OutlinedTextField(
                        value = socName,
                        onValueChange = { socName = it.take(SchemaLimits.SOCIETY_NAME_MAX) },
                        label = { Text("સોસાયટીનું નામ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_society_name_input"),
                    )

                    OutlinedTextField(
                        value = socAmount,
                        onValueChange = { v -> socAmount = v.filter { it.isDigit() }.take(6) },
                        label = { Text("સામાન્ય માસિક ફાળો (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("500", "1000", "1500", "2000").forEach { amt ->
                            FilterChip(
                                selected = socAmount == amt,
                                onClick = { socAmount = amt },
                                label = { Text("₹$amt", fontFamily = MonoFontFamily) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = socUpi,
                        onValueChange = { socUpi = it.take(SchemaLimits.UPI_ID_MAX) },
                        label = { Text("સોસાયટી UPI ID") },
                        placeholder = { Text("society@okaxis") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = socNotice,
                        onValueChange = { socNotice = it.take(SchemaLimits.NOTICE_MAX) },
                        label = { Text("સૂચના બોર્ડ (બધા સભ્યોને દેખાશે)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            savingSoc = true
                            scope.launch {
                                onUpdateSocietySettings(
                                    socName,
                                    socAmount.toLongOrNull() ?: 500L,
                                    socUpi,
                                    socNotice,
                                )
                                savingSoc = false
                            }
                        },
                        enabled = !savingSoc && socName.trim().length >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_save_button"),
                    ) {
                        Text(if (savingSoc) "સેવ થઈ રહ્યું છે..." else "સેટિંગ્સ સેવ કરો")
                    }
                }
            }
        }
    }
}
