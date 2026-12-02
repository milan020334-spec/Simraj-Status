package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.data.model.House
import com.example.data.model.HouseContact
import com.example.data.model.HouseLedgerSummary
import com.example.data.model.HousePriorPending
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.formatHouseId
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.shiftMonthKey
import com.example.ui.theme.Emerald700
import com.example.ui.theme.MonoFontFamily
import com.example.utils.DEFAULT_MONTH_END_NOTICE
import com.example.utils.WhatsAppHelper
import kotlinx.coroutines.launch

@Composable
fun WhatsAppPendingRemindersDialog(
    monthKey: String,
    society: Society,
    pendingRows: List<HouseLedgerSummary>,
    housesWithPriorPending: List<HousePriorPending>,
    houseContacts: Map<String, HouseContact>,
    onSaveInlinePhone: suspend (houseId: String, houseNum: Int, phone: String) -> Result<Unit>,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inlinePhones = remember { mutableStateMapOf<String, String>() }
    var savingHouseId by remember { mutableStateOf<String?>(null) }

    val priorMap = remember(housesWithPriorPending) {
        housesWithPriorPending.associateBy { formatHouseId(it.row.houseNumber) }
    }
    val paidWithPriorPending = remember(housesWithPriorPending) {
        housesWithPriorPending.filter { it.row.status == "paid" }
    }

    fun buildGroupBroadcastText(): String {
        val lines = pendingRows.map { r ->
            val amt = maxOf(0L, r.expectedAmount - r.paidAmount)
            val prior = priorMap[formatHouseId(r.houseNumber)]
            val priorTag = if (prior != null) " (+ આગળના બાકી ${formatINR(prior.totalPending)})" else ""
            "• ${r.houseCode} (${r.residentName}) — ${formatINR(amt)}$priorTag"
        }
        val priorOnlyLines = paidWithPriorPending.map { item ->
            "• ${item.row.houseCode} (${item.row.residentName}) — આગળના બાકી ${formatINR(item.totalPending)}"
        }
        val header = "*${society.name}*\n*${formatMonthLabel(monthKey)}* નો બાકી ફાળો:\n\n"
        val body = if (lines.isNotEmpty()) lines.joinToString("\n") else "આ મહિનાનો બધો ફાળો જમા થઈ ગયો છે!"
        val priorSection = if (priorOnlyLines.isNotEmpty()) {
            "\n\n*આગળના મહિનાનો બાકી ફાળો:*\n${priorOnlyLines.joinToString("\n")}"
        } else ""
        val upi = if (society.upiId.isNotBlank()) "\n\nUPI ID: ${society.upiId}" else ""
        return "$header$body$priorSection$upi"
    }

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
                        Text("બાકી મકાનોને WhatsApp રિમાઇન્ડર (${pendingRows.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("સોસાયટી WhatsApp ગ્રુપ માટે યાદી", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "તમામ બાકી મકાનોની એકસાથે યાદી કોપી કરો અથવા ગ્રુપમાં શેર કરો.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        WhatsAppHelper.copyToClipboard(context, "Pending List", buildGroupBroadcastText())
                                        onNotify("બાકી મકાનોની યાદી કોપી થઈ ગઈ.")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("wa_group_copy_button"),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("કોપી કરો")
                                }
                                Button(
                                    onClick = { WhatsAppHelper.openWhatsAppUrl(context, "", buildGroupBroadcastText()) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("wa_group_send_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("ગ્રુપમાં મોકલો")
                                }
                            }
                        }
                    }

                    if (pendingRows.isEmpty()) {
                        Text(
                            text = "આ મહિનામાં બધા ૩૦ મકાનોનો ફાળો જમા થઈ ગયો છે!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Emerald700,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        pendingRows.forEach { row ->
                            val houseId = formatHouseId(row.houseNumber)
                            val savedPhone = houseContacts[houseId]?.phone.orEmpty()
                            val draftPhone = inlinePhones[houseId] ?: savedPhone
                            val pendingAmt = maxOf(0L, row.expectedAmount - row.paidAmount)
                            val priorDue = priorMap[houseId]
                            val msg = WhatsAppHelper.buildPendingReminderMessage(
                                societyName = society.name,
                                houseNumber = row.houseNumber,
                                residentName = row.residentName,
                                monthKey = monthKey,
                                pendingAmount = pendingAmt,
                                upiId = society.upiId,
                                priorDues = priorDue?.months.orEmpty(),
                            )

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${row.houseCode} · ${row.residentName}", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "બાકી રકમ: ${formatINR(pendingAmt)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                            if (priorDue != null) {
                                                Text(
                                                    text = "+ આગળના બાકી: ${formatINR(priorDue.totalPending)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { WhatsAppHelper.openWhatsAppUrl(context, draftPhone, msg) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                            modifier = Modifier.height(44.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("WhatsApp")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            value = draftPhone,
                                            onValueChange = { inlinePhones[houseId] = it.take(SchemaLimits.PHONE_MAX) },
                                            placeholder = { Text("મોબાઇલ નં.") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (draftPhone != savedPhone) {
                                            Button(
                                                onClick = {
                                                    savingHouseId = houseId
                                                    scope.launch {
                                                        onSaveInlinePhone(houseId, row.houseNumber, draftPhone)
                                                        savingHouseId = null
                                                    }
                                                },
                                                enabled = savingHouseId != houseId,
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Text(if (savingHouseId == houseId) "..." else "સેવ")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (paidWithPriorPending.isNotEmpty()) {
                        Text(
                            text = "આ મહિનો ભરેલ પરંતુ આગળના મહિનાનો ફાળો બાકી હોય તેવા મકાનો",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                        )
                        paidWithPriorPending.forEach { item ->
                            val hId = formatHouseId(item.row.houseNumber)
                            val phone = inlinePhones[hId] ?: houseContacts[hId]?.phone.orEmpty()
                            val msg = WhatsAppHelper.buildPendingReminderMessage(
                                societyName = society.name,
                                houseNumber = item.row.houseNumber,
                                residentName = item.row.residentName,
                                monthKey = monthKey,
                                pendingAmount = 0L,
                                upiId = society.upiId,
                                priorDues = item.months,
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${item.row.houseCode} · ${item.row.residentName}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "આગળના બાકી: ${formatINR(item.totalPending)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Button(
                                        onClick = { WhatsAppHelper.openWhatsAppUrl(context, phone, msg) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                        modifier = Modifier.height(44.dp),
                                    ) {
                                        Text("WhatsApp")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthEndNoticeDialog(
    monthKey: String,
    society: Society,
    houseRows: List<HouseLedgerSummary>,
    houses: List<House>,
    houseContacts: Map<String, HouseContact>,
    onSaveNoticeToApp: suspend (String) -> Result<Unit>,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val upcomingMonthKey = remember(monthKey) { shiftMonthKey(monthKey, 1) }

    var noticeText by remember(society.adminNotice) {
        mutableStateOf(society.adminNotice.ifBlank { DEFAULT_MONTH_END_NOTICE })
    }
    var includeHeader by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var savingNotice by remember { mutableStateOf(false) }

    val finalMessage = remember(society.name, society.upiId, upcomingMonthKey, noticeText, includeHeader) {
        WhatsAppHelper.buildMonthEndAnnouncementMessage(
            societyName = society.name,
            upcomingMonthKey = upcomingMonthKey,
            messageText = noticeText,
            upiId = society.upiId,
            includeHeaderAndUpi = includeHeader,
        )
    }

    val filteredHouses = remember(houseRows, houses, search) {
        val q = search.trim().lowercase()
        houseRows.filter { row ->
            val h = houses.find { it.houseNumber == row.houseNumber }
            if (h?.isActive == false) return@filter false
            if (q.isEmpty()) true
            else row.houseCode.lowercase().contains(q) ||
                row.residentName.lowercase().contains(q) ||
                row.houseNumber.toString().contains(q)
        }
    }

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
                        Text("${formatMonthLabel(upcomingMonthKey)} — આગોતરી જાણ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("મહિનાના અંતની સૂચના સભ્યોને મોકલો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = noticeText,
                        onValueChange = { noticeText = it.take(SchemaLimits.NOTICE_MAX) },
                        label = { Text("સભ્યો માટેનો સંદેશ") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("month_end_notice_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "સોસાયટી નામ, મહિનો અને UPI ID ઉમેરો",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = includeHeader, onCheckedChange = { includeHeader = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                savingNotice = true
                                scope.launch {
                                    onSaveNoticeToApp(noticeText.ifBlank { DEFAULT_MONTH_END_NOTICE })
                                    savingNotice = false
                                }
                            },
                            enabled = !savingNotice,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("month_end_save_board_button"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (savingNotice) "સેવ..." else "બોર્ડ પર સેવ")
                        }
                        OutlinedButton(
                            onClick = {
                                WhatsAppHelper.copyToClipboard(context, "Month End Notice", finalMessage)
                                onNotify("સૂચના કોપી થઈ ગઈ.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("કોપી")
                        }
                    }

                    Button(
                        onClick = { WhatsAppHelper.openWhatsAppUrl(context, "", finalMessage) },
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("month_end_wa_group_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("WhatsApp ગ્રુપમાં શેર કરો")
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("મકાન અથવા નામ શોધો...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "શોધો") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    filteredHouses.forEach { row ->
                        val phone = houseContacts[formatHouseId(row.houseNumber)]?.phone.orEmpty()
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${row.houseCode} · ${row.residentName}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = phone.ifBlank { "મોબાઇલ નં. સેવ નથી" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = { WhatsAppHelper.openWhatsAppUrl(context, phone, finalMessage) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Text("મોકલો")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
