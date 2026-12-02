package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.OperationType
import com.example.data.model.AdminRole
import com.example.data.model.Contribution
import com.example.data.model.Expense
import com.example.data.model.ExtraContribution
import com.example.data.model.House
import com.example.data.model.HouseContact
import com.example.data.model.MonthlyLedger
import com.example.data.model.PaymentRequest
import com.example.data.model.PRESET_EXTRA_TITLES
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.UserProfile
import com.example.data.model.clampStr
import com.example.data.model.formatHouseCode
import com.example.data.model.formatINR
import com.example.data.model.formatMonthLabel
import com.example.data.model.getCurrentMonthKey
import com.example.data.model.parseMultiMonthNoteTag
import com.example.data.model.shiftMonthKey
import com.example.data.preferences.LocalPrefsStore
import com.example.data.repository.SocietyRepository
import com.example.utils.ReportExporter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class MainTab {
    MONTHLY,
    HOUSES,
    EXPENSES,
    SETTINGS,
}

@OptIn(ExperimentalCoroutinesApi::class)
class SocietyViewModel(
    val uid: String,
    val userDisplayName: String,
    val isRealAdmin: Boolean,
    private val repository: SocietyRepository,
    private val prefsStore: LocalPrefsStore,
) : ViewModel() {

    private val _activeTab = MutableStateFlow(MainTab.MONTHLY)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _monthKey = MutableStateFlow(getCurrentMonthKey())
    val monthKey: StateFlow<String> = _monthKey.asStateFlow()

    private val _previewAsUser = MutableStateFlow(false)
    val previewAsUser: StateFlow<Boolean> = _previewAsUser.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _priorLedgersMap = MutableStateFlow<Map<String, MonthlyLedger>>(emptyMap())
    val priorLedgersMap: StateFlow<Map<String, MonthlyLedger>> = _priorLedgersMap.asStateFlow()

    private val _sixMonthLedgersMap = MutableStateFlow<Map<String, MonthlyLedger>>(emptyMap())
    val sixMonthLedgersMap: StateFlow<Map<String, MonthlyLedger>> = _sixMonthLedgersMap.asStateFlow()

    private val _isLoadingSixMonth = MutableStateFlow(false)
    val isLoadingSixMonth: StateFlow<Boolean> = _isLoadingSixMonth.asStateFlow()

    private val _exportingAnnual = MutableStateFlow(false)
    val exportingAnnual: StateFlow<Boolean> = _exportingAnnual.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private fun <T> Flow<T>.guardStream(op: OperationType, path: String, fallback: T): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            if (repository.auth.currentUser?.uid == uid) {
                val msg = FirestoreErrorHandler.logAndFormat(rootError, op, path, repository.auth)
                _streamError.value = msg
            }
            emit(fallback)
        }

    val societyState: StateFlow<Pair<Boolean, Society?>> = repository.observeSociety()
        .guardStream(OperationType.GET, "societies/main", true to null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false to null)

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(uid)
        .guardStream(OperationType.GET, "users/$uid", null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val monthlyLedger: StateFlow<MonthlyLedger?> = _monthKey
        .flatMapLatest { mk ->
            repository.observeMonthlyLedger(mk)
                .guardStream(OperationType.GET, "monthlyLedgers/$mk", null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val expenses: StateFlow<List<Expense>> = repository.observeExpenses()
        .guardStream(OperationType.LIST, "expenses", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val extraContributions: StateFlow<List<ExtraContribution>> = repository.observeExtraContributions()
        .guardStream(OperationType.LIST, "extraContributions", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val houses: StateFlow<List<House>> = (if (isRealAdmin) {
        repository.observeHouses().guardStream(OperationType.LIST, "houses", emptyList())
    } else {
        flowOf(emptyList())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val houseContacts: StateFlow<Map<String, HouseContact>> = (if (isRealAdmin) {
        repository.observeHouseContacts().guardStream(OperationType.LIST, "houseContacts", emptyMap())
    } else {
        flowOf(emptyMap())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val monthContributions: StateFlow<Map<String, Contribution>> = (if (isRealAdmin) {
        _monthKey.flatMapLatest { mk ->
            repository.observeMonthContributions(mk)
                .guardStream(OperationType.LIST, "contributions/$mk", emptyMap())
        }
    } else {
        flowOf(emptyMap())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val myContributions: StateFlow<List<Contribution>> = (if (!isRealAdmin) {
        repository.observeMyContributions(uid)
            .guardStream(OperationType.LIST, "contributions/my", emptyList())
    } else {
        flowOf(emptyList())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val paymentRequests: StateFlow<List<PaymentRequest>> = (if (isRealAdmin) {
        repository.observeAllPaymentRequests()
            .guardStream(OperationType.LIST, "paymentRequests", emptyList())
    } else {
        repository.observeMyPaymentRequests(uid)
            .guardStream(OperationType.LIST, "paymentRequests/my", emptyList())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allUsers: StateFlow<List<UserProfile>> = (if (isRealAdmin) {
        repository.observeAllUsers().guardStream(OperationType.LIST, "users", emptyList())
    } else {
        flowOf(emptyList())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminRoles: StateFlow<Map<String, AdminRole>> = (if (isRealAdmin) {
        repository.observeAdminRoles().guardStream(OperationType.LIST, "admins", emptyMap())
    } else {
        flowOf(emptyMap())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val customExtraTitles: StateFlow<List<String>> = prefsStore.customExtraTitlesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        combine(_monthKey, monthlyLedger) { mk, _ -> mk }
            .onEach { mk ->
                val prev12Keys = (1..12).map { shiftMonthKey(mk, -it) }
                _priorLedgersMap.value = repository.fetchLedgersForMonths(prev12Keys)
            }
            .launchIn(viewModelScope)

        _monthKey
            .onEach { mk ->
                _isLoadingSixMonth.value = true
                val past5 = (-5..-1).map { shiftMonthKey(mk, it) }
                _sixMonthLedgersMap.value = repository.fetchLedgersForMonths(past5)
                _isLoadingSixMonth.value = false
            }
            .launchIn(viewModelScope)
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
    }

    fun changeMonth(newMonthKey: String) {
        _monthKey.value = newMonthKey
    }

    fun setPreviewAsUser(preview: Boolean) {
        _previewAsUser.value = preview
    }

    fun notify(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissStreamError() {
        _streamError.value = null
    }

    fun availableExtraTitles(): List<String> {
        val seen = linkedSetOf<String>()
        PRESET_EXTRA_TITLES.forEach { if (it.trim().length >= 2) seen.add(it.trim()) }
        customExtraTitles.value.forEach { if (it.trim().length >= 2) seen.add(it.trim()) }
        extraContributions.value.forEach { if (it.title.trim().length >= 2) seen.add(it.title.trim()) }
        return seen.toList()
    }

    fun addDynamicExtraTitle(rawTitle: String, onAdded: (String) -> Unit) {
        val clean = clampStr(rawTitle, SchemaLimits.EXPENSE_TITLE_MAX)
        if (clean.length < 2) {
            notify("કૃપા કરીને ઓછામાં ઓછા ૨ અક્ષરનું નામ લખો (દા.ત. નવરાત્રી ઉત્સવ).")
            return
        }
        viewModelScope.launch {
            prefsStore.addCustomExtraTitle(clean)
            onAdded(clean)
            notify("\"$clean\" વિગત ઉમેરાઈ ગઈ.")
        }
    }

    suspend fun initializeSociety(
        societyName: String,
        defaultMonthlyAmount: Long,
        upiId: String,
    ): Result<Unit> {
        val res = repository.initializeSocietyAnd30Houses(uid, societyName, defaultMonthlyAmount, upiId)
        res.onSuccess {
            notify("૩૦ મકાનોનો ડેટાબેઝ સફળતાપૂર્વક બની ગયો!")
        }.onFailure { err ->
            notify(err.localizedMessage ?: "સેટઅપ કરવામાં ભૂલ આવી.")
        }
        return res
    }

    suspend fun updateSocietySettings(
        name: String,
        defaultMonthlyAmount: Long,
        upiId: String,
        adminNotice: String,
        successMessage: String = "સોસાયટી સેટિંગ્સ અપડેટ થઈ ગયા.",
    ): Result<Unit> {
        val res = repository.updateSocietySettings(uid, name, defaultMonthlyAmount, upiId, adminNotice)
        res.onSuccess { notify(successMessage) }
            .onFailure { notify(it.localizedMessage ?: "સેટિંગ્સ સેવ કરવામાં ભૂલ આવી.") }
        return res
    }

    suspend fun saveHouseAndContact(
        house: House,
        residentName: String,
        monthlyAmount: Long,
        memberUid: String,
        isActive: Boolean,
        phone: String,
        notes: String,
    ): Result<Unit> {
        val res = repository.saveHouseAndContact(
            adminUid = uid,
            house = house,
            residentName = residentName,
            monthlyAmount = monthlyAmount,
            memberUid = memberUid,
            isActive = isActive,
            phone = phone,
            notes = notes,
            activeMonthKey = _monthKey.value,
            allHouses = houses.value,
            currentMonthContribs = monthContributions.value,
        )
        res.onSuccess { notify("${house.houseCode} ની વિગતો અપડેટ થઈ ગઈ.") }
            .onFailure { notify(it.localizedMessage ?: "મકાન અપડેટ કરવામાં ભૂલ આવી.") }
        return res
    }

    suspend fun recordPayment(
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
    ): Result<Unit> {
        val safeCount = if (status == "pending") 1 else monthCount.coerceIn(1, 12)
        val res = if (safeCount > 1) {
            repository.recordMultiMonthContributionsAndSyncLedgers(
                adminUid = uid,
                startMonthKey = startMonthKey,
                monthCount = safeCount,
                house = house,
                perMonthPaidAmount = paidAmount,
                perMonthExpectedAmount = expectedAmount,
                paymentMode = paymentMode,
                paidDate = paidDate,
                note = note,
                receiptNo = receiptNo,
                allHouses = houses.value,
                currentMonthKey = _monthKey.value,
                currentMonthContribs = monthContributions.value,
                extraAmount = extraAmount,
                extraEntryType = extraEntryType,
                extraTitle = extraTitle,
            )
        } else {
            repository.recordContributionAndSyncLedger(
                adminUid = uid,
                monthKey = _monthKey.value,
                house = house,
                paidAmount = paidAmount,
                expectedAmount = expectedAmount,
                status = status,
                paymentMode = if (status == "pending") "none" else paymentMode,
                paidDate = if (status == "pending") "" else paidDate,
                note = note,
                receiptNo = receiptNo,
                allHouses = houses.value,
                currentMonthContribs = monthContributions.value,
                extraAmount = extraAmount,
                extraEntryType = extraEntryType,
                extraTitle = extraTitle,
            )
        }

        res.onSuccess {
            when {
                safeCount > 1 -> notify(
                    "${house.houseCode} નો $safeCount મહિનાનો ફાળો (${formatINR(paidAmount * safeCount)}) સેવ થયો."
                )
                status == "pending" -> notify("${house.houseCode} બાકી તરીકે સેવ થયું.")
                extraAmount > 0L -> notify(
                    "${house.houseCode} નો ફાળો અને વધારાની રકમ (${formatINR(extraAmount)}) સેવ થઈ."
                )
                else -> notify("${house.houseCode} નો ફાળો અને રસીદ ($receiptNo) સેવ થઈ.")
            }
        }.onFailure { notify(it.localizedMessage ?: "ફાળો સેવ કરવામાં ભૂલ આવી.") }

        return res
    }

    suspend fun addExtraContribution(
        houseNumber: Int,
        contributorName: String,
        entryType: String,
        title: String,
        amount: Long,
        paymentMode: String,
        receiptNo: String,
        entryDate: String,
        note: String,
    ): Result<Unit> {
        val res = repository.addExtraContribution(
            adminUid = uid,
            monthKey = _monthKey.value,
            houseNumber = houseNumber,
            contributorName = contributorName,
            entryType = entryType,
            title = title,
            amount = amount,
            paymentMode = paymentMode,
            receiptNo = receiptNo,
            entryDate = entryDate,
            note = note,
        )
        res.onSuccess {
            val label = if (entryType == "extra_falo") "વધારાનો ફાળો" else "બીજી / અન્ય રકમ"
            notify("$label (${formatINR(amount)}) ઉમેરાઈ ગયો.")
        }.onFailure { notify(it.localizedMessage ?: "વધારાની રકમ ઉમેરવામાં ભૂલ આવી.") }
        return res
    }

    fun deleteExtraContribution(entryId: String) {
        viewModelScope.launch {
            repository.deleteExtraContribution(entryId)
                .onSuccess { notify("વધારાની રકમની એન્ટ્રી દૂર થઈ.") }
                .onFailure { notify(it.localizedMessage ?: "એન્ટ્રી દૂર કરવામાં ભૂલ આવી.") }
        }
    }

    suspend fun submitPaymentRequest(
        houseNumber: Int,
        amount: Long,
        paymentMode: String,
        referenceNo: String,
        note: String,
        monthCount: Int,
    ): Result<Unit> {
        val currentName = userProfile.value?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        val res = repository.submitPaymentRequest(
            requesterUid = uid,
            requesterName = currentName,
            houseNumber = houseNumber,
            monthKey = _monthKey.value,
            amount = amount,
            paymentMode = paymentMode,
            referenceNo = referenceNo,
            note = note,
        )
        res.onSuccess {
            notify(
                if (monthCount > 1) {
                    "$monthCount મહિનાના ફાળાની વિનંતી એડમિનને મોકલાઈ ગઈ છે."
                } else {
                    "તમારી ફાળાની વિનંતી એડમિનને મોકલાઈ ગઈ છે."
                }
            )
        }.onFailure { notify(it.localizedMessage ?: "વિનંતી મોકલવામાં ભૂલ આવી.") }
        return res
    }

    fun cancelPaymentRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelPaymentRequest(requestId)
                .onSuccess { notify("વિનંતી રદ કરવામાં આવી.") }
                .onFailure { notify(it.localizedMessage ?: "વિનંતી રદ કરવામાં ભૂલ આવી.") }
        }
    }

    suspend fun reviewPaymentRequest(request: PaymentRequest, decision: String): Result<Unit> {
        val (monthCount, _) = parseMultiMonthNoteTag(request.note)
        val res = repository.reviewPaymentRequest(
            adminUid = uid,
            request = request,
            decision = decision,
            reviewNote = if (decision == "approved") "એડમિન દ્વારા મંજૂર" else "વિગત મેળ ખાતી ન હોવાથી નામંજૂર",
            allHouses = houses.value,
            monthContribs = monthContributions.value,
        )
        res.onSuccess {
            notify(
                if (decision == "approved") {
                    "${formatHouseCode(request.houseNumber)} નો ${if (monthCount > 1) "$monthCount મહિનાનો " else ""}ફાળો મંજૂર કરી જમા નોંધાયો."
                } else {
                    "વિનંતી નામંજૂર કરવામાં આવી."
                }
            )
        }.onFailure { notify(it.localizedMessage ?: "વિનંતીની સમીક્ષા કરવામાં ભૂલ આવી.") }
        return res
    }

    suspend fun addExpense(
        title: String,
        category: String,
        amount: Long,
        expenseDate: String,
        note: String,
    ): Result<Unit> {
        val res = repository.addExpense(
            adminUid = uid,
            monthKey = _monthKey.value,
            title = title,
            category = category,
            amount = amount,
            expenseDate = expenseDate,
            note = note,
        )
        res.onSuccess { notify("ખર્ચની એન્ટ્રી ઉમેરાઈ ગઈ.") }
            .onFailure { notify(it.localizedMessage ?: "ખર્ચ ઉમેરવામાં ભૂલ આવી.") }
        return res
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpense(expenseId)
                .onSuccess { notify("ખર્ચની એન્ટ્રી દૂર થઈ.") }
                .onFailure { notify(it.localizedMessage ?: "ખર્ચ દૂર કરવામાં ભૂલ આવી.") }
        }
    }

    suspend fun updateMyLinkedHouse(houseNumber: Int): Result<Unit> {
        val name = userProfile.value?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        val res = repository.updateUserLinkedHouse(uid, name, houseNumber)
        res.onSuccess {
            notify(
                if (houseNumber > 0) {
                    "તમારી પ્રોફાઇલ સાથે ${formatHouseCode(houseNumber)} પસંદ થયું."
                } else {
                    "મકાન પસંદગી દૂર થઈ."
                }
            )
        }.onFailure { notify(it.localizedMessage ?: "મકાન સેવ કરવામાં ભૂલ આવી.") }
        return res
    }

    fun toggleCoAdmin(target: UserProfile, makeAdmin: Boolean) {
        viewModelScope.launch {
            repository.toggleAdminRole(uid, target.uid, target.displayName, makeAdmin)
                .onSuccess {
                    notify(
                        if (makeAdmin) "${target.displayName} ને સહ-એડમિન બનાવાયા."
                        else "${target.displayName} નો સહ-એડમિન અધિકાર દૂર કરાયો."
                    )
                }
                .onFailure { notify(it.localizedMessage ?: "એડમિન અધિકાર બદલવામાં ભૂલ આવી.") }
        }
    }

    suspend fun saveHousePhoneQuick(houseId: String, houseNum: Int, phone: String): Result<Unit> {
        val existingNotes = houseContacts.value[houseId]?.notes.orEmpty()
        val res = repository.updateHousePhoneQuick(houseId, phone, existingNotes)
        res.onSuccess { notify("${formatHouseCode(houseNum)} નો મોબાઇલ નંબર સેવ થયો.") }
            .onFailure { notify(it.localizedMessage ?: "મોબાઇલ નંબર સેવ કરવામાં ભૂલ આવી.") }
        return res
    }

    fun exportMonthlyExcel(context: Context) {
        val soc = societyState.value.second ?: return
        val mk = _monthKey.value
        runCatching {
            ReportExporter.exportMonthlyExcel(
                context = context,
                society = soc,
                monthKey = mk,
                houses = houses.value,
                contributionsByHouseId = monthContributions.value,
                monthlyLedger = monthlyLedger.value,
                expenses = expenses.value,
                extraContributions = extraContributions.value,
            )
            notify("${formatMonthLabel(mk)} ની Excel ફાઇલ તૈયાર છે.")
        }.onFailure {
            notify("Excel ફાઇલ બનાવવામાં મુશ્કેલી આવી.")
        }
    }

    fun exportMonthlyCsv(context: Context) {
        val soc = societyState.value.second ?: return
        val mk = _monthKey.value
        runCatching {
            ReportExporter.exportMonthlyCsv(
                context = context,
                society = soc,
                monthKey = mk,
                houses = houses.value,
                contributionsByHouseId = monthContributions.value,
                monthlyLedger = monthlyLedger.value,
                expenses = expenses.value,
                extraContributions = extraContributions.value,
            )
            notify("માસિક હિસાબની CSV ફાઇલ તૈયાર છે.")
        }.onFailure {
            notify("CSV ફાઇલ બનાવવામાં મુશ્કેલી આવી.")
        }
    }

    fun exportAnnualExcel(context: Context, year: Int) {
        val soc = societyState.value.second ?: return
        if (_exportingAnnual.value) return
        viewModelScope.launch {
            _exportingAnnual.value = true
            try {
                val res = repository.fetchAnnualDataForExport(year, isRealAdmin)
                res.onSuccess { (ledgersByMonth, contribsByMonthAndHouse) ->
                    ReportExporter.exportAnnualExcel(
                        context = context,
                        society = soc,
                        year = year,
                        houses = houses.value,
                        ledgersByMonth = ledgersByMonth,
                        contributionsByMonthAndHouse = contribsByMonthAndHouse,
                        expenses = expenses.value,
                        extraContributions = extraContributions.value,
                    )
                    notify("વર્ષ $year ની વાર્ષિક Excel ફાઇલ તૈયાર છે.")
                }.onFailure {
                    notify("વાર્ષિક Excel તૈયાર કરવામાં ભૂલ આવી.")
                }
            } finally {
                _exportingAnnual.value = false
            }
        }
    }
}
