package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Contribution
import com.example.data.model.House
import com.example.data.model.HouseContact
import com.example.data.model.MonthlyLedger
import com.example.data.model.PAYMENT_MODE_LABELS
import com.example.data.model.ReceiptData
import com.example.data.model.STATUS_LABELS
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.UserProfile
import com.example.data.model.formatHouseCode
import com.example.data.model.formatHouseId
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.ui.theme.MonoFontFamily
import com.example.utils.WhatsAppHelper
import kotlinx.coroutines.launch

private data class HouseDirectoryItem(
    val houseNumber: Int,
    val houseId: String,
    val houseCode: String,
    val residentName: String,
    val monthlyAmount: Long,
    val isActive: Boolean,
    val memberUid: String,
    val phone: String,
)

@Composable
fun HousesDirectoryScreen(
    isAdminView: Boolean,
    userProfile: UserProfile?,
    society: Society,
    monthKey: String,
    houses: List<House>,
    houseContacts: Map<String, HouseContact>,
    contributionsByHouseId: Map<String, Contribution>,
    monthlyLedger: MonthlyLedger?,
    allUsers: List<UserProfile>,
    myContributions: List<Contribution>,
    onSaveMyHouse: suspend (Int) -> Result<Unit>,
    onSaveHouseAndContact: suspend (
        house: House,
        residentName: String,
        monthlyAmount: Long,
        memberUid: String,
        isActive: Boolean,
        phone: String,
        notes: String,
    ) -> Result<Unit>,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var editingHouse by remember { mutableStateOf<House?>(null) }
    var receiptView by remember { mutableStateOf<ReceiptData?>(null) }

    var selectedMyHouse by remember(userProfile?.linkedHouseNumber) {
        mutableIntStateOf(userProfile?.linkedHouseNumber ?: 0)
    }
    var myHouseMenuOpen by remember { mutableStateOf(false) }
    var savingMyHouse by remember { mutableStateOf(false) }

    val directoryList = remember(houses, monthlyLedger, houseContacts, isAdminView, society.defaultMonthlyAmount, searchQuery) {
        val list = (1..30).map { i ->
            val hId = formatHouseId(i)
            val h = houses.find { it.houseId == hId }
            val ledgerItem = monthlyLedger?.housesStatus?.get(hId)
            val contact = houseContacts[hId]
            HouseDirectoryItem(
                houseNumber = i,
                houseId = hId,
                houseCode = h?.houseCode ?: ledgerItem?.houseCode ?: formatHouseCode(i),
                residentName = h?.residentName ?: ledgerItem?.residentName ?: "${formatHouseCode(i)} પરિવાર",
                monthlyAmount = h?.monthlyAmount ?: ledgerItem?.expectedAmount ?: society.defaultMonthlyAmount,
                isActive = h?.isActive ?: true,
                memberUid = h?.memberUid.orEmpty(),
                phone = if (isAdminView) contact?.phone.orEmpty() else "",
            )
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) list
        else list.filter {
            it.houseNumber.toString().contains(q) ||
                it.houseCode.lowercase().contains(q) ||
                it.residentName.lowercase().contains(q)
        }
    }

    fun copyPendingWhatsAppList() {
        val pendingLines = mutableListOf<String>()
        for (i in 1..30) {
            val hId = formatHouseId(i)
            val h = houses.find { it.houseId == hId }
            val c = contributionsByHouseId[hId]
            if (h?.isActive == false) continue
            if (c == null || c.status != "paid") {
                val amt = if (c != null) maxOf(0L, c.expectedAmount - c.paidAmount) else (h?.monthlyAmount ?: society.defaultMonthlyAmount)
                pendingLines.add("$i. ${h?.residentName ?: formatHouseCode(i)} — ${formatINR(amt)}")
            }
        }
        val header = "*${society.name}*\n${formatMonthLabel(monthKey)} નો બાકી ફાળો:\n\n"
        val body = if (pendingLines.isNotEmpty()) pendingLines.joinToString("\n") else "આ મહિનાનો બધો ફાળો જમા થઈ ગયો છે!"
        val footer = if (society.upiId.isNotBlank()) "\n\nUPI ID: ${society.upiId}" else ""
        WhatsAppHelper.copyToClipboard(context, "Pending List", "$header$body$footer")
        onNotify("બાકી ફાળાની યાદી કોપી થઈ ગઈ. હવે WhatsApp માં પેસ્ટ કરી શકો છો.")
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 960.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!isAdminView) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        modifier = Modifier.size(40.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Home, contentDescription = "મારું મકાન", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Column {
                                        Text("મારું મકાન", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("તમારો મકાન નંબર પસંદ કરો", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = { myHouseMenuOpen = true },
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("my_house_picker_button"),
                                        ) {
                                            Text(
                                                text = if (selectedMyHouse > 0) formatHouseCode(selectedMyHouse) else "મકાન પસંદ કરો (1 થી 30)",
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "પસંદ કરો")
                                        }
                                        DropdownMenu(
                                            expanded = myHouseMenuOpen,
                                            onDismissRequest = { myHouseMenuOpen = false },
                                            modifier = Modifier.heightIn(max = 320.dp),
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("કોઈ મકાન નહીં") },
                                                onClick = { selectedMyHouse = 0; myHouseMenuOpen = false },
                                            )
                                            (1..30).forEach { num ->
                                                DropdownMenuItem(
                                                    text = { Text(formatHouseCode(num)) },
                                                    onClick = { selectedMyHouse = num; myHouseMenuOpen = false },
                                                )
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            savingMyHouse = true
                                            scope.launch {
                                                onSaveMyHouse(selectedMyHouse)
                                                savingMyHouse = false
                                            }
                                        },
                                        enabled = !savingMyHouse,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("save_my_house_button"),
                                    ) {
                                        Text(if (savingMyHouse) "..." else "સેવ કરો")
                                    }
                                }

                                Text(
                                    text = "સત્તાવાર રસીદ અને ઇતિહાસ જોવા માટે એડમિન દ્વારા તમારું Google એકાઉન્ટ તમારા મકાન સાથે લિંક થવું જરૂરી છે.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("મારા લિંક થયેલા મકાનની રસીદો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (myContributions.isEmpty()) {
                                    Text(
                                        text = "હજુ સુધી કોઈ લિંક થયેલ રસીદ ઉપલબ્ધ નથી. એડમિન તમારા એકાઉન્ટને મકાન સાથે લિંક કરશે એટલે અહીં બધી રસીદો દેખાશે.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    myContributions.forEachIndexed { idx, c ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${formatMonthLabel(c.monthKey)} · ${formatHouseCode(c.houseNumber)}", style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = "${STATUS_LABELS[c.status]} · ${PAYMENT_MODE_LABELS[c.paymentMode]} · ${c.paidDate.ifBlank { "-" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = formatINR(c.paidAmount),
                                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                if (c.status != "pending") {
                                                    OutlinedButton(
                                                        onClick = {
                                                            receiptView = ReceiptData(
                                                                societyName = society.name,
                                                                houseNumber = c.houseNumber,
                                                                houseCode = formatHouseCode(c.houseNumber),
                                                                residentName = c.residentName,
                                                                monthKey = c.monthKey,
                                                                paidAmount = c.paidAmount,
                                                                paymentMode = c.paymentMode,
                                                                paidDate = c.paidDate,
                                                                receiptNo = c.receiptNo,
                                                                note = c.note,
                                                            )
                                                        },
                                                        modifier = Modifier.height(44.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.size(4.dp))
                                                        Text("રસીદ")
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

            // Search + Admin Copy Pending WA List
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("૩૦ મકાનમાંથી શોધો...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "શોધો") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("houses_search_input"),
                    )
                    if (isAdminView) {
                        Button(
                            onClick = { copyPendingWhatsAppList() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("houses_copy_pending_wa_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("બાકી યાદી કોપી કરો (WhatsApp)")
                        }
                    }
                }
            }

            // 30 Houses Directory Grid
            val chunked = directoryList.chunked(columns)
            items(chunked.size, key = { idx -> chunked[idx].first().houseId }) { idx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    chunked[idx].forEach { item ->
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("directory_house_card_${item.houseNumber}"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = item.houseNumber.toString().padStart(2, '0'),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.residentName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "${item.houseCode} · ${formatINR(item.monthlyAmount)}/માસ",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (item.phone.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.Phone, contentDescription = "મોબાઇલ", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = item.phone,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (isAdminView) {
                                    IconButton(
                                        onClick = { editingHouse = houses.find { it.houseId == item.houseId } },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("edit_house_button_${item.houseNumber}"),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "${item.houseCode} એડિટ કરો")
                                    }
                                }
                            }
                        }
                    }
                    if (chunked[idx].size < columns) {
                        repeat(columns - chunked[idx].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    editingHouse?.let { house ->
        val contact = houseContacts[house.houseId]
        EditHouseDialog(
            house = house,
            initialPhone = contact?.phone.orEmpty(),
            initialNotes = contact?.notes.orEmpty(),
            defaultMonthlyAmount = society.defaultMonthlyAmount,
            allUsers = allUsers,
            onSave = { name, amount, memberUid, isActive, phone, notes ->
                onSaveHouseAndContact(house, name, amount, memberUid, isActive, phone, notes)
            },
            onDismiss = { editingHouse = null },
        )
    }

    ReceiptSheetDialog(receipt = receiptView, onClose = { receiptView = null })
}

@Composable
private fun EditHouseDialog(
    house: House,
    initialPhone: String,
    initialNotes: String,
    defaultMonthlyAmount: Long,
    allUsers: List<UserProfile>,
    onSave: suspend (
        residentName: String,
        monthlyAmount: Long,
        memberUid: String,
        isActive: Boolean,
        phone: String,
        notes: String,
    ) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }

    var residentName by remember(house.houseId) { mutableStateOf(house.residentName) }
    var monthlyAmount by remember(house.houseId) { mutableStateOf(house.monthlyAmount.toString()) }
    var memberUid by remember(house.houseId) { mutableStateOf(house.memberUid) }
    var userMenuOpen by remember { mutableStateOf(false) }
    var isActive by remember(house.houseId) { mutableStateOf(house.isActive) }
    var phone by remember(house.houseId) { mutableStateOf(initialPhone) }
    var notes by remember(house.houseId) { mutableStateOf(initialNotes) }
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
                    Text("${house.houseCode} — વિગત સુધારો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                        value = residentName,
                        onValueChange = { residentName = it.take(SchemaLimits.RESIDENT_NAME_MAX) },
                        label = { Text("રહેવાસી / માલિકનું નામ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_house_name_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = monthlyAmount,
                            onValueChange = { v -> monthlyAmount = v.filter { it.isDigit() }.take(6) },
                            label = { Text("માસિક ફાળો (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(SchemaLimits.PHONE_MAX) },
                            label = { Text("મોબાઇલ નં. (ખાનગી)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = "રજિસ્ટર્ડ યુઝર લિંક કરો (રસીદ જોવા માટે)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { userMenuOpen = true },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            val selectedUser = allUsers.find { it.uid == memberUid }
                            Text(
                                text = selectedUser?.displayName ?: "કોઈ યુઝર લિંક નથી",
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "યુઝર પસંદ કરો")
                        }
                        DropdownMenu(
                            expanded = userMenuOpen,
                            onDismissRequest = { userMenuOpen = false },
                            modifier = Modifier.heightIn(max = 300.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text("કોઈ યુઝર લિંક નથી") },
                                onClick = { memberUid = ""; userMenuOpen = false },
                            )
                            allUsers.forEach { u ->
                                val tag = if (u.linkedHouseNumber > 0) " (મકાન ${u.linkedHouseNumber})" else ""
                                DropdownMenuItem(
                                    text = { Text("${u.displayName}$tag") },
                                    onClick = { memberUid = u.uid; userMenuOpen = false },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(SchemaLimits.NOTE_MAX) },
                        label = { Text("ખાનગી નોંધ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                        Text("મકાન સક્રિય છે (માસિક ફાળામાં ગણતરી કરો)", style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = {
                            saving = true
                            scope.launch {
                                val res = onSave(
                                    residentName,
                                    monthlyAmount.toLongOrNull() ?: defaultMonthlyAmount,
                                    memberUid,
                                    isActive,
                                    phone,
                                    notes,
                                )
                                saving = false
                                if (res.isSuccess) onDismiss()
                            }
                        },
                        enabled = !saving && residentName.isNotBlank(),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_house_dialog_button"),
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Text("વિગતો સેવ કરો")
                    }
                }
            }
        }
    }
}
