package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Contribution
import com.example.data.model.EXTRA_ENTRY_TYPE_LABELS
import com.example.data.model.ExtraContribution
import com.example.data.model.House
import com.example.data.model.HouseContact
import com.example.data.model.HouseLedgerSummary
import com.example.data.model.HousePriorPending
import com.example.data.model.MonthlyLedger
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.PriorDueMonth
import com.example.data.model.ReceiptData
import com.example.data.model.STATUS_LABELS
import com.example.data.model.Society
import com.example.data.model.formatHouseCode
import com.example.data.model.formatHouseId
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.shiftMonthKey
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber50
import com.example.ui.theme.Amber600
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Sky50
import com.example.ui.theme.Sky700
import com.example.ui.theme.Teal700
import com.example.utils.DEFAULT_MONTH_END_NOTICE
import com.example.utils.WhatsAppHelper
import kotlin.math.roundToInt

private enum class HouseFilterMode { ALL, PAID, PENDING }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyCollectionScreen(
    isAdminView: Boolean,
    society: Society,
    monthKey: String,
    linkedHouseNumber: Int,
    houses: List<House>,
    houseContacts: Map<String, HouseContact>,
    contributionsByHouseId: Map<String, Contribution>,
    monthlyLedger: MonthlyLedger?,
    extraContributions: List<ExtraContribution>,
    priorLedgersMap: Map<String, MonthlyLedger>,
    sixMonthLedgersMap: Map<String, MonthlyLedger>,
    isLoadingSixMonth: Boolean,
    exportingAnnual: Boolean,
    availableExtraTitles: List<String>,
    onChangeMonth: (String) -> Unit,
    onAddDynamicTitle: (String, (String) -> Unit) -> Unit,
    onRecordPayment: suspend (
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
    onAddExtraContribution: suspend (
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
    onDeleteExtraContribution: (String) -> Unit,
    onSubmitPaymentRequest: suspend (
        houseNumber: Int,
        amount: Long,
        paymentMode: String,
        referenceNo: String,
        note: String,
        monthCount: Int,
    ) -> Result<Unit>,
    onSaveInlinePhone: suspend (houseId: String, houseNum: Int, phone: String) -> Result<Unit>,
    onSaveNoticeToApp: suspend (String) -> Result<Unit>,
    onExportMonthlyExcel: () -> Unit,
    onExportAnnualExcel: (Int) -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    var filterMode by remember { mutableStateOf(HouseFilterMode.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var extraTitleFilter by remember(monthKey) { mutableStateOf("all") }
    var showPriorPendingPanel by remember { mutableStateOf(false) }

    var editingHouseNum by remember { mutableStateOf<Int?>(null) }
    var showExtraModalType by remember { mutableStateOf<String?>(null) }
    var showWaModal by remember { mutableStateOf(false) }
    var showMonthEndModal by remember { mutableStateOf(false) }
    var requestHouseNum by remember { mutableStateOf<Int?>(null) }
    var receiptView by remember { mutableStateOf<ReceiptData?>(null) }

    val selectedYear = remember(monthKey) { monthKey.substringBefore("-").toIntOrNull() ?: 2026 }
    val monthExtras = remember(extraContributions, monthKey) {
        extraContributions.filter { it.monthKey == monthKey }
    }
    val monthExtraTotal = remember(monthExtras) { monthExtras.sumOf { it.amount } }
    val extraByHouseNum = remember(monthExtras) {
        val map = mutableMapOf<Int, Long>()
        for (ex in monthExtras) {
            if (ex.houseNumber in 1..30) {
                map[ex.houseNumber] = (map[ex.houseNumber] ?: 0L) + ex.amount
            }
        }
        map
    }
    val monthExtraBreakdown = remember(monthExtras) {
        monthExtras.groupBy { it.title.ifBlank { "વધારાનો ફાળો" }.trim() }
            .map { (title, list) -> Triple(title, list.size, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }
    }
    val filteredMonthExtras = remember(monthExtras, extraTitleFilter) {
        if (extraTitleFilter == "all") monthExtras
        else monthExtras.filter { it.title.trim() == extraTitleFilter }
    }

    val houseRows = remember(isAdminView, houses, contributionsByHouseId, monthlyLedger, society.defaultMonthlyAmount) {
        (1..30).map { i ->
            val houseId = formatHouseId(i)
            val ledgerEntry = monthlyLedger?.housesStatus?.get(houseId)
            val house = houses.find { it.houseId == houseId }
            val contrib = contributionsByHouseId[houseId]
            if (isAdminView || houses.isNotEmpty()) {
                HouseLedgerSummary(
                    houseNumber = i,
                    houseCode = house?.houseCode ?: formatHouseCode(i),
                    residentName = house?.residentName ?: ledgerEntry?.residentName ?: "${formatHouseCode(i)} પરિવાર",
                    status = contrib?.status ?: "pending",
                    expectedAmount = contrib?.expectedAmount ?: house?.monthlyAmount ?: society.defaultMonthlyAmount,
                    paidAmount = contrib?.paidAmount ?: 0L,
                    paymentMode = contrib?.paymentMode ?: "none",
                    paidDate = contrib?.paidDate ?: "",
                    receiptNo = contrib?.receiptNo ?: "",
                )
            } else {
                ledgerEntry ?: HouseLedgerSummary(
                    houseNumber = i,
                    houseCode = formatHouseCode(i),
                    residentName = "${formatHouseCode(i)} પરિવાર",
                    status = "pending",
                    expectedAmount = society.defaultMonthlyAmount,
                    paidAmount = 0L,
                    paymentMode = "none",
                    paidDate = "",
                    receiptNo = "",
                )
            }
        }
    }

    val totalExpected = remember(houseRows) { houseRows.sumOf { it.expectedAmount } }
    val totalCollected = remember(houseRows) { houseRows.sumOf { it.paidAmount } }
    val paidCount = remember(houseRows) { houseRows.count { it.status == "paid" } }
    val pendingCount = remember(houseRows) { houseRows.count { it.status != "paid" } }
    val pct = remember(totalExpected, totalCollected) {
        if (totalExpected > 0L) ((totalCollected.toDouble() / totalExpected) * 100).roundToInt().coerceIn(0, 100) else 0
    }

    val pendingRows = remember(houseRows) { houseRows.filter { it.status != "paid" } }

    val priorPendingByHouseId = remember(monthKey, houses, priorLedgersMap) {
        val orderedPrevKeys = (12 downTo 1).map { shiftMonthKey(monthKey, -it) }
        val result = mutableMapOf<String, Pair<Long, List<PriorDueMonth>>>()
        for (i in 1..30) {
            val hId = formatHouseId(i)
            val house = houses.find { it.houseId == hId }
            if (house?.isActive == false) continue
            val dues = mutableListOf<PriorDueMonth>()
            var sum = 0L
            for (prevMk in orderedPrevKeys) {
                val entry = priorLedgersMap[prevMk]?.housesStatus?.get(hId) ?: continue
                if (entry.status == "paid") continue
                val amt = maxOf(0L, entry.expectedAmount - entry.paidAmount)
                if (amt > 0L) {
                    dues.add(PriorDueMonth(prevMk, amt))
                    sum += amt
                }
            }
            if (sum > 0L) result[hId] = sum to dues
        }
        result
    }

    val housesWithPriorPending = remember(houseRows, priorPendingByHouseId) {
        houseRows.mapNotNull { row ->
            val p = priorPendingByHouseId[formatHouseId(row.houseNumber)] ?: return@mapNotNull null
            HousePriorPending(row = row, totalPending = p.first, months = p.second)
        }
    }
    val totalPriorPendingAmount = remember(housesWithPriorPending) {
        housesWithPriorPending.sumOf { it.totalPending }
    }
    val myPriorPending = remember(isAdminView, linkedHouseNumber, priorPendingByHouseId) {
        if (!isAdminView && linkedHouseNumber > 0) priorPendingByHouseId[formatHouseId(linkedHouseNumber)] else null
    }

    val filteredRows = remember(houseRows, filterMode, searchQuery) {
        val q = searchQuery.trim().lowercase()
        houseRows.filter { row ->
            when (filterMode) {
                HouseFilterMode.PAID -> if (row.status != "paid") return@filter false
                HouseFilterMode.PENDING -> if (row.status == "paid") return@filter false
                HouseFilterMode.ALL -> Unit
            }
            if (q.isEmpty()) true
            else row.houseNumber.toString().contains(q) ||
                row.houseCode.lowercase().contains(q) ||
                row.residentName.lowercase().contains(q) ||
                row.receiptNo.lowercase().contains(q)
        }
    }

    val isMonthEndNow = remember { WhatsAppHelper.isMonthEndPeriod() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 960.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }
        val kpiColumns = if (maxWidth >= 700.dp) 4 else 2

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Month Switcher + Admin Notice
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { onChangeMonth(shiftMonthKey(monthKey, -1)) },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("prev_month_button"),
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "પાછલો મહિનો")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "પસંદ કરેલ મહિનો",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatMonthLabel(monthKey),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("selected_month_label"),
                                )
                            }
                            OutlinedButton(
                                onClick = { onChangeMonth(shiftMonthKey(monthKey, 1)) },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("next_month_button"),
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "આગળનો મહિનો")
                            }
                        }

                        if (society.adminNotice.isNotBlank() || isMonthEndNow) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isMonthEndNow) Amber50 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, if (isMonthEndNow) Amber600.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isMonthEndNow) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = Amber100) {
                                            Text(
                                                text = "મહિનાના અંતની સૂચના",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Amber700,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "સૂચના: ${society.adminNotice.ifBlank { DEFAULT_MONTH_END_NOTICE }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (isAdminView) {
                                        Button(
                                            onClick = { showMonthEndModal = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                            modifier = Modifier
                                                .height(44.dp)
                                                .testTag("notice_send_members_button"),
                                        ) {
                                            Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("સભ્યોને મોકલો", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. 4-Card KPI Strip
            item {
                val kpiCards = listOf<@Composable (Modifier) -> Unit>(
                    { mod ->
                        KpiRingCard(
                            modifier = mod,
                            title = "જમા ફાળો (કુલ આવક)",
                            amount = formatINR(totalCollected + monthExtraTotal),
                            subtitle = "લક્ષ્યાંક ${formatINR(totalExpected)}" +
                                if (monthExtraTotal > 0L) " · + વધારાનો ${formatINR(monthExtraTotal)}" else "",
                            pct = pct,
                        )
                    },
                    { mod ->
                        KpiSimpleCard(
                            modifier = mod,
                            title = "કુલ ટકાવારી",
                            value = "$pct%",
                            subtitle = "૩૦ મકાનમાંથી વસૂલાત",
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            subColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    { mod ->
                        KpiSimpleCard(
                            modifier = mod,
                            title = "ભરાયેલા મકાન",
                            value = "$paidCount / 30",
                            subtitle = "પૂર્ણ ભરાયેલ",
                            valueColor = Emerald700,
                            subColor = Emerald700,
                        )
                    },
                    { mod ->
                        KpiSimpleCard(
                            modifier = mod,
                            title = "બાકી મકાન",
                            value = "$pendingCount / 30",
                            subtitle = "ફાળો લેવાનો બાકી",
                            valueColor = Amber700,
                            subColor = Amber700,
                        )
                    },
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    kpiCards.chunked(kpiColumns).forEach { rowCards ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowCards.forEach { card -> card(Modifier.weight(1f)) }
                            if (rowCards.size < kpiColumns) {
                                repeat(kpiColumns - rowCards.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            // 3. Admin 6-Month Chart
            if (isAdminView) {
                item {
                    SixMonthTrendCard(
                        monthKey = monthKey,
                        currentMonthRegularCollected = totalCollected,
                        currentMonthPaidCount = paidCount,
                        ledgersMap = sixMonthLedgersMap,
                        extraContributions = extraContributions,
                        isLoading = isLoadingSixMonth,
                    )
                }
            }

            // 4. Filter Chips, Search & Admin Action Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filterMode == HouseFilterMode.ALL,
                            onClick = { filterMode = HouseFilterMode.ALL },
                            label = { Text("બધા (30)") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("filter_all_chip"),
                        )
                        FilterChip(
                            selected = filterMode == HouseFilterMode.PAID,
                            onClick = { filterMode = HouseFilterMode.PAID },
                            label = { Text("ભરાયેલ ($paidCount)") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("filter_paid_chip"),
                        )
                        FilterChip(
                            selected = filterMode == HouseFilterMode.PENDING,
                            onClick = { filterMode = HouseFilterMode.PENDING },
                            label = { Text("બાકી ($pendingCount)") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("filter_pending_chip"),
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("મકાન નંબર, નામ કે રસીદ શોધો...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "શોધો") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monthly_search_input"),
                    )

                    if (isAdminView) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { showExtraModalType = "extra_falo" },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("admin_add_extra_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("વધારાનો ફાળો / બીજી રકમ")
                            }
                            Button(
                                onClick = { showWaModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("admin_open_wa_modal_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("બાકીને WhatsApp ($pendingCount)")
                            }
                            Button(
                                onClick = { showMonthEndModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Amber600),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("admin_open_month_end_button"),
                            ) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("મહિનાના અંતની માહિતી")
                            }
                            OutlinedButton(
                                onClick = onExportMonthlyExcel,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("admin_monthly_excel_button"),
                            ) {
                                Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("મહિનાની Excel")
                            }
                            OutlinedButton(
                                onClick = { onExportAnnualExcel(selectedYear) },
                                enabled = !exportingAnnual,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("admin_annual_excel_button"),
                            ) {
                                Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (exportingAnnual) "તૈયાર થાય છે..." else "વાર્ષિક Excel ($selectedYear)")
                            }
                        }
                    }
                }
            }

            // 5. Personal Prior Pending Alert for Normal Member
            if (myPriorPending != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.History, contentDescription = "બાકી ફાળો", tint = MaterialTheme.colorScheme.error)
                                Text(
                                    text = "તમારા ${formatHouseCode(linkedHouseNumber)} નો આગળના મહિનાનો ફાળો બાકી છે: ${formatINR(myPriorPending.first)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                myPriorPending.second.forEach { m ->
                                    Button(
                                        onClick = { onChangeMonth(m.monthKey) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.height(44.dp),
                                    ) {
                                        Text("${formatMonthLabel(m.monthKey)} (${formatINR(m.pendingAmount)}) ભરો")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Society-wide Prior Pending Expandable Banner
            if (housesWithPriorPending.isNotEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = Amber50,
                        border = BorderStroke(1.dp, Amber600.copy(alpha = 0.35f)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showPriorPendingPanel = !showPriorPendingPanel }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = "આગળના બાકી", tint = Amber700)
                                    Column {
                                        Text(
                                            text = "આગળના મહિનાનો બાકી ફાળો · ${housesWithPriorPending.size} મકાન",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "કુલ પાછલું બાકી: ${formatINR(totalPriorPendingAmount)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            color = Amber700,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (showPriorPendingPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showPriorPendingPanel) "છુપાવો" else "જુઓ",
                                )
                            }

                            if (showPriorPendingPanel) {
                                HorizontalDivider(color = Amber600.copy(alpha = 0.25f))
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    housesWithPriorPending.forEach { item ->
                                        val hId = formatHouseId(item.row.houseNumber)
                                        val phone = if (isAdminView) houseContacts[hId]?.phone.orEmpty() else ""
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surface,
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
                                                        Text("${item.row.houseCode} · ${item.row.residentName}", style = MaterialTheme.typography.titleSmall)
                                                        Text(
                                                            text = "કુલ બાકી: ${formatINR(item.totalPending)}",
                                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                                            color = MaterialTheme.colorScheme.error,
                                                        )
                                                    }
                                                    if (isAdminView) {
                                                        val waMsg = WhatsAppHelper.buildPendingReminderMessage(
                                                            societyName = society.name,
                                                            houseNumber = item.row.houseNumber,
                                                            residentName = item.row.residentName,
                                                            monthKey = monthKey,
                                                            pendingAmount = 0L,
                                                            upiId = society.upiId,
                                                            priorDues = item.months,
                                                        )
                                                        Button(
                                                            onClick = { WhatsAppHelper.openWhatsAppUrl(context, phone, waMsg) },
                                                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                                            modifier = Modifier.height(44.dp),
                                                        ) {
                                                            Text("WhatsApp")
                                                        }
                                                    }
                                                }
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    item.months.forEach { m ->
                                                        OutlinedButton(
                                                            onClick = { onChangeMonth(m.monthKey) },
                                                            modifier = Modifier.height(40.dp),
                                                        ) {
                                                            Text(
                                                                text = "${formatMonthLabel(m.monthKey)}: ${formatINR(m.pendingAmount)} →",
                                                                style = MaterialTheme.typography.labelSmall,
                                                            )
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
                }
            }

            // 7. 30 Houses Grid
            if (filteredRows.isEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Text(
                            text = "શોધ મુજબ કોઈ મકાન મળ્યું નથી.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                        )
                    }
                }
            } else {
                val chunkedRows = filteredRows.chunked(columns)
                items(chunkedRows.size, key = { idx -> chunkedRows[idx].first().houseNumber }) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        chunkedRows[idx].forEach { row ->
                            val houseId = formatHouseId(row.houseNumber)
                            val priorDue = priorPendingByHouseId[houseId]
                            val savedPhone = if (isAdminView) houseContacts[houseId]?.phone.orEmpty() else ""
                            HouseRowCard(
                                modifier = Modifier.weight(1f),
                                row = row,
                                isMine = !isAdminView && linkedHouseNumber == row.houseNumber,
                                isAdminView = isAdminView,
                                extraAmount = extraByHouseNum[row.houseNumber] ?: 0L,
                                priorDueTotal = priorDue?.first ?: 0L,
                                priorDueCount = priorDue?.second?.size ?: 0,
                                priorDueFirstMonth = priorDue?.second?.firstOrNull()?.monthKey,
                                onCardClick = {
                                    if (isAdminView) {
                                        editingHouseNum = row.houseNumber
                                    } else if (row.status == "paid" || row.status == "partial") {
                                        val c = contributionsByHouseId[houseId]
                                        receiptView = ReceiptData(
                                            societyName = society.name,
                                            houseNumber = row.houseNumber,
                                            houseCode = row.houseCode,
                                            residentName = row.residentName,
                                            monthKey = monthKey,
                                            paidAmount = row.paidAmount,
                                            paymentMode = row.paymentMode,
                                            paidDate = row.paidDate,
                                            receiptNo = row.receiptNo.ifBlank { c?.receiptNo.orEmpty() },
                                            note = c?.note.orEmpty(),
                                        )
                                    } else {
                                        requestHouseNum = row.houseNumber
                                    }
                                },
                                onReceiptClick = {
                                    val c = contributionsByHouseId[houseId]
                                    receiptView = ReceiptData(
                                        societyName = society.name,
                                        houseNumber = row.houseNumber,
                                        houseCode = row.houseCode,
                                        residentName = row.residentName,
                                        monthKey = monthKey,
                                        paidAmount = row.paidAmount,
                                        paymentMode = row.paymentMode,
                                        paidDate = row.paidDate,
                                        receiptNo = row.receiptNo.ifBlank { c?.receiptNo.orEmpty() },
                                        note = c?.note.orEmpty(),
                                        phone = savedPhone,
                                    )
                                },
                                onWhatsAppClick = {
                                    val pendingAmt = maxOf(0L, row.expectedAmount - row.paidAmount)
                                    val msg = WhatsAppHelper.buildPendingReminderMessage(
                                        societyName = society.name,
                                        houseNumber = row.houseNumber,
                                        residentName = row.residentName,
                                        monthKey = monthKey,
                                        pendingAmount = pendingAmt,
                                        upiId = society.upiId,
                                        priorDues = priorDue?.second.orEmpty(),
                                    )
                                    WhatsAppHelper.openWhatsAppUrl(context, savedPhone, msg)
                                },
                            )
                        }
                        if (chunkedRows[idx].size < columns) {
                            repeat(columns - chunkedRows[idx].size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            // 8. Extra Contributions Section
            if (monthExtras.isNotEmpty() || isAdminView) {
                item {
                    ExtraContributionsSection(
                        monthKey = monthKey,
                        isAdminView = isAdminView,
                        monthExtras = monthExtras,
                        filteredMonthExtras = filteredMonthExtras,
                        monthExtraTotal = monthExtraTotal,
                        monthExtraBreakdown = monthExtraBreakdown,
                        extraTitleFilter = extraTitleFilter,
                        onSelectTitleFilter = { t -> extraTitleFilter = t },
                        onOpenAddExtra = { type -> showExtraModalType = type },
                        onOpenReceipt = { ex ->
                            val hId = if (ex.houseNumber > 0) formatHouseId(ex.houseNumber) else ""
                            receiptView = ReceiptData(
                                societyName = society.name,
                                houseNumber = ex.houseNumber,
                                houseCode = if (ex.houseNumber > 0) formatHouseCode(ex.houseNumber) else "અન્ય / સામાન્ય",
                                residentName = ex.contributorName,
                                monthKey = ex.monthKey,
                                paidAmount = ex.amount,
                                paymentMode = ex.paymentMode,
                                paidDate = ex.entryDate,
                                receiptNo = ex.receiptNo,
                                note = ex.note,
                                subtitle = "${EXTRA_ENTRY_TYPE_LABELS[ex.entryType]} · ${ex.title}",
                                phone = if (isAdminView && hId.isNotEmpty()) houseContacts[hId]?.phone.orEmpty() else "",
                            )
                        },
                        onDeleteExtra = onDeleteExtraContribution,
                    )
                }
            }
        }
    }

    // Dialogs
    editingHouseNum?.let { hNum ->
        val houseId = formatHouseId(hNum)
        val row = houseRows.find { it.houseNumber == hNum } ?: return@let
        AdminPaymentDialog(
            houseNum = hNum,
            monthKey = monthKey,
            society = society,
            row = row,
            existingContrib = contributionsByHouseId[houseId],
            house = houses.find { it.houseId == houseId },
            savedPhone = houseContacts[houseId]?.phone.orEmpty(),
            priorDues = priorPendingByHouseId[houseId]?.second.orEmpty(),
            availableExtraTitles = availableExtraTitles,
            onAddDynamicTitle = onAddDynamicTitle,
            onJumpToMonth = onChangeMonth,
            onOpenReceipt = { receiptView = it },
            onSave = onRecordPayment,
            onDismiss = { editingHouseNum = null },
        )
    }

    showExtraModalType?.let { type ->
        StandaloneExtraDialog(
            monthKey = monthKey,
            initialType = type,
            houseRows = houseRows,
            existingExtrasCount = monthExtras.size,
            availableExtraTitles = availableExtraTitles,
            onAddDynamicTitle = onAddDynamicTitle,
            onSave = onAddExtraContribution,
            onDismiss = { showExtraModalType = null },
        )
    }

    requestHouseNum?.let { hNum ->
        val row = houseRows.find { it.houseNumber == hNum }
        val unitAmt = row?.expectedAmount ?: society.defaultMonthlyAmount
        MemberPaymentRequestDialog(
            houseNum = hNum,
            monthKey = monthKey,
            society = society,
            unitAmount = unitAmt,
            onCopyUpi = onNotify,
            onSubmit = onSubmitPaymentRequest,
            onDismiss = { requestHouseNum = null },
        )
    }

    if (showWaModal && isAdminView) {
        WhatsAppPendingRemindersDialog(
            monthKey = monthKey,
            society = society,
            pendingRows = pendingRows,
            housesWithPriorPending = housesWithPriorPending,
            houseContacts = houseContacts,
            onSaveInlinePhone = onSaveInlinePhone,
            onNotify = onNotify,
            onDismiss = { showWaModal = false },
        )
    }

    if (showMonthEndModal && isAdminView) {
        MonthEndNoticeDialog(
            monthKey = monthKey,
            society = society,
            houseRows = houseRows,
            houses = houses,
            houseContacts = houseContacts,
            onSaveNoticeToApp = onSaveNoticeToApp,
            onNotify = onNotify,
            onDismiss = { showMonthEndModal = false },
        )
    }

    ReceiptSheetDialog(receipt = receiptView, onClose = { receiptView = null })
}

@Composable
private fun KpiRingCard(
    modifier: Modifier,
    title: String,
    amount: String,
    subtitle: String,
    pct: Int,
) {
    val trackColor = MaterialTheme.colorScheme.outline
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Canvas(modifier = Modifier.size(48.dp)) {
                val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                drawArc(color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
                drawArc(
                    color = Teal700,
                    startAngle = -90f,
                    sweepAngle = (pct / 100f) * 360f,
                    useCenter = false,
                    style = stroke,
                )
            }
        }
    }
}

@Composable
private fun KpiSimpleCard(
    modifier: Modifier,
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    subColor: Color,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun HouseRowCard(
    modifier: Modifier,
    row: HouseLedgerSummary,
    isMine: Boolean,
    isAdminView: Boolean,
    extraAmount: Long,
    priorDueTotal: Long,
    priorDueCount: Int,
    priorDueFirstMonth: String?,
    onCardClick: () -> Unit,
    onReceiptClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
) {
    val isPaid = row.status == "paid"
    val isPartial = row.status == "partial"
    val badgeBg = when {
        isPaid -> Emerald100
        isPartial -> Sky50
        else -> Amber100
    }
    val badgeFg = when {
        isPaid -> Emerald700
        isPartial -> Sky700
        else -> Amber700
    }
    val borderColor = when {
        isMine -> MaterialTheme.colorScheme.primary
        priorDueTotal > 0L -> Amber600.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = modifier
            .testTag("house_card_${row.houseNumber}")
            .clickable(onClick = onCardClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (isMine) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(12.dp),
                color = badgeBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = row.houseNumber.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMine) "${row.residentName} · તમારું મકાન" else row.residentName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val amtStr = formatINR(if (isPaid || isPartial) row.paidAmount else row.expectedAmount)
                val modeStr = if (row.paymentMode != "none") " · ${PAYMENT_MODE_LABELS[row.paymentMode]}" else ""
                val extraStr = if (extraAmount > 0L) " · +${formatINR(extraAmount)} વધારાનો" else ""
                Text(
                    text = "${row.houseCode} · $amtStr$modeStr$extraStr",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (priorDueTotal > 0L) {
                    val mInfo = if (priorDueCount == 1 && priorDueFirstMonth != null) {
                        formatMonthLabel(priorDueFirstMonth)
                    } else "$priorDueCount માસ"
                    Text(
                        text = "આગળના બાકી: ${formatINR(priorDueTotal)} ($mInfo)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPaid) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = STATUS_LABELS["paid"],
                        tint = Emerald700,
                        modifier = Modifier.size(20.dp),
                    )
                    if (isAdminView && priorDueTotal > 0L) {
                        IconButton(onClick = onWhatsAppClick, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "આગળના બાકી WhatsApp", tint = Amber700)
                        }
                    }
                    IconButton(
                        onClick = onReceiptClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("house_receipt_button_${row.houseNumber}"),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = "રસીદ જુઓ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Icon(
                        imageVector = if (isPartial) Icons.Rounded.Schedule else Icons.Rounded.ErrorOutline,
                        contentDescription = if (isPartial) STATUS_LABELS["partial"] else STATUS_LABELS["pending"],
                        tint = if (isPartial) Sky700 else Amber700,
                        modifier = Modifier.size(20.dp),
                    )
                    if (isAdminView) {
                        IconButton(
                            onClick = onWhatsAppClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("house_wa_button_${row.houseNumber}"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "WhatsApp રિમાઇન્ડર", tint = Emerald700)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraContributionsSection(
    monthKey: String,
    isAdminView: Boolean,
    monthExtras: List<ExtraContribution>,
    filteredMonthExtras: List<ExtraContribution>,
    monthExtraTotal: Long,
    monthExtraBreakdown: List<Triple<String, Int, Long>>,
    extraTitleFilter: String,
    onSelectTitleFilter: (String) -> Unit,
    onOpenAddExtra: (String) -> Unit,
    onOpenReceipt: (ExtraContribution) -> Unit,
    onDeleteExtra: (String) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "વધારાનો ફાળો અને અન્ય રકમ (${monthExtras.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${formatMonthLabel(monthKey)} નો કુલ વધારાનો / અન્ય જમા: ${formatINR(monthExtraTotal)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isAdminView) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onOpenAddExtra("extra_falo") }, modifier = Modifier.height(44.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("વધારાનો ફાળો")
                        }
                        OutlinedButton(onClick = { onOpenAddExtra("other_amount") }, modifier = Modifier.height(44.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("બીજી રકમ")
                        }
                    }
                }
            }

            if (monthExtras.isEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    text = "આ મહિનામાં કોઈ વધારાનો ફાળો કે અન્ય રકમ નોંધાયેલ નથી.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp),
                )
            } else {
                if (monthExtraBreakdown.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = extraTitleFilter == "all",
                            onClick = { onSelectTitleFilter("all") },
                            label = { Text("બધા (${monthExtras.size}) · ${formatINR(monthExtraTotal)}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                        monthExtraBreakdown.forEach { (title, count, total) ->
                            FilterChip(
                                selected = extraTitleFilter == title,
                                onClick = {
                                    onSelectTitleFilter(if (extraTitleFilter == title) "all" else title)
                                },
                                label = { Text("$title ($count) · ${formatINR(total)}") },
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                filteredMonthExtras.forEachIndexed { idx, ex ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ex.title} · ${ex.contributorName}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val srcLabel = if (ex.houseNumber > 0) formatHouseCode(ex.houseNumber) else "અન્ય / સામાન્ય"
                            Text(
                                text = "${EXTRA_ENTRY_TYPE_LABELS[ex.entryType]} · $srcLabel · ${PAYMENT_MODE_LABELS[ex.paymentMode]} · ${ex.entryDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatINR(ex.amount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            IconButton(onClick = { onOpenReceipt(ex) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Description, contentDescription = "વધારાની રસીદ જુઓ")
                            }
                            if (isAdminView) {
                                IconButton(onClick = { onDeleteExtra(ex.entryId) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "એન્ટ્રી કાઢી નાખો", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
