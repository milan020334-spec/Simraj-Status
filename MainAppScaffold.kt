package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.SocietyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    viewModel: SocietyViewModel,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val monthKey by viewModel.monthKey.collectAsStateWithLifecycle()
    val previewAsUser by viewModel.previewAsUser.collectAsStateWithLifecycle()
    val societyState by viewModel.societyState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val monthlyLedger by viewModel.monthlyLedger.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val extraContributions by viewModel.extraContributions.collectAsStateWithLifecycle()
    val houses by viewModel.houses.collectAsStateWithLifecycle()
    val houseContacts by viewModel.houseContacts.collectAsStateWithLifecycle()
    val monthContributions by viewModel.monthContributions.collectAsStateWithLifecycle()
    val myContributions by viewModel.myContributions.collectAsStateWithLifecycle()
    val paymentRequests by viewModel.paymentRequests.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val adminRoles by viewModel.adminRoles.collectAsStateWithLifecycle()
    val customExtraTitles by viewModel.customExtraTitles.collectAsStateWithLifecycle()
    val priorLedgersMap by viewModel.priorLedgersMap.collectAsStateWithLifecycle()
    val sixMonthLedgersMap by viewModel.sixMonthLedgersMap.collectAsStateWithLifecycle()
    val isLoadingSixMonth by viewModel.isLoadingSixMonth.collectAsStateWithLifecycle()
    val exportingAnnual by viewModel.exportingAnnual.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val streamError by viewModel.streamError.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(streamError) {
        streamError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStreamError()
        }
    }

    BackHandler(enabled = activeTab != MainTab.MONTHLY) {
        viewModel.selectTab(MainTab.MONTHLY)
    }

    val (societyLoaded, society) = societyState
    val effectiveAdminView = viewModel.isRealAdmin && !previewAsUser
    val pendingRequestCount = remember(paymentRequests) {
        paymentRequests.count { it.status == "pending" }
    }
    val availableTitles = remember(customExtraTitles, extraContributions) {
        viewModel.availableExtraTitles()
    }
    val displayName = userProfile?.displayName?.ifBlank { viewModel.userDisplayName } ?: viewModel.userDisplayName

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 820.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clickable { viewModel.selectTab(MainTab.MONTHLY) }
                                .testTag("brand_home_button"),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_society_logo),
                                contentDescription = "સોસાયટી લોગો",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Text(
                                text = society?.name ?: "ઘર ફાળો · ૩૦ મકાન",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(44.dp)
                                .testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "લૉગઆઉટ",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(4.dp))
                            Text("લૉગઆઉટ", style = MaterialTheme.typography.labelMedium)
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val label = tabLabel(tab, effectiveAdminView, pendingRequestCount, compact = true)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab, pendingRequestCount) },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag("bottom_nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val label = tabLabel(tab, effectiveAdminView, pendingRequestCount, compact = false)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab, pendingRequestCount) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rail_nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Role & Admin Preview Bar
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 1120.dp),
                    ) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = if (effectiveAdminView) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (effectiveAdminView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "$displayName · ${if (effectiveAdminView) "એડમિન" else "સામાન્ય યુઝર"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (viewModel.isRealAdmin) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = !previewAsUser,
                                            onClick = { viewModel.setPreviewAsUser(false) },
                                            label = { Text("એડમિન મોડ", style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                            modifier = Modifier.testTag("mode_admin_chip"),
                                        )
                                        FilterChip(
                                            selected = previewAsUser,
                                            onClick = { viewModel.setPreviewAsUser(true) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                            },
                                            label = { Text("યુઝર પ્રિવ્યુ", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("mode_preview_user_chip"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Main Content Body
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 1120.dp)
                            .fillMaxWidth(),
                    ) {
                        when {
                            !societyLoaded -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                            Text("સોસાયટીનો ડેટા લોડ થઈ રહ્યો છે...", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                            society == null -> {
                                BootstrapSocietyScreen(
                                    isAdmin = viewModel.isRealAdmin,
                                    onInitialize = { name, amt, upi ->
                                        viewModel.initializeSociety(name, amt, upi)
                                    },
                                )
                            }
                            else -> {
                                when (activeTab) {
                                    MainTab.MONTHLY -> MonthlyCollectionScreen(
                                        isAdminView = effectiveAdminView,
                                        society = society,
                                        monthKey = monthKey,
                                        linkedHouseNumber = userProfile?.linkedHouseNumber ?: 0,
                                        houses = houses,
                                        houseContacts = houseContacts,
                                        contributionsByHouseId = monthContributions,
                                        monthlyLedger = monthlyLedger,
                                        extraContributions = extraContributions,
                                        priorLedgersMap = priorLedgersMap,
                                        sixMonthLedgersMap = sixMonthLedgersMap,
                                        isLoadingSixMonth = isLoadingSixMonth,
                                        exportingAnnual = exportingAnnual,
                                        availableExtraTitles = availableTitles,
                                        onChangeMonth = viewModel::changeMonth,
                                        onAddDynamicTitle = viewModel::addDynamicExtraTitle,
                                        onRecordPayment = viewModel::recordPayment,
                                        onAddExtraContribution = viewModel::addExtraContribution,
                                        onDeleteExtraContribution = viewModel::deleteExtraContribution,
                                        onSubmitPaymentRequest = viewModel::submitPaymentRequest,
                                        onSaveInlinePhone = viewModel::saveHousePhoneQuick,
                                        onSaveNoticeToApp = { newNotice ->
                                            viewModel.updateSocietySettings(
                                                name = society.name,
                                                defaultMonthlyAmount = society.defaultMonthlyAmount,
                                                upiId = society.upiId,
                                                adminNotice = newNotice,
                                                successMessage = "આ સૂચના એપના મુખ્ય બોર્ડ પર પણ સેવ થઈ ગઈ.",
                                            )
                                        },
                                        onExportMonthlyExcel = { viewModel.exportMonthlyExcel(context) },
                                        onExportAnnualExcel = { yr -> viewModel.exportAnnualExcel(context, yr) },
                                        onNotify = viewModel::notify,
                                    )
                                    MainTab.HOUSES -> HousesDirectoryScreen(
                                        isAdminView = effectiveAdminView,
                                        userProfile = userProfile,
                                        society = society,
                                        monthKey = monthKey,
                                        houses = houses,
                                        houseContacts = houseContacts,
                                        contributionsByHouseId = monthContributions,
                                        monthlyLedger = monthlyLedger,
                                        allUsers = allUsers,
                                        myContributions = myContributions,
                                        onSaveMyHouse = viewModel::updateMyLinkedHouse,
                                        onSaveHouseAndContact = viewModel::saveHouseAndContact,
                                        onNotify = viewModel::notify,
                                    )
                                    MainTab.EXPENSES -> ExpensesScreen(
                                        isAdminView = effectiveAdminView,
                                        monthKey = monthKey,
                                        contributionsByHouseId = monthContributions,
                                        monthlyLedger = monthlyLedger,
                                        expenses = expenses,
                                        extraContributions = extraContributions,
                                        exportingAnnual = exportingAnnual,
                                        onAddExpense = viewModel::addExpense,
                                        onDeleteExpense = viewModel::deleteExpense,
                                        onExportMonthlyExcel = { viewModel.exportMonthlyExcel(context) },
                                        onExportAnnualExcel = { yr -> viewModel.exportAnnualExcel(context, yr) },
                                        onExportMonthlyCsv = { viewModel.exportMonthlyCsv(context) },
                                    )
                                    MainTab.SETTINGS -> SettingsAndRequestsScreen(
                                        isAdminView = effectiveAdminView,
                                        userUid = viewModel.uid,
                                        linkedHouseNumber = userProfile?.linkedHouseNumber ?: 0,
                                        society = society,
                                        monthKey = monthKey,
                                        paymentRequests = paymentRequests,
                                        allUsers = allUsers,
                                        adminRoles = adminRoles,
                                        onUpdateSocietySettings = { name, amt, upi, notice ->
                                            viewModel.updateSocietySettings(name, amt, upi, notice)
                                        },
                                        onSubmitPaymentRequest = viewModel::submitPaymentRequest,
                                        onCancelPaymentRequest = viewModel::cancelPaymentRequest,
                                        onReviewPaymentRequest = viewModel::reviewPaymentRequest,
                                        onToggleCoAdmin = viewModel::toggleCoAdmin,
                                        onNotify = viewModel::notify,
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

@Composable
private fun TabIcon(tab: MainTab, pendingRequestCount: Int) {
    when (tab) {
        MainTab.MONTHLY -> Icon(Icons.AutoMirrored.Rounded.Assignment, contentDescription = "ફાળો")
        MainTab.HOUSES -> Icon(Icons.Rounded.Home, contentDescription = "૩૦ મકાન")
        MainTab.EXPENSES -> Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = "ખર્ચ")
        MainTab.SETTINGS -> {
            if (pendingRequestCount > 0) {
                BadgedBox(badge = { Badge { Text(pendingRequestCount.toString()) } }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "સેટિંગ્સ")
                }
            } else {
                Icon(Icons.Rounded.Settings, contentDescription = "સેટિંગ્સ")
            }
        }
    }
}

private fun tabLabel(
    tab: MainTab,
    effectiveAdminView: Boolean,
    pendingRequestCount: Int,
    compact: Boolean,
): String = when (tab) {
    MainTab.MONTHLY -> if (compact) "ફાળો" else "મહિનાનો ફાળો"
    MainTab.HOUSES -> "૩૦ મકાન"
    MainTab.EXPENSES -> if (compact) "ખર્ચ" else "ખર્ચ અને હિસાબ"
    MainTab.SETTINGS -> if (effectiveAdminView) {
        if (compact) "સેટિંગ્સ" else "વિનંતી અને સેટિંગ્સ"
    } else {
        if (compact) "વિનંતી" else "ફાળો મોકલો"
    }
}
