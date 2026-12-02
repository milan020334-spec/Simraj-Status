package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Contribution
import com.example.data.model.EXPENSE_CATEGORY_LABELS
import com.example.data.model.Expense
import com.example.data.model.ExtraContribution
import com.example.data.model.MonthlyLedger
import com.example.data.model.SchemaLimits
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.getTodayIsoDate
import com.example.ui.theme.Amber700
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreen(
    isAdminView: Boolean,
    monthKey: String,
    contributionsByHouseId: Map<String, Contribution>,
    monthlyLedger: MonthlyLedger?,
    expenses: List<Expense>,
    extraContributions: List<ExtraContribution>,
    exportingAnnual: Boolean,
    onAddExpense: suspend (title: String, category: String, amount: Long, expenseDate: String, note: String) -> Result<Unit>,
    onDeleteExpense: (String) -> Unit,
    onExportMonthlyExcel: () -> Unit,
    onExportAnnualExcel: (Int) -> Unit,
    onExportMonthlyCsv: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val initialYear = remember(monthKey) {
        monthKey.substringBefore("-").toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
    }
    var selectedYear by remember(initialYear) { mutableIntStateOf(initialYear) }
    var yearMenuOpen by remember { mutableStateOf(false) }
    val yearOptions = remember(initialYear) {
        val cur = Calendar.getInstance().get(Calendar.YEAR)
        listOf(cur - 1, cur, cur + 1, initialYear).distinct().sorted()
    }

    val monthExpenses = remember(expenses, monthKey) { expenses.filter { it.monthKey == monthKey } }
    val monthExtras = remember(extraContributions, monthKey) { extraContributions.filter { it.monthKey == monthKey } }

    val totalCollected = remember(contributionsByHouseId, monthlyLedger) {
        if (contributionsByHouseId.isNotEmpty()) {
            contributionsByHouseId.values.sumOf { it.paidAmount }
        } else {
            monthlyLedger?.totalCollected ?: 0L
        }
    }
    val monthExtraTotal = remember(monthExtras) { monthExtras.sumOf { it.amount } }
    val totalIncome = totalCollected + monthExtraTotal
    val totalExpenses = remember(monthExpenses) { monthExpenses.sumOf { it.amount } }
    val netBalance = totalIncome - totalExpenses

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Balance Summary Cards
            item {
                val cards = listOf<@Composable (Modifier) -> Unit>(
                    { mod ->
                        BalanceCard(
                            modifier = mod,
                            label = "${formatMonthLabel(monthKey)} · કુલ આવક (ફાળો)",
                            amount = formatINR(totalIncome),
                            sub = if (monthExtraTotal > 0L) "માસિક ${formatINR(totalCollected)} + વધારાનો ${formatINR(monthExtraTotal)}" else null,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    { mod ->
                        BalanceCard(
                            modifier = mod,
                            label = "${formatMonthLabel(monthKey)} · કુલ ખર્ચ",
                            amount = formatINR(totalExpenses),
                            sub = null,
                            color = Amber700,
                        )
                    },
                    { mod ->
                        BalanceCard(
                            modifier = mod,
                            label = "મહિનાની ચોખ્ખી બચત",
                            amount = formatINR(netBalance),
                            sub = null,
                            color = if (netBalance >= 0L) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        )
                    },
                )

                if (isWide) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        cards.forEach { it(Modifier.weight(1f)) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        cards.forEach { it(Modifier.fillMaxWidth()) }
                    }
                }
            }

            // Admin Excel & CSV Export Bar
            if (isAdminView) {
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
                            Column {
                                Text("Excel અને CSV રિપોર્ટ ડાઉનલોડ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "મહિના મુજબ અને આખા વર્ષના ૩૦ મકાનો + ખર્ચની Excel ફાઇલ શેર/સેવ કરો.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onExportMonthlyExcel,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("expenses_monthly_excel_button"),
                                ) {
                                    Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("મહિનાની Excel ($monthKey)")
                                }

                                Box {
                                    OutlinedButton(
                                        onClick = { yearMenuOpen = true },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Text(selectedYear.toString(), fontFamily = MonoFontFamily)
                                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "વર્ષ પસંદ કરો")
                                    }
                                    DropdownMenu(expanded = yearMenuOpen, onDismissRequest = { yearMenuOpen = false }) {
                                        yearOptions.forEach { y ->
                                            DropdownMenuItem(
                                                text = { Text(y.toString(), fontFamily = MonoFontFamily) },
                                                onClick = { selectedYear = y; yearMenuOpen = false },
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onExportAnnualExcel(selectedYear) },
                                    enabled = !exportingAnnual,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("expenses_annual_excel_button"),
                                ) {
                                    Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(if (exportingAnnual) "તૈયાર થાય છે..." else "વાર્ષિક Excel")
                                }

                                OutlinedButton(
                                    onClick = onExportMonthlyCsv,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("expenses_csv_button"),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("CSV")
                                }
                            }
                        }
                    }
                }
            }

            // Header + Add button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatMonthLabel(monthKey)} — સોસાયટી ખર્ચની યાદી",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (isAdminView) {
                        Button(
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_expense_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("ખર્ચ ઉમેરો")
                        }
                    }
                }
            }

            // Expense List
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    if (monthExpenses.isEmpty()) {
                        Text(
                            text = "આ મહિનામાં હજુ સુધી કોઈ ખર્ચ નોંધાયો નથી.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            monthExpenses.forEachIndexed { idx, exp ->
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
                                            text = exp.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val catLabel = EXPENSE_CATEGORY_LABELS[exp.category] ?: exp.category
                                        val noteStr = if (exp.note.isNotBlank()) " · ${exp.note}" else ""
                                        Text(
                                            text = "$catLabel · ${exp.expenseDate}$noteStr",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = formatINR(exp.amount),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(end = 4.dp),
                                        )
                                        if (isAdminView) {
                                            IconButton(
                                                onClick = { onDeleteExpense(exp.expenseId) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("delete_expense_${exp.expenseId}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "ખર્ચ કાઢી નાખો",
                                                    tint = MaterialTheme.colorScheme.error,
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

    if (showAddDialog && isAdminView) {
        AddExpenseDialog(
            onSave = onAddExpense,
            onDismiss = { showAddDialog = false },
        )
    }
}

@Composable
private fun BalanceCard(
    modifier: Modifier,
    label: String,
    amount: String,
    sub: String?,
    color: Color,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = amount,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (!sub.isNullOrBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddExpenseDialog(
    onSave: suspend (title: String, category: String, amount: Long, expenseDate: String, note: String) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("safai") }
    var amount by remember { mutableStateOf("") }
    var expenseDate by remember { mutableStateOf(getTodayIsoDate()) }
    var note by remember { mutableStateOf("") }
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
                    Text("નવો ખર્ચ ઉમેરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(SchemaLimits.EXPENSE_TITLE_MAX) },
                        label = { Text("ખર્ચનું નામ") },
                        placeholder = { Text("દા.ત. સ્ટ્રીટ લાઇટ બિલ / સફાઈ કામદાર") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_title_input"),
                    )

                    Text("કેટેગરી", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EXPENSE_CATEGORY_LABELS.forEach { (k, lbl) ->
                            FilterChip(
                                selected = category == k,
                                onClick = { category = k },
                                label = { Text(lbl) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { v -> amount = v.filter { it.isDigit() }.take(6) },
                            label = { Text("રકમ (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expense_amount_input"),
                        )
                        OutlinedTextField(
                            value = expenseDate,
                            onValueChange = { expenseDate = it.take(20) },
                            label = { Text("તારીખ") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(SchemaLimits.NOTE_MAX) },
                        label = { Text("નોંધ (વૈકલ્પિક)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            val amt = amount.toLongOrNull() ?: 0L
                            if (title.trim().length < 2 || amt <= 0L) return@Button
                            saving = true
                            scope.launch {
                                val res = onSave(title.trim(), category, amt, expenseDate, note)
                                saving = false
                                if (res.isSuccess) onDismiss()
                            }
                        },
                        enabled = !saving && title.trim().length >= 2 && (amount.toLongOrNull() ?: 0L) > 0L,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("expense_save_button"),
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Text("ખર્ચ સેવ કરો")
                    }
                }
            }
        }
    }
}
