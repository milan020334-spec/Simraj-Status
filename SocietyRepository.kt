package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.OperationType
import com.example.data.model.AdminRole
import com.example.data.model.BOOTSTRAP_ADMIN_EMAILS
import com.example.data.model.Contribution
import com.example.data.model.Expense
import com.example.data.model.ExtraContribution
import com.example.data.model.House
import com.example.data.model.HouseContact
import com.example.data.model.HouseLedgerSummary
import com.example.data.model.MonthlyLedger
import com.example.data.model.PaymentRequest
import com.example.data.model.SchemaLimits
import com.example.data.model.Society
import com.example.data.model.UserProfile
import com.example.data.model.clampStr
import com.example.data.model.formatHouseCode
import com.example.data.model.formatHouseId
import com.example.data.model.formatMonthLabel
import com.example.data.model.getCurrentMonthKey
import com.example.data.model.getTodayIsoDate
import com.example.data.model.parseMultiMonthNoteTag
import com.example.data.model.shiftMonthKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToLong

class SocietyRepository(
    context: Context,
    val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val databaseId: String = context.getString(R.string.firestore_database_id)
    val db: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun generateShortId(prefix: String): String {
        val rand = (10000..99999).random()
        return "${prefix}_${System.currentTimeMillis()}_$rand"
    }

    // --- Authentication & Profile ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val userPath = "users/${user.uid}"
        return try {
            val userRef = db.collection("users").document(user.uid)
            val snap = userRef.get().await()
            val fallbackName = user.email?.substringBefore("@").orEmpty().ifBlank { "સભ્ય" }
            val safeName = clampStr(user.displayName ?: fallbackName, SchemaLimits.DISPLAY_NAME_MAX)
                .ifBlank { "સભ્ય" }

            val profile = if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to user.uid,
                    "displayName" to safeName,
                    "linkedHouseNumber" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                userRef.set(payload).await()
                UserProfile(
                    uid = user.uid,
                    displayName = safeName,
                    linkedHouseNumber = 0,
                )
            } else {
                snap.toObject(UserProfile::class.java, estimate)
                    ?: UserProfile(uid = user.uid, displayName = safeName, linkedHouseNumber = 0)
            }

            val privateRef = userRef.collection("private").document("contact")
            val privSnap = privateRef.get().await()
            val safeEmail = clampStr(user.email.orEmpty(), 120)
            if (!privSnap.exists()) {
                privateRef.set(
                    mapOf(
                        "uid" to user.uid,
                        "email" to safeEmail,
                        "phone" to "",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val existingEmail = privSnap.getString("email").orEmpty()
                if (existingEmail != safeEmail) {
                    privateRef.update(
                        mapOf(
                            "email" to safeEmail,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, userPath, auth)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(user: FirebaseUser): Boolean {
        val email = user.email?.lowercase().orEmpty()
        if (email in BOOTSTRAP_ADMIN_EMAILS && user.isEmailVerified) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.GET, "admins/${user.uid}", auth)
            false
        }
    }

    // --- Real-time Observers ---

    fun observeSociety(): Flow<Pair<Boolean, Society?>> =
        db.collection("societies").document("main")
            .snapshots()
            .map { snap ->
                true to if (snap.exists()) snap.toObject(Society::class.java, estimate) else null
            }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(UserProfile::class.java, estimate) else null
            }

    fun observeMonthlyLedger(monthKey: String): Flow<MonthlyLedger?> =
        db.collection("monthlyLedgers").document(monthKey)
            .snapshots()
            .map { snap ->
                if (snap.exists()) parseMonthlyLedger(snap) else null
            }

    fun observeExpenses(): Flow<List<Expense>> =
        db.collection("expenses")
            .whereEqualTo("visibility", "society")
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(Expense::class.java, estimate) }
                    .sortedByDescending { it.expenseDate }
            }

    fun observeExtraContributions(): Flow<List<ExtraContribution>> =
        db.collection("extraContributions")
            .whereEqualTo("visibility", "society")
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(ExtraContribution::class.java, estimate) }
                    .sortedByDescending { it.entryDate }
            }

    fun observeHouses(): Flow<List<House>> =
        db.collection("houses")
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(House::class.java, estimate) }
                    .sortedBy { it.houseNumber }
            }

    fun observeMonthContributions(monthKey: String): Flow<Map<String, Contribution>> =
        db.collection("contributions")
            .whereEqualTo("monthKey", monthKey)
            .snapshots()
            .map { snap ->
                val map = mutableMapOf<String, Contribution>()
                for (doc in snap.documents) {
                    val c = doc.toObject(Contribution::class.java, estimate) ?: continue
                    map[c.houseId] = c
                }
                map
            }

    fun observeMyContributions(uid: String): Flow<List<Contribution>> =
        db.collection("contributions")
            .whereEqualTo("memberUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(Contribution::class.java, estimate) }
                    .sortedByDescending { it.monthKey }
            }

    fun observeAllPaymentRequests(): Flow<List<PaymentRequest>> =
        db.collection("paymentRequests")
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(PaymentRequest::class.java, estimate) }
                    .sortedBy { if (it.status == "pending") 0 else 1 }
            }

    fun observeMyPaymentRequests(uid: String): Flow<List<PaymentRequest>> =
        db.collection("paymentRequests")
            .whereEqualTo("requesterUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(PaymentRequest::class.java, estimate) }
                    .sortedBy { if (it.status == "pending") 0 else 1 }
            }

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(UserProfile::class.java, estimate) }
            }

    fun observeAdminRoles(): Flow<Map<String, AdminRole>> =
        db.collection("admins")
            .snapshots()
            .map { snap ->
                val map = mutableMapOf<String, AdminRole>()
                for (doc in snap.documents) {
                    val r = doc.toObject(AdminRole::class.java, estimate) ?: continue
                    map[doc.id] = r
                }
                map
            }

    fun observeHouseContacts(): Flow<Map<String, HouseContact>> =
        db.collection("houseContacts")
            .snapshots()
            .map { snap ->
                val map = mutableMapOf<String, HouseContact>()
                for (doc in snap.documents) {
                    val c = doc.toObject(HouseContact::class.java, estimate) ?: continue
                    map[doc.id] = c
                }
                map
            }

    @Suppress("UNCHECKED_CAST")
    private fun parseMonthlyLedger(snap: DocumentSnapshot): MonthlyLedger? {
        val raw = snap.data ?: return null
        val rawHousesStatus = raw["housesStatus"] as? Map<String, Any?> ?: emptyMap()
        val parsedStatuses = mutableMapOf<String, HouseLedgerSummary>()
        for ((key, value) in rawHousesStatus) {
            val m = value as? Map<String, Any?> ?: continue
            parsedStatuses[key] = HouseLedgerSummary(
                houseNumber = (m["houseNumber"] as? Number)?.toInt() ?: 0,
                houseCode = m["houseCode"] as? String ?: "",
                residentName = m["residentName"] as? String ?: "",
                status = m["status"] as? String ?: "pending",
                expectedAmount = (m["expectedAmount"] as? Number)?.toLong() ?: 0L,
                paidAmount = (m["paidAmount"] as? Number)?.toLong() ?: 0L,
                paymentMode = m["paymentMode"] as? String ?: "none",
                paidDate = m["paidDate"] as? String ?: "",
                receiptNo = m["receiptNo"] as? String ?: "",
            )
        }
        return MonthlyLedger(
            monthKey = raw["monthKey"] as? String ?: snap.id,
            totalExpected = (raw["totalExpected"] as? Number)?.toLong() ?: 0L,
            totalCollected = (raw["totalCollected"] as? Number)?.toLong() ?: 0L,
            paidCount = (raw["paidCount"] as? Number)?.toInt() ?: 0,
            pendingCount = (raw["pendingCount"] as? Number)?.toInt() ?: 0,
            housesStatus = parsedStatuses,
            updatedBy = raw["updatedBy"] as? String ?: "",
            updatedAt = snap.getTimestamp("updatedAt", estimate),
        )
    }

    // --- Ledger Builder ---

    private fun buildMonthlyLedgerMap(
        monthKey: String,
        houses: List<House>,
        contributionsByHouseId: Map<String, Contribution>,
        adminUid: String,
    ): Map<String, Any> {
        val housesStatus = mutableMapOf<String, Map<String, Any>>()
        var totalExpected = 0L
        var totalCollected = 0L
        var paidCount = 0
        var pendingCount = 0

        for (i in 1..30) {
            val houseId = formatHouseId(i)
            val house = houses.find { it.houseId == houseId }
            val contrib = contributionsByHouseId[houseId]

            val expectedAmount = contrib?.expectedAmount ?: house?.monthlyAmount ?: 500L
            val paidAmount = contrib?.paidAmount ?: 0L
            val status = contrib?.status ?: "pending"
            val paymentMode = contrib?.paymentMode ?: "none"
            val paidDate = contrib?.paidDate ?: ""
            val receiptNo = contrib?.receiptNo ?: ""
            val residentName = house?.residentName ?: formatHouseCode(i)
            val houseCode = house?.houseCode ?: formatHouseCode(i)

            if (house?.isActive != false) {
                totalExpected += expectedAmount
                totalCollected += paidAmount
                if (status == "paid") paidCount += 1 else pendingCount += 1
            }

            housesStatus[houseId] = mapOf(
                "houseNumber" to i,
                "houseCode" to houseCode,
                "residentName" to residentName,
                "status" to status,
                "expectedAmount" to expectedAmount,
                "paidAmount" to paidAmount,
                "paymentMode" to paymentMode,
                "paidDate" to paidDate,
                "receiptNo" to receiptNo,
            )
        }

        return mapOf(
            "monthKey" to monthKey,
            "totalExpected" to totalExpected,
            "totalCollected" to totalCollected,
            "paidCount" to paidCount,
            "pendingCount" to pendingCount,
            "housesStatus" to housesStatus,
            "updatedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    // --- Mutations (Result-wrapped) ---

    suspend fun initializeSocietyAnd30Houses(
        adminUid: String,
        societyName: String,
        defaultMonthlyAmount: Long,
        upiId: String,
    ): Result<Unit> {
        val safeName = clampStr(
            societyName.ifBlank { "શાંતિનિકેતન સોસાયટી (૩૦ મકાન)" },
            SchemaLimits.SOCIETY_NAME_MAX
        ).ifBlank { "શાંતિનિકેતન સોસાયટી (૩૦ મકાન)" }
        val safeAmount = defaultMonthlyAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
        val safeUpi = clampStr(upiId, SchemaLimits.UPI_ID_MAX)

        return try {
            val batch = db.batch()
            val societyRef = db.collection("societies").document("main")
            batch.set(
                societyRef,
                mapOf(
                    "name" to safeName,
                    "defaultMonthlyAmount" to safeAmount,
                    "totalHouses" to 30,
                    "upiId" to safeUpi,
                    "adminNotice" to "દરેક સભ્યને વિનંતી છે કે દર મહિનાની 10 તારીખ સુધીમાં માસિક ફાળો જમા કરાવવો.",
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val houses = mutableListOf<House>()
            for (i in 1..30) {
                val houseId = formatHouseId(i)
                val houseCode = formatHouseCode(i)
                val house = House(
                    houseId = houseId,
                    houseNumber = i,
                    houseCode = houseCode,
                    residentName = "$houseCode પરિવાર",
                    monthlyAmount = safeAmount,
                    memberUid = "",
                    isActive = true,
                )
                houses.add(house)
                batch.set(
                    db.collection("houses").document(houseId),
                    mapOf(
                        "houseId" to house.houseId,
                        "houseNumber" to house.houseNumber,
                        "houseCode" to house.houseCode,
                        "residentName" to house.residentName,
                        "monthlyAmount" to house.monthlyAmount,
                        "memberUid" to house.memberUid,
                        "isActive" to house.isActive,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val currentMonth = getCurrentMonthKey()
            val ledgerPayload = buildMonthlyLedgerMap(currentMonth, houses, emptyMap(), adminUid)
            batch.set(db.collection("monthlyLedgers").document(currentMonth), ledgerPayload)

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, "societies/main", auth)
            Result.failure(e)
        }
    }

    suspend fun updateSocietySettings(
        adminUid: String,
        name: String,
        defaultMonthlyAmount: Long,
        upiId: String,
        adminNotice: String,
    ): Result<Unit> = try {
        db.collection("societies").document("main").update(
            mapOf(
                "name" to (clampStr(name, SchemaLimits.SOCIETY_NAME_MAX).ifBlank { "સોસાયટી" }),
                "defaultMonthlyAmount" to defaultMonthlyAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong()),
                "totalHouses" to 30,
                "upiId" to clampStr(upiId, SchemaLimits.UPI_ID_MAX),
                "adminNotice" to clampStr(adminNotice, SchemaLimits.NOTICE_MAX),
                "updatedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.UPDATE, "societies/main", auth)
        Result.failure(e)
    }

    suspend fun saveHouseAndContact(
        adminUid: String,
        house: House,
        residentName: String,
        monthlyAmount: Long,
        memberUid: String,
        isActive: Boolean,
        phone: String,
        notes: String,
        activeMonthKey: String,
        allHouses: List<House>,
        currentMonthContribs: Map<String, Contribution>,
    ): Result<Unit> {
        val path = "houses/${house.houseId}"
        return try {
            val batch = db.batch()
            val safeResidentName = clampStr(residentName, SchemaLimits.RESIDENT_NAME_MAX)
                .ifBlank { house.houseCode }
            val safeAmount = monthlyAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val safeMemberUid = clampStr(memberUid, 128)

            batch.update(
                db.collection("houses").document(house.houseId),
                mapOf(
                    "residentName" to safeResidentName,
                    "monthlyAmount" to safeAmount,
                    "memberUid" to safeMemberUid,
                    "isActive" to isActive,
                    "houseCode" to house.houseCode,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val contactRef = db.collection("houseContacts").document(house.houseId)
            val contactSnap = contactRef.get().await()
            val safePhone = clampStr(phone, SchemaLimits.PHONE_MAX)
            val safeNotes = clampStr(notes, SchemaLimits.NOTE_MAX)
            if (contactSnap.exists()) {
                batch.update(
                    contactRef,
                    mapOf(
                        "phone" to safePhone,
                        "notes" to safeNotes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            } else {
                batch.set(
                    contactRef,
                    mapOf(
                        "houseId" to house.houseId,
                        "phone" to safePhone,
                        "notes" to safeNotes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val existingContrib = currentMonthContribs[house.houseId]
            if (existingContrib != null) {
                batch.update(
                    db.collection("contributions").document(existingContrib.contributionId),
                    mapOf(
                        "residentName" to safeResidentName,
                        "memberUid" to safeMemberUid,
                        "recordedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val updatedHouses = allHouses.map { h ->
                if (h.houseId == house.houseId) {
                    h.copy(
                        residentName = safeResidentName,
                        monthlyAmount = safeAmount,
                        memberUid = safeMemberUid,
                        isActive = isActive,
                    )
                } else h
            }

            val ledgerRef = db.collection("monthlyLedgers").document(activeMonthKey)
            val ledgerSnap = ledgerRef.get().await()
            val ledgerPayload = buildMonthlyLedgerMap(activeMonthKey, updatedHouses, currentMonthContribs, adminUid)
            if (ledgerSnap.exists()) {
                batch.update(
                    ledgerRef,
                    ledgerPayload.filterKeys { it != "monthKey" }
                )
            } else {
                batch.set(ledgerRef, ledgerPayload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordContributionAndSyncLedger(
        adminUid: String,
        monthKey: String,
        house: House,
        paidAmount: Long,
        expectedAmount: Long,
        status: String,
        paymentMode: String,
        paidDate: String,
        note: String,
        receiptNo: String,
        allHouses: List<House>,
        currentMonthContribs: Map<String, Contribution>,
        extraAmount: Long = 0L,
        extraEntryType: String = "extra_falo",
        extraTitle: String = "",
    ): Result<Unit> {
        val contributionId = "${monthKey}_${house.houseId}"
        val path = "contributions/$contributionId"
        return try {
            val batch = db.batch()
            val contribRef = db.collection("contributions").document(contributionId)
            val existing = currentMonthContribs[house.houseId]

            val clampedExpected = expectedAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val clampedPaid = if (status == "pending") 0L else paidAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val safeMode = if (status == "pending") "none" else if (paymentMode == "none") "cash" else paymentMode
            val safeReceipt = if (status == "pending") {
                ""
            } else {
                clampStr(
                    receiptNo.ifBlank { "RCP-${monthKey.replace("-", "")}-${house.houseNumber.toString().padStart(2, '0')}" },
                    SchemaLimits.RECEIPT_NO_MAX
                )
            }
            val safeDate = if (status == "pending") "" else clampStr(paidDate.ifBlank { getTodayIsoDate() }, 20)
            val safeNote = clampStr(note, SchemaLimits.NOTE_MAX)

            val nextContrib = Contribution(
                contributionId = contributionId,
                monthKey = monthKey,
                houseId = house.houseId,
                houseNumber = house.houseNumber,
                residentName = house.residentName,
                memberUid = house.memberUid,
                expectedAmount = clampedExpected,
                paidAmount = clampedPaid,
                status = status,
                paymentMode = safeMode,
                receiptNo = safeReceipt,
                note = safeNote,
                paidDate = safeDate,
                recordedBy = adminUid,
            )

            if (existing != null) {
                batch.update(
                    contribRef,
                    mapOf(
                        "residentName" to nextContrib.residentName,
                        "memberUid" to nextContrib.memberUid,
                        "expectedAmount" to nextContrib.expectedAmount,
                        "paidAmount" to nextContrib.paidAmount,
                        "status" to nextContrib.status,
                        "paymentMode" to nextContrib.paymentMode,
                        "receiptNo" to nextContrib.receiptNo,
                        "note" to nextContrib.note,
                        "paidDate" to nextContrib.paidDate,
                        "recordedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            } else {
                batch.set(
                    contribRef,
                    mapOf(
                        "contributionId" to nextContrib.contributionId,
                        "monthKey" to nextContrib.monthKey,
                        "houseId" to nextContrib.houseId,
                        "houseNumber" to nextContrib.houseNumber,
                        "residentName" to nextContrib.residentName,
                        "memberUid" to nextContrib.memberUid,
                        "expectedAmount" to nextContrib.expectedAmount,
                        "paidAmount" to nextContrib.paidAmount,
                        "status" to nextContrib.status,
                        "paymentMode" to nextContrib.paymentMode,
                        "receiptNo" to nextContrib.receiptNo,
                        "note" to nextContrib.note,
                        "paidDate" to nextContrib.paidDate,
                        "recordedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val updatedContribs = currentMonthContribs.toMutableMap().apply {
                put(house.houseId, nextContrib)
            }
            val ledgerRef = db.collection("monthlyLedgers").document(monthKey)
            val ledgerSnap = ledgerRef.get().await()
            val ledgerPayload = buildMonthlyLedgerMap(monthKey, allHouses, updatedContribs, adminUid)
            if (ledgerSnap.exists()) {
                batch.update(ledgerRef, ledgerPayload.filterKeys { it != "monthKey" })
            } else {
                batch.set(ledgerRef, ledgerPayload)
            }

            if (status != "pending" && extraAmount > 0L) {
                val extraId = generateShortId("ext")
                val extraMode = if (safeMode == "none") "cash" else safeMode
                val exReceipt = clampStr(
                    if (safeReceipt.isNotEmpty()) "$safeReceipt-EX"
                    else "EX-${monthKey.replace("-", "")}-${house.houseNumber.toString().padStart(2, '0')}",
                    SchemaLimits.RECEIPT_NO_MAX
                )
                batch.set(
                    db.collection("extraContributions").document(extraId),
                    mapOf(
                        "entryId" to extraId,
                        "monthKey" to monthKey,
                        "houseNumber" to house.houseNumber,
                        "contributorName" to (clampStr(house.residentName, SchemaLimits.RESIDENT_NAME_MAX).ifBlank { house.houseCode }),
                        "entryType" to extraEntryType,
                        "title" to (clampStr(extraTitle, SchemaLimits.EXPENSE_TITLE_MAX).ifBlank { "વધારાનો ફાળો" }),
                        "amount" to extraAmount.coerceIn(1L, SchemaLimits.EXPENSE_AMOUNT_MAX.toLong()),
                        "paymentMode" to extraMode,
                        "receiptNo" to exReceipt,
                        "entryDate" to clampStr(paidDate.ifBlank { getTodayIsoDate() }, 20),
                        "note" to safeNote,
                        "visibility" to "society",
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordMultiMonthContributionsAndSyncLedgers(
        adminUid: String,
        startMonthKey: String,
        monthCount: Int,
        house: House,
        perMonthPaidAmount: Long,
        perMonthExpectedAmount: Long,
        paymentMode: String,
        paidDate: String,
        note: String,
        receiptNo: String,
        allHouses: List<House>,
        currentMonthKey: String,
        currentMonthContribs: Map<String, Contribution>,
        extraAmount: Long = 0L,
        extraEntryType: String = "extra_falo",
        extraTitle: String = "",
    ): Result<Unit> {
        val safeCount = monthCount.coerceIn(1, 12)
        if (safeCount == 1) {
            val exp = perMonthExpectedAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val paid = perMonthPaidAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val st = when {
                paid <= 0L -> "pending"
                paid < exp -> "partial"
                else -> "paid"
            }
            return recordContributionAndSyncLedger(
                adminUid = adminUid,
                monthKey = startMonthKey,
                house = house,
                paidAmount = paid,
                expectedAmount = exp,
                status = st,
                paymentMode = paymentMode,
                paidDate = paidDate,
                note = note,
                receiptNo = receiptNo,
                allHouses = allHouses,
                currentMonthContribs = if (startMonthKey == currentMonthKey) currentMonthContribs else emptyMap(),
                extraAmount = extraAmount,
                extraEntryType = extraEntryType,
                extraTitle = extraTitle,
            )
        }

        val targetMonths = (0 until safeCount).map { shiftMonthKey(startMonthKey, it) }
        val endMonthKey = targetMonths.last()
        val path = "contributions/multi_${startMonthKey}_${safeCount}m_${house.houseId}"

        return try {
            val snapshots = coroutineScope {
                targetMonths.map { mk ->
                    async {
                        val ledgerSnap = db.collection("monthlyLedgers").document(mk).get().await()
                        val contribsMap = if (mk == currentMonthKey && currentMonthContribs.isNotEmpty()) {
                            currentMonthContribs.toMutableMap()
                        } else {
                            val snap = db.collection("contributions")
                                .whereEqualTo("monthKey", mk)
                                .get()
                                .await()
                            val map = mutableMapOf<String, Contribution>()
                            for (d in snap.documents) {
                                val c = d.toObject(Contribution::class.java, estimate) ?: continue
                                map[c.houseId] = c
                            }
                            map
                        }
                        Triple(mk, ledgerSnap.exists(), contribsMap)
                    }
                }.awaitAll()
            }

            val batch = db.batch()
            val clampedExpected = perMonthExpectedAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val clampedPaid = perMonthPaidAmount.coerceIn(0L, SchemaLimits.AMOUNT_MAX.toLong())
            val computedStatus = when {
                clampedPaid <= 0L -> "pending"
                clampedPaid < clampedExpected -> "partial"
                else -> "paid"
            }
            val safeMode = if (computedStatus == "pending") "none" else if (paymentMode == "none") "cash" else paymentMode
            val safeDate = if (computedStatus == "pending") "" else clampStr(paidDate.ifBlank { getTodayIsoDate() }, 20)
            val baseReceipt = clampStr(
                receiptNo.ifBlank { "RCP-${startMonthKey.replace("-", "")}-${house.houseNumber.toString().padStart(2, '0')}" },
                24
            )
            val rangeTag = "$safeCount મહિના (${formatMonthLabel(startMonthKey)} થી ${formatMonthLabel(endMonthKey)})"
            val safeNote = clampStr(
                if (note.trim().isNotEmpty()) "$rangeTag · ${note.trim()}" else rangeTag,
                SchemaLimits.NOTE_MAX
            )

            snapshots.forEachIndexed { idx, (mk, ledgerExists, contribsMap) ->
                val contributionId = "${mk}_${house.houseId}"
                val contribRef = db.collection("contributions").document(contributionId)
                val existing = contribsMap[house.houseId]
                val monthReceipt = if (computedStatus == "pending") {
                    ""
                } else {
                    clampStr("$baseReceipt-${idx + 1}/$safeCount", SchemaLimits.RECEIPT_NO_MAX)
                }

                val nextContrib = Contribution(
                    contributionId = contributionId,
                    monthKey = mk,
                    houseId = house.houseId,
                    houseNumber = house.houseNumber,
                    residentName = house.residentName,
                    memberUid = house.memberUid,
                    expectedAmount = clampedExpected,
                    paidAmount = clampedPaid,
                    status = computedStatus,
                    paymentMode = safeMode,
                    receiptNo = monthReceipt,
                    note = safeNote,
                    paidDate = safeDate,
                    recordedBy = adminUid,
                )

                if (existing != null) {
                    batch.update(
                        contribRef,
                        mapOf(
                            "residentName" to nextContrib.residentName,
                            "memberUid" to nextContrib.memberUid,
                            "expectedAmount" to nextContrib.expectedAmount,
                            "paidAmount" to nextContrib.paidAmount,
                            "status" to nextContrib.status,
                            "paymentMode" to nextContrib.paymentMode,
                            "receiptNo" to nextContrib.receiptNo,
                            "note" to nextContrib.note,
                            "paidDate" to nextContrib.paidDate,
                            "recordedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    batch.set(
                        contribRef,
                        mapOf(
                            "contributionId" to nextContrib.contributionId,
                            "monthKey" to nextContrib.monthKey,
                            "houseId" to nextContrib.houseId,
                            "houseNumber" to nextContrib.houseNumber,
                            "residentName" to nextContrib.residentName,
                            "memberUid" to nextContrib.memberUid,
                            "expectedAmount" to nextContrib.expectedAmount,
                            "paidAmount" to nextContrib.paidAmount,
                            "status" to nextContrib.status,
                            "paymentMode" to nextContrib.paymentMode,
                            "receiptNo" to nextContrib.receiptNo,
                            "note" to nextContrib.note,
                            "paidDate" to nextContrib.paidDate,
                            "recordedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                val updatedContribs = contribsMap.toMutableMap().apply { put(house.houseId, nextContrib) }
                val ledgerRef = db.collection("monthlyLedgers").document(mk)
                val ledgerPayload = buildMonthlyLedgerMap(mk, allHouses, updatedContribs, adminUid)
                if (ledgerExists) {
                    batch.update(ledgerRef, ledgerPayload.filterKeys { it != "monthKey" })
                } else {
                    batch.set(ledgerRef, ledgerPayload)
                }
            }

            if (computedStatus != "pending" && extraAmount > 0L) {
                val extraId = generateShortId("ext")
                val extraMode = if (safeMode == "none") "cash" else safeMode
                batch.set(
                    db.collection("extraContributions").document(extraId),
                    mapOf(
                        "entryId" to extraId,
                        "monthKey" to startMonthKey,
                        "houseNumber" to house.houseNumber,
                        "contributorName" to (clampStr(house.residentName, SchemaLimits.RESIDENT_NAME_MAX).ifBlank { house.houseCode }),
                        "entryType" to extraEntryType,
                        "title" to (clampStr(extraTitle, SchemaLimits.EXPENSE_TITLE_MAX).ifBlank { "વધારાનો ફાળો" }),
                        "amount" to extraAmount.coerceIn(1L, SchemaLimits.EXPENSE_AMOUNT_MAX.toLong()),
                        "paymentMode" to extraMode,
                        "receiptNo" to clampStr("$baseReceipt-EX", SchemaLimits.RECEIPT_NO_MAX),
                        "entryDate" to clampStr(paidDate.ifBlank { getTodayIsoDate() }, 20),
                        "note" to safeNote,
                        "visibility" to "society",
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun submitPaymentRequest(
        requesterUid: String,
        requesterName: String,
        houseNumber: Int,
        monthKey: String,
        amount: Long,
        paymentMode: String,
        referenceNo: String,
        note: String,
    ): Result<Unit> {
        val requestId = generateShortId("req")
        val path = "paymentRequests/$requestId"
        return try {
            val houseId = formatHouseId(houseNumber)
            db.collection("paymentRequests").document(requestId).set(
                mapOf(
                    "requestId" to requestId,
                    "requesterUid" to requesterUid,
                    "requesterName" to (clampStr(requesterName, SchemaLimits.DISPLAY_NAME_MAX).ifBlank { "સભ્ય" }),
                    "houseId" to houseId,
                    "houseNumber" to houseNumber.coerceIn(1, 30),
                    "monthKey" to monthKey,
                    "amount" to amount.coerceIn(1L, SchemaLimits.AMOUNT_MAX.toLong()),
                    "paymentMode" to paymentMode,
                    "referenceNo" to clampStr(referenceNo, SchemaLimits.REF_NO_MAX),
                    "note" to clampStr(note, SchemaLimits.NOTE_MAX),
                    "status" to "pending",
                    "reviewedBy" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun cancelPaymentRequest(requestId: String): Result<Unit> = try {
        db.collection("paymentRequests").document(requestId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.DELETE, "paymentRequests/$requestId", auth)
        Result.failure(e)
    }

    suspend fun reviewPaymentRequest(
        adminUid: String,
        request: PaymentRequest,
        decision: String,
        reviewNote: String,
        allHouses: List<House>,
        monthContribs: Map<String, Contribution>,
    ): Result<Unit> {
        val path = "paymentRequests/${request.requestId}"
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("paymentRequests").document(request.requestId),
                mapOf(
                    "status" to decision,
                    "reviewedBy" to adminUid,
                    "note" to clampStr(reviewNote.ifBlank { request.note }, SchemaLimits.NOTE_MAX),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            if (decision == "approved") {
                val house = allHouses.find { it.houseId == request.houseId } ?: House(
                    houseId = request.houseId,
                    houseNumber = request.houseNumber,
                    houseCode = formatHouseCode(request.houseNumber),
                    residentName = formatHouseCode(request.houseNumber),
                    monthlyAmount = request.amount,
                    memberUid = request.requesterUid,
                    isActive = true,
                )
                val (monthCount, cleanNote) = parseMultiMonthNoteTag(request.note)
                val targetMonths = (0 until monthCount).map { shiftMonthKey(request.monthKey, it) }
                val expectedAmt = if (house.monthlyAmount > 0L) house.monthlyAmount else (request.amount / monthCount)
                val perMonthPaid = (request.amount.toDouble() / monthCount).roundToLong()
                    .coerceIn(1L, SchemaLimits.AMOUNT_MAX.toLong())
                val status = if (perMonthPaid >= expectedAmt) "paid" else "partial"
                val baseReceipt = "RCP-${request.monthKey.replace("-", "")}-${request.houseNumber.toString().padStart(2, '0')}"
                val paidDate = getTodayIsoDate()
                val rangeInfo = if (monthCount > 1) {
                    "$monthCount મહિના (${formatMonthLabel(targetMonths.first())} થી ${formatMonthLabel(targetMonths.last())})"
                } else ""
                val noteParts = listOfNotNull(
                    rangeInfo.ifBlank { null },
                    request.referenceNo.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                    cleanNote.ifBlank { null },
                )
                val noteText = clampStr(noteParts.joinToString(" · "), SchemaLimits.NOTE_MAX)
                val activeMonthInContribs = monthContribs.values.firstOrNull()?.monthKey

                val loaded = coroutineScope {
                    targetMonths.mapIndexed { idx, mk ->
                        async {
                            val contributionId = "${mk}_${request.houseId}"
                            val contribSnap = db.collection("contributions").document(contributionId).get().await()
                            val ledgerSnap = db.collection("monthlyLedgers").document(mk).get().await()
                            val contribsMap = if (activeMonthInContribs == mk) {
                                monthContribs.toMutableMap()
                            } else {
                                val snap = db.collection("contributions")
                                    .whereEqualTo("monthKey", mk)
                                    .get()
                                    .await()
                                val m = mutableMapOf<String, Contribution>()
                                for (d in snap.documents) {
                                    val c = d.toObject(Contribution::class.java, estimate) ?: continue
                                    m[c.houseId] = c
                                }
                                m
                            }
                            Triple(
                                idx to mk,
                                contribSnap.exists() to ledgerSnap.exists(),
                                contributionId to contribsMap
                            )
                        }
                    }.awaitAll()
                }

                for ((idxMk, existsPair, idContribsPair) in loaded) {
                    val (idx, mk) = idxMk
                    val (contribExists, ledgerExists) = existsPair
                    val (contributionId, contribsMap) = idContribsPair
                    val receiptNo = if (monthCount > 1) {
                        clampStr("$baseReceipt-${idx + 1}/$monthCount", SchemaLimits.RECEIPT_NO_MAX)
                    } else baseReceipt

                    val contribPayload = Contribution(
                        contributionId = contributionId,
                        monthKey = mk,
                        houseId = request.houseId,
                        houseNumber = request.houseNumber,
                        residentName = house.residentName,
                        memberUid = house.memberUid.ifBlank { request.requesterUid },
                        expectedAmount = expectedAmt,
                        paidAmount = perMonthPaid,
                        status = status,
                        paymentMode = request.paymentMode,
                        receiptNo = receiptNo,
                        note = noteText,
                        paidDate = paidDate,
                        recordedBy = adminUid,
                    )

                    val contribRef = db.collection("contributions").document(contributionId)
                    if (contribExists) {
                        batch.update(
                            contribRef,
                            mapOf(
                                "residentName" to contribPayload.residentName,
                                "memberUid" to contribPayload.memberUid,
                                "expectedAmount" to contribPayload.expectedAmount,
                                "paidAmount" to contribPayload.paidAmount,
                                "status" to contribPayload.status,
                                "paymentMode" to contribPayload.paymentMode,
                                "receiptNo" to contribPayload.receiptNo,
                                "note" to contribPayload.note,
                                "paidDate" to contribPayload.paidDate,
                                "recordedBy" to adminUid,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    } else {
                        batch.set(
                            contribRef,
                            mapOf(
                                "contributionId" to contribPayload.contributionId,
                                "monthKey" to contribPayload.monthKey,
                                "houseId" to contribPayload.houseId,
                                "houseNumber" to contribPayload.houseNumber,
                                "residentName" to contribPayload.residentName,
                                "memberUid" to contribPayload.memberUid,
                                "expectedAmount" to contribPayload.expectedAmount,
                                "paidAmount" to contribPayload.paidAmount,
                                "status" to contribPayload.status,
                                "paymentMode" to contribPayload.paymentMode,
                                "receiptNo" to contribPayload.receiptNo,
                                "note" to contribPayload.note,
                                "paidDate" to contribPayload.paidDate,
                                "recordedBy" to adminUid,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }

                    val nextContribs = contribsMap.toMutableMap().apply {
                        put(request.houseId, contribPayload)
                    }
                    val ledgerRef = db.collection("monthlyLedgers").document(mk)
                    val ledgerPayload = buildMonthlyLedgerMap(mk, allHouses, nextContribs, adminUid)
                    if (ledgerExists) {
                        batch.update(ledgerRef, ledgerPayload.filterKeys { it != "monthKey" })
                    } else {
                        batch.set(ledgerRef, ledgerPayload)
                    }
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun addExpense(
        adminUid: String,
        monthKey: String,
        title: String,
        category: String,
        amount: Long,
        expenseDate: String,
        note: String,
    ): Result<Unit> {
        val expenseId = generateShortId("exp")
        val path = "expenses/$expenseId"
        return try {
            db.collection("expenses").document(expenseId).set(
                mapOf(
                    "expenseId" to expenseId,
                    "monthKey" to monthKey,
                    "title" to clampStr(title, SchemaLimits.EXPENSE_TITLE_MAX),
                    "category" to category,
                    "amount" to amount.coerceIn(1L, SchemaLimits.EXPENSE_AMOUNT_MAX.toLong()),
                    "expenseDate" to clampStr(expenseDate.ifBlank { getTodayIsoDate() }, 20),
                    "note" to clampStr(note, SchemaLimits.NOTE_MAX),
                    "visibility" to "society",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> = try {
        db.collection("expenses").document(expenseId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.DELETE, "expenses/$expenseId", auth)
        Result.failure(e)
    }

    suspend fun updateUserLinkedHouse(
        uid: String,
        displayName: String,
        linkedHouseNumber: Int,
    ): Result<Unit> = try {
        db.collection("users").document(uid).update(
            mapOf(
                "displayName" to (clampStr(displayName, SchemaLimits.DISPLAY_NAME_MAX).ifBlank { "સભ્ય" }),
                "linkedHouseNumber" to linkedHouseNumber.coerceIn(0, 30),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.UPDATE, "users/$uid", auth)
        Result.failure(e)
    }

    suspend fun toggleAdminRole(
        adminUid: String,
        targetUid: String,
        label: String,
        makeAdmin: Boolean,
    ): Result<Unit> = try {
        val ref = db.collection("admins").document(targetUid)
        if (makeAdmin) {
            ref.set(
                mapOf(
                    "uid" to targetUid,
                    "label" to (clampStr(label, SchemaLimits.DISPLAY_NAME_MAX).ifBlank { "Co-Admin" }),
                    "grantedBy" to adminUid,
                    "grantedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } else {
            ref.delete().await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, "admins/$targetUid", auth)
        Result.failure(e)
    }

    suspend fun updateHousePhoneQuick(
        houseId: String,
        phone: String,
        existingNotes: String = "",
    ): Result<Unit> = try {
        val ref = db.collection("houseContacts").document(houseId)
        val snap = ref.get().await()
        val safePhone = clampStr(phone, SchemaLimits.PHONE_MAX)
        if (snap.exists()) {
            val currentNotes = snap.getString("notes").orEmpty()
            ref.update(
                mapOf(
                    "phone" to safePhone,
                    "notes" to currentNotes.ifBlank { clampStr(existingNotes, SchemaLimits.NOTE_MAX) },
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "houseId" to houseId,
                    "phone" to safePhone,
                    "notes" to clampStr(existingNotes, SchemaLimits.NOTE_MAX),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.WRITE, "houseContacts/$houseId", auth)
        Result.failure(e)
    }

    suspend fun fetchLedgersForMonths(monthKeys: List<String>): Map<String, MonthlyLedger> {
        val unique = monthKeys.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return emptyMap()
        return try {
            coroutineScope {
                unique.map { mk ->
                    async {
                        val snap = db.collection("monthlyLedgers").document(mk).get().await()
                        mk to if (snap.exists()) parseMonthlyLedger(snap) else null
                    }
                }.awaitAll()
            }.mapNotNull { (mk, ledger) -> ledger?.let { mk to it } }.toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.GET, "monthlyLedgers/batch", auth)
            emptyMap()
        }
    }

    suspend fun fetchAnnualDataForExport(
        year: Int,
        isAdminUser: Boolean,
    ): Result<Pair<Map<String, MonthlyLedger>, Map<String, Map<String, Contribution>>>> {
        val startMonth = "$year-01"
        val endMonth = "$year-12"
        return try {
            val ledgers = coroutineScope {
                (1..12).map { m ->
                    val mk = "$year-${m.toString().padStart(2, '0')}"
                    async {
                        val snap = db.collection("monthlyLedgers").document(mk).get().await()
                        mk to if (snap.exists()) parseMonthlyLedger(snap) else null
                    }
                }.awaitAll()
            }.mapNotNull { (mk, l) -> l?.let { mk to it } }.toMap()

            val contribsByMonth = mutableMapOf<String, MutableMap<String, Contribution>>()
            if (isAdminUser) {
                val snap = db.collection("contributions")
                    .whereGreaterThanOrEqualTo("monthKey", startMonth)
                    .whereLessThanOrEqualTo("monthKey", endMonth)
                    .get()
                    .await()
                for (d in snap.documents) {
                    val c = d.toObject(Contribution::class.java, estimate) ?: continue
                    val monthMap = contribsByMonth.getOrPut(c.monthKey) { mutableMapOf() }
                    monthMap[c.houseId] = c
                }
            }

            Result.success(ledgers to contribsByMonth)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.LIST, "annual-export-$year", auth)
            Result.failure(e)
        }
    }

    suspend fun addExtraContribution(
        adminUid: String,
        monthKey: String,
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
        val entryId = generateShortId("ext")
        val path = "extraContributions/$entryId"
        return try {
            val safeNum = houseNumber.coerceIn(0, 30)
            val safeReceipt = clampStr(
                receiptNo.ifBlank { "EX-${monthKey.replace("-", "")}-${safeNum.toString().padStart(2, '0')}" },
                SchemaLimits.RECEIPT_NO_MAX
            )
            db.collection("extraContributions").document(entryId).set(
                mapOf(
                    "entryId" to entryId,
                    "monthKey" to monthKey,
                    "houseNumber" to safeNum,
                    "contributorName" to (clampStr(contributorName, SchemaLimits.RESIDENT_NAME_MAX).ifBlank { "સોસાયટી સભ્ય" }),
                    "entryType" to entryType,
                    "title" to (clampStr(title, SchemaLimits.EXPENSE_TITLE_MAX).ifBlank { "વધારાનો ફાળો" }),
                    "amount" to amount.coerceIn(1L, SchemaLimits.EXPENSE_AMOUNT_MAX.toLong()),
                    "paymentMode" to paymentMode,
                    "receiptNo" to safeReceipt,
                    "entryDate" to clampStr(entryDate.ifBlank { getTodayIsoDate() }, 20),
                    "note" to clampStr(note, SchemaLimits.NOTE_MAX),
                    "visibility" to "society",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logAndFormat(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteExtraContribution(entryId: String): Result<Unit> = try {
        db.collection("extraContributions").document(entryId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FirestoreErrorHandler.logAndFormat(e, OperationType.DELETE, "extraContributions/$entryId", auth)
        Result.failure(e)
    }
}
