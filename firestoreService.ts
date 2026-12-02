import { User } from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';
import { db, handleFirestoreError, OperationType } from '../firebase';
import {
  BOOTSTRAP_ADMIN_EMAIL,
  clampStr,
  Contribution,
  Expense,
  ExpenseCategory,
  ExtraEntryType,
  formatHouseCode,
  formatHouseId,
  formatMonthLabel,
  getCurrentMonthKey,
  getTodayIsoDate,
  House,
  HouseContact,
  HouseLedgerSummary,
  MonthlyLedger,
  parseMultiMonthNoteTag,
  PaymentMode,
  PaymentRequest,
  PaymentStatus,
  SCHEMA_LIMITS,
  shiftMonthKey,
  Society,
  UserPrivateInfo,
  UserProfile,
} from '../types';

export async function ensureUserProfile(user: User): Promise<UserProfile> {
  const userPath = `users/${user.uid}`;
  const privatePath = `users/${user.uid}/private/contact`;
  try {
    const userRef = doc(db, 'users', user.uid);
    const snap = await getDoc(userRef);
    const safeName = clampStr(
      user.displayName || user.email?.split('@')[0] || 'સભ્ય',
      SCHEMA_LIMITS.DISPLAY_NAME_MAX
    );

    let profile: UserProfile;
    if (!snap.exists()) {
      const payload = {
        uid: user.uid,
        displayName: safeName,
        linkedHouseNumber: 0,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      await setDoc(userRef, payload);
      profile = {
        uid: user.uid,
        displayName: safeName,
        linkedHouseNumber: 0,
      };
    } else {
      profile = snap.data() as UserProfile;
    }

    const privateRef = doc(db, 'users', user.uid, 'private', 'contact');
    const privSnap = await getDoc(privateRef);
    const safeEmail = clampStr(user.email || '', 120);
    if (!privSnap.exists()) {
      await setDoc(privateRef, {
        uid: user.uid,
        email: safeEmail,
        phone: '',
        updatedAt: serverTimestamp(),
      });
    } else {
      const existingPriv = privSnap.data() as UserPrivateInfo;
      if (existingPriv.email !== safeEmail) {
        await updateDoc(privateRef, {
          email: safeEmail,
          updatedAt: serverTimestamp(),
        });
      }
    }

    return profile;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, `${userPath} / ${privatePath}`);
  }
}

export async function checkIsAdmin(user: User): Promise<boolean> {
  if (user.email === BOOTSTRAP_ADMIN_EMAIL && user.emailVerified) {
    return true;
  }
  const path = `admins/${user.uid}`;
  try {
    const snap = await getDoc(doc(db, 'admins', user.uid));
    return snap.exists();
  } catch (error) {
    handleFirestoreError(error, OperationType.GET, path);
  }
}

export function buildMonthlyLedgerPayload(
  monthKey: string,
  houses: House[],
  contributionsByHouseId: Record<string, Contribution>,
  adminUid: string
): Omit<MonthlyLedger, 'updatedAt'> & { updatedAt: ReturnType<typeof serverTimestamp> } {
  const housesStatus: Record<string, HouseLedgerSummary> = {};
  let totalExpected = 0;
  let totalCollected = 0;
  let paidCount = 0;
  let pendingCount = 0;

  for (let i = 1; i <= 30; i++) {
    const houseId = formatHouseId(i);
    const house = houses.find((h) => h.houseId === houseId);
    const contrib = contributionsByHouseId[houseId];

    const expectedAmount = contrib ? contrib.expectedAmount : house ? house.monthlyAmount : 500;
    const paidAmount = contrib ? contrib.paidAmount : 0;
    const status: PaymentStatus = contrib ? contrib.status : 'pending';
    const paymentMode: PaymentMode = contrib ? contrib.paymentMode : 'none';
    const paidDate = contrib ? contrib.paidDate : '';
    const receiptNo = contrib ? contrib.receiptNo : '';
    const residentName = house ? house.residentName : formatHouseCode(i);
    const houseCode = house ? house.houseCode : formatHouseCode(i);

    if (house?.isActive !== false) {
      totalExpected += expectedAmount;
      totalCollected += paidAmount;
      if (status === 'paid') {
        paidCount += 1;
      } else {
        pendingCount += 1;
      }
    }

    housesStatus[houseId] = {
      houseNumber: i,
      houseCode,
      residentName,
      status,
      expectedAmount,
      paidAmount,
      paymentMode,
      paidDate,
      receiptNo,
    };
  }

  return {
    monthKey,
    totalExpected,
    totalCollected,
    paidCount,
    pendingCount,
    housesStatus,
    updatedBy: adminUid,
    updatedAt: serverTimestamp(),
  };
}

export async function initializeSocietyAnd30Houses(
  adminUid: string,
  societyName: string,
  defaultMonthlyAmount: number,
  upiId: string
): Promise<void> {
  const safeName = clampStr(societyName || 'શાંતિનિકેતન સોસાયટી (૩૦ મકાન)', SCHEMA_LIMITS.SOCIETY_NAME_MAX);
  const safeAmount = Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(defaultMonthlyAmount || 500)));
  const safeUpi = clampStr(upiId || '', SCHEMA_LIMITS.UPI_ID_MAX);

  try {
    const batch = writeBatch(db);
    const societyRef = doc(db, 'societies', 'main');
    batch.set(societyRef, {
      name: safeName,
      defaultMonthlyAmount: safeAmount,
      totalHouses: 30,
      upiId: safeUpi,
      adminNotice: 'દરેક સભ્યને વિનંતી છે કે દર મહિનાની 10 તારીખ સુધીમાં માસિક ફાળો જમા કરાવવો.',
      updatedBy: adminUid,
      updatedAt: serverTimestamp(),
    });

    const houses: House[] = [];
    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const houseCode = formatHouseCode(i);
      const houseData: House = {
        houseId,
        houseNumber: i,
        houseCode,
        residentName: `${houseCode} પરિવાર`,
        monthlyAmount: safeAmount,
        memberUid: '',
        isActive: true,
      };
      houses.push(houseData);
      batch.set(doc(db, 'houses', houseId), {
        ...houseData,
        updatedAt: serverTimestamp(),
      });
    }

    const currentMonth = getCurrentMonthKey();
    const ledgerPayload = buildMonthlyLedgerPayload(currentMonth, houses, {}, adminUid);
    batch.set(doc(db, 'monthlyLedgers', currentMonth), ledgerPayload);

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, 'societies/main & houses (1-30)');
  }
}

export async function updateSocietySettings(
  adminUid: string,
  updates: Pick<Society, 'name' | 'defaultMonthlyAmount' | 'upiId' | 'adminNotice'>
): Promise<void> {
  const path = 'societies/main';
  try {
    await updateDoc(doc(db, 'societies', 'main'), {
      name: clampStr(updates.name, SCHEMA_LIMITS.SOCIETY_NAME_MAX) || 'સોસાયટી',
      defaultMonthlyAmount: Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(updates.defaultMonthlyAmount))),
      totalHouses: 30,
      upiId: clampStr(updates.upiId, SCHEMA_LIMITS.UPI_ID_MAX),
      adminNotice: clampStr(updates.adminNotice, SCHEMA_LIMITS.NOTICE_MAX),
      updatedBy: adminUid,
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function saveHouseAndContact(
  adminUid: string,
  house: House,
  updates: {
    residentName: string;
    monthlyAmount: number;
    memberUid: string;
    isActive: boolean;
    phone: string;
    notes: string;
  },
  activeMonthKey: string,
  allHouses: House[],
  currentMonthContribs: Record<string, Contribution>
): Promise<void> {
  const path = `houses/${house.houseId}`;
  try {
    const batch = writeBatch(db);
    const safeResidentName = clampStr(updates.residentName, SCHEMA_LIMITS.RESIDENT_NAME_MAX) || house.houseCode;
    const safeAmount = Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(updates.monthlyAmount)));
    const safeMemberUid = clampStr(updates.memberUid, 128);

    batch.update(doc(db, 'houses', house.houseId), {
      residentName: safeResidentName,
      monthlyAmount: safeAmount,
      memberUid: safeMemberUid,
      isActive: updates.isActive,
      houseCode: house.houseCode,
      updatedAt: serverTimestamp(),
    });

    const contactRef = doc(db, 'houseContacts', house.houseId);
    const contactSnap = await getDoc(contactRef);
    const safePhone = clampStr(updates.phone, SCHEMA_LIMITS.PHONE_MAX);
    const safeNotes = clampStr(updates.notes, SCHEMA_LIMITS.NOTE_MAX);
    if (contactSnap.exists()) {
      batch.update(contactRef, {
        phone: safePhone,
        notes: safeNotes,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(contactRef, {
        houseId: house.houseId,
        phone: safePhone,
        notes: safeNotes,
        updatedAt: serverTimestamp(),
      });
    }

    // If the house already has a contribution record in activeMonthKey, sync residentName & memberUid
    const existingContrib = currentMonthContribs[house.houseId];
    if (existingContrib) {
      batch.update(doc(db, 'contributions', existingContrib.contributionId), {
        residentName: safeResidentName,
        memberUid: safeMemberUid,
        recordedBy: adminUid,
        updatedAt: serverTimestamp(),
      });
    }

    // Update monthly ledger snapshot if it exists
    const updatedHouses = allHouses.map((h) =>
      h.houseId === house.houseId
        ? { ...h, residentName: safeResidentName, monthlyAmount: safeAmount, memberUid: safeMemberUid, isActive: updates.isActive }
        : h
    );
    const ledgerRef = doc(db, 'monthlyLedgers', activeMonthKey);
    const ledgerSnap = await getDoc(ledgerRef);
    const ledgerPayload = buildMonthlyLedgerPayload(activeMonthKey, updatedHouses, currentMonthContribs, adminUid);
    if (ledgerSnap.exists()) {
      batch.update(ledgerRef, {
        totalExpected: ledgerPayload.totalExpected,
        totalCollected: ledgerPayload.totalCollected,
        paidCount: ledgerPayload.paidCount,
        pendingCount: ledgerPayload.pendingCount,
        housesStatus: ledgerPayload.housesStatus,
        updatedBy: adminUid,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(ledgerRef, ledgerPayload);
    }

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function recordContributionAndSyncLedger(params: {
  adminUid: string;
  monthKey: string;
  house: House;
  paidAmount: number;
  expectedAmount: number;
  status: PaymentStatus;
  paymentMode: PaymentMode;
  paidDate: string;
  note: string;
  receiptNo: string;
  allHouses: House[];
  currentMonthContribs: Record<string, Contribution>;
  extraContribution?: {
    amount: number;
    entryType: ExtraEntryType;
    title: string;
  };
}): Promise<void> {
  const {
    adminUid,
    monthKey,
    house,
    paidAmount,
    expectedAmount,
    status,
    paymentMode,
    paidDate,
    note,
    receiptNo,
    allHouses,
    currentMonthContribs,
    extraContribution,
  } = params;

  const contributionId = `${monthKey}_${house.houseId}`;
  const path = `contributions/${contributionId}`;

  try {
    const batch = writeBatch(db);
    const contribRef = doc(db, 'contributions', contributionId);
    const existing = currentMonthContribs[house.houseId];

    const clampedExpected = Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(expectedAmount)));
    const clampedPaid =
      status === 'pending'
        ? 0
        : Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(paidAmount)));
    const safeMode: PaymentMode = status === 'pending' ? 'none' : paymentMode === 'none' ? 'cash' : paymentMode;
    const safeReceipt =
      status === 'pending'
        ? ''
        : clampStr(
            receiptNo || `RCP-${monthKey.replace('-', '')}-${String(house.houseNumber).padStart(2, '0')}`,
            SCHEMA_LIMITS.RECEIPT_NO_MAX
          );
    const safeDate = status === 'pending' ? '' : clampStr(paidDate || getTodayIsoDate(), 20);
    const safeNote = clampStr(note, SCHEMA_LIMITS.NOTE_MAX);

    const nextContrib: Contribution = {
      contributionId,
      monthKey,
      houseId: house.houseId,
      houseNumber: house.houseNumber,
      residentName: house.residentName,
      memberUid: house.memberUid || '',
      expectedAmount: clampedExpected,
      paidAmount: clampedPaid,
      status,
      paymentMode: safeMode,
      receiptNo: safeReceipt,
      note: safeNote,
      paidDate: safeDate,
      recordedBy: adminUid,
    };

    if (existing) {
      batch.update(contribRef, {
        residentName: nextContrib.residentName,
        memberUid: nextContrib.memberUid,
        expectedAmount: nextContrib.expectedAmount,
        paidAmount: nextContrib.paidAmount,
        status: nextContrib.status,
        paymentMode: nextContrib.paymentMode,
        receiptNo: nextContrib.receiptNo,
        note: nextContrib.note,
        paidDate: nextContrib.paidDate,
        recordedBy: adminUid,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(contribRef, {
        ...nextContrib,
        updatedAt: serverTimestamp(),
      });
    }

    const updatedContribs = {
      ...currentMonthContribs,
      [house.houseId]: nextContrib,
    };
    const ledgerRef = doc(db, 'monthlyLedgers', monthKey);
    const ledgerSnap = await getDoc(ledgerRef);
    const ledgerPayload = buildMonthlyLedgerPayload(monthKey, allHouses, updatedContribs, adminUid);

    if (ledgerSnap.exists()) {
      batch.update(ledgerRef, {
        totalExpected: ledgerPayload.totalExpected,
        totalCollected: ledgerPayload.totalCollected,
        paidCount: ledgerPayload.paidCount,
        pendingCount: ledgerPayload.pendingCount,
        housesStatus: ledgerPayload.housesStatus,
        updatedBy: adminUid,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(ledgerRef, ledgerPayload);
    }

    if (extraContribution && extraContribution.amount > 0) {
      const extraId = `ext_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
      const extraMode: 'cash' | 'upi' | 'bank' =
        safeMode === 'none' ? 'cash' : safeMode;
      batch.set(doc(db, 'extraContributions', extraId), {
        entryId: extraId,
        monthKey,
        houseNumber: house.houseNumber,
        contributorName: clampStr(house.residentName, SCHEMA_LIMITS.RESIDENT_NAME_MAX) || house.houseCode,
        entryType: extraContribution.entryType,
        title: clampStr(extraContribution.title, SCHEMA_LIMITS.EXPENSE_TITLE_MAX) || 'વધારાનો ફાળો',
        amount: Math.max(1, Math.min(SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX, Math.round(extraContribution.amount))),
        paymentMode: extraMode,
        receiptNo: clampStr(safeReceipt ? `${safeReceipt}-EX` : `EX-${monthKey.replace('-', '')}-${String(house.houseNumber).padStart(2, '0')}`, SCHEMA_LIMITS.RECEIPT_NO_MAX),
        entryDate: clampStr(paidDate || getTodayIsoDate(), 20),
        note: safeNote,
        visibility: 'society',
        createdBy: adminUid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function recordMultiMonthContributionsAndSyncLedgers(params: {
  adminUid: string;
  startMonthKey: string;
  monthCount: number;
  house: House;
  perMonthPaidAmount: number;
  perMonthExpectedAmount: number;
  paymentMode: PaymentMode;
  paidDate: string;
  note: string;
  receiptNo: string;
  allHouses: House[];
  currentMonthKey: string;
  currentMonthContribs: Record<string, Contribution>;
  extraContribution?: {
    amount: number;
    entryType: ExtraEntryType;
    title: string;
  };
}): Promise<void> {
  const {
    adminUid,
    startMonthKey,
    monthCount,
    house,
    perMonthPaidAmount,
    perMonthExpectedAmount,
    paymentMode,
    paidDate,
    note,
    receiptNo,
    allHouses,
    currentMonthKey,
    currentMonthContribs,
    extraContribution,
  } = params;

  const safeCount = Math.max(1, Math.min(12, Math.floor(monthCount || 1)));
  if (safeCount === 1) {
    const exp = Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(perMonthExpectedAmount)));
    const paid = Math.max(0, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(perMonthPaidAmount)));
    const st: PaymentStatus = paid <= 0 ? 'pending' : paid < exp ? 'partial' : 'paid';
    await recordContributionAndSyncLedger({
      adminUid,
      monthKey: startMonthKey,
      house,
      paidAmount: paid,
      expectedAmount: exp,
      status: st,
      paymentMode,
      paidDate,
      note,
      receiptNo,
      allHouses,
      currentMonthContribs: startMonthKey === currentMonthKey ? currentMonthContribs : {},
      extraContribution,
    });
    return;
  }

  const targetMonths = Array.from({ length: safeCount }, (_, idx) =>
    shiftMonthKey(startMonthKey, idx)
  );
  const endMonthKey = targetMonths[targetMonths.length - 1];
  const path = `contributions/multi_${startMonthKey}_${safeCount}m_${house.houseId}`;

  try {
    const monthSnapshots = await Promise.all(
      targetMonths.map(async (mk) => {
        const ledgerRef = doc(db, 'monthlyLedgers', mk);
        const ledgerSnap = await getDoc(ledgerRef);

        let contribsMap: Record<string, Contribution>;
        if (mk === currentMonthKey && Object.keys(currentMonthContribs).length > 0) {
          contribsMap = { ...currentMonthContribs };
        } else {
          const snap = await getDocs(
            query(collection(db, 'contributions'), where('monthKey', '==', mk))
          );
          contribsMap = {};
          snap.forEach((d) => {
            const c = d.data() as Contribution;
            contribsMap[c.houseId] = c;
          });
        }
        return { mk, ledgerExists: ledgerSnap.exists(), contribsMap };
      })
    );

    const batch = writeBatch(db);
    const clampedExpected = Math.max(
      0,
      Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(perMonthExpectedAmount))
    );
    const clampedPaid = Math.max(
      0,
      Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(perMonthPaidAmount))
    );
    const computedStatus: PaymentStatus =
      clampedPaid <= 0 ? 'pending' : clampedPaid < clampedExpected ? 'partial' : 'paid';
    const safeMode: PaymentMode =
      computedStatus === 'pending' ? 'none' : paymentMode === 'none' ? 'cash' : paymentMode;
    const safeDate =
      computedStatus === 'pending' ? '' : clampStr(paidDate || getTodayIsoDate(), 20);
    const baseReceipt = clampStr(
      receiptNo || `RCP-${startMonthKey.replace('-', '')}-${String(house.houseNumber).padStart(2, '0')}`,
      24
    );
    const rangeTag = `${safeCount} મહિના (${formatMonthLabel(startMonthKey)} થી ${formatMonthLabel(endMonthKey)})`;
    const safeNote = clampStr(
      note.trim() ? `${rangeTag} · ${note.trim()}` : rangeTag,
      SCHEMA_LIMITS.NOTE_MAX
    );

    monthSnapshots.forEach(({ mk, ledgerExists, contribsMap }, idx) => {
      const contributionId = `${mk}_${house.houseId}`;
      const contribRef = doc(db, 'contributions', contributionId);
      const existing = contribsMap[house.houseId];
      const monthReceipt =
        computedStatus === 'pending'
          ? ''
          : clampStr(`${baseReceipt}-${idx + 1}/${safeCount}`, SCHEMA_LIMITS.RECEIPT_NO_MAX);

      const nextContrib: Contribution = {
        contributionId,
        monthKey: mk,
        houseId: house.houseId,
        houseNumber: house.houseNumber,
        residentName: house.residentName,
        memberUid: house.memberUid || '',
        expectedAmount: clampedExpected,
        paidAmount: clampedPaid,
        status: computedStatus,
        paymentMode: safeMode,
        receiptNo: monthReceipt,
        note: safeNote,
        paidDate: safeDate,
        recordedBy: adminUid,
      };

      if (existing) {
        batch.update(contribRef, {
          residentName: nextContrib.residentName,
          memberUid: nextContrib.memberUid,
          expectedAmount: nextContrib.expectedAmount,
          paidAmount: nextContrib.paidAmount,
          status: nextContrib.status,
          paymentMode: nextContrib.paymentMode,
          receiptNo: nextContrib.receiptNo,
          note: nextContrib.note,
          paidDate: nextContrib.paidDate,
          recordedBy: adminUid,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(contribRef, {
          ...nextContrib,
          updatedAt: serverTimestamp(),
        });
      }

      const updatedContribs = {
        ...contribsMap,
        [house.houseId]: nextContrib,
      };
      const ledgerRef = doc(db, 'monthlyLedgers', mk);
      const ledgerPayload = buildMonthlyLedgerPayload(mk, allHouses, updatedContribs, adminUid);

      if (ledgerExists) {
        batch.update(ledgerRef, {
          totalExpected: ledgerPayload.totalExpected,
          totalCollected: ledgerPayload.totalCollected,
          paidCount: ledgerPayload.paidCount,
          pendingCount: ledgerPayload.pendingCount,
          housesStatus: ledgerPayload.housesStatus,
          updatedBy: adminUid,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ledgerRef, ledgerPayload);
      }
    });

    if (extraContribution && extraContribution.amount > 0) {
      const extraId = `ext_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
      const extraMode: 'cash' | 'upi' | 'bank' = safeMode === 'none' ? 'cash' : safeMode;
      batch.set(doc(db, 'extraContributions', extraId), {
        entryId: extraId,
        monthKey: startMonthKey,
        houseNumber: house.houseNumber,
        contributorName: clampStr(house.residentName, SCHEMA_LIMITS.RESIDENT_NAME_MAX) || house.houseCode,
        entryType: extraContribution.entryType,
        title: clampStr(extraContribution.title, SCHEMA_LIMITS.EXPENSE_TITLE_MAX) || 'વધારાનો ફાળો',
        amount: Math.max(1, Math.min(SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX, Math.round(extraContribution.amount))),
        paymentMode: extraMode,
        receiptNo: clampStr(`${baseReceipt}-EX`, SCHEMA_LIMITS.RECEIPT_NO_MAX),
        entryDate: clampStr(paidDate || getTodayIsoDate(), 20),
        note: safeNote,
        visibility: 'society',
        createdBy: adminUid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function submitPaymentRequest(params: {
  requesterUid: string;
  requesterName: string;
  houseNumber: number;
  monthKey: string;
  amount: number;
  paymentMode: 'upi' | 'cash' | 'bank';
  referenceNo: string;
  note: string;
}): Promise<void> {
  const requestId = `req_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `paymentRequests/${requestId}`;
  try {
    const houseId = formatHouseId(params.houseNumber);
    await setDoc(doc(db, 'paymentRequests', requestId), {
      requestId,
      requesterUid: params.requesterUid,
      requesterName: clampStr(params.requesterName, SCHEMA_LIMITS.DISPLAY_NAME_MAX) || 'સભ્ય',
      houseId,
      houseNumber: params.houseNumber,
      monthKey: params.monthKey,
      amount: Math.max(1, Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(params.amount))),
      paymentMode: params.paymentMode,
      referenceNo: clampStr(params.referenceNo, SCHEMA_LIMITS.REF_NO_MAX),
      note: clampStr(params.note, SCHEMA_LIMITS.NOTE_MAX),
      status: 'pending',
      reviewedBy: '',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.CREATE, path);
  }
}

export async function cancelPaymentRequest(requestId: string): Promise<void> {
  const path = `paymentRequests/${requestId}`;
  try {
    await deleteDoc(doc(db, 'paymentRequests', requestId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function reviewPaymentRequest(params: {
  adminUid: string;
  request: PaymentRequest;
  decision: 'approved' | 'rejected';
  reviewNote: string;
  allHouses: House[];
  monthContribs: Record<string, Contribution>;
}): Promise<void> {
  const { adminUid, request, decision, reviewNote, allHouses, monthContribs } = params;
  const path = `paymentRequests/${request.requestId}`;

  try {
    const batch = writeBatch(db);
    batch.update(doc(db, 'paymentRequests', request.requestId), {
      status: decision,
      reviewedBy: adminUid,
      note: clampStr(reviewNote || request.note, SCHEMA_LIMITS.NOTE_MAX),
      updatedAt: serverTimestamp(),
    });

    if (decision === 'approved') {
      const house = allHouses.find((h) => h.houseId === request.houseId) || {
        houseId: request.houseId,
        houseNumber: request.houseNumber,
        houseCode: formatHouseCode(request.houseNumber),
        residentName: formatHouseCode(request.houseNumber),
        monthlyAmount: request.amount,
        memberUid: request.requesterUid,
        isActive: true,
      };

      const { monthCount, cleanNote } = parseMultiMonthNoteTag(request.note);
      const targetMonths = Array.from({ length: monthCount }, (_, idx) =>
        shiftMonthKey(request.monthKey, idx)
      );
      const expectedAmt = house.monthlyAmount || Math.round(request.amount / monthCount);
      const perMonthPaid = Math.max(
        1,
        Math.min(SCHEMA_LIMITS.AMOUNT_MAX, Math.round(request.amount / monthCount))
      );
      const status: PaymentStatus = perMonthPaid >= expectedAmt ? 'paid' : 'partial';
      const baseReceipt = `RCP-${request.monthKey.replace('-', '')}-${String(request.houseNumber).padStart(2, '0')}`;
      const paidDate = getTodayIsoDate();
      const rangeInfo =
        monthCount > 1
          ? `${monthCount} મહિના (${formatMonthLabel(targetMonths[0])} થી ${formatMonthLabel(targetMonths[targetMonths.length - 1])})`
          : '';
      const rawNoteParts = [
        rangeInfo,
        request.referenceNo ? `Ref: ${request.referenceNo}` : '',
        cleanNote,
      ].filter(Boolean);
      const noteText = clampStr(rawNoteParts.join(' · '), SCHEMA_LIMITS.NOTE_MAX);

      const loadedMonths = await Promise.all(
        targetMonths.map(async (mk, idx) => {
          const contributionId = `${mk}_${request.houseId}`;
          const contribSnap = await getDoc(doc(db, 'contributions', contributionId));
          const ledgerSnap = await getDoc(doc(db, 'monthlyLedgers', mk));

          let contribsForMonth: Record<string, Contribution>;
          if (Object.values(monthContribs)[0]?.monthKey === mk) {
            contribsForMonth = { ...monthContribs };
          } else {
            const snap = await getDocs(
              query(collection(db, 'contributions'), where('monthKey', '==', mk))
            );
            contribsForMonth = {};
            snap.forEach((d) => {
              const c = d.data() as Contribution;
              contribsForMonth[c.houseId] = c;
            });
          }

          return {
            mk,
            idx,
            contributionId,
            contribExists: contribSnap.exists(),
            ledgerExists: ledgerSnap.exists(),
            contribsForMonth,
          };
        })
      );

      for (const item of loadedMonths) {
        const contribRef = doc(db, 'contributions', item.contributionId);
        const receiptNo =
          monthCount > 1
            ? clampStr(`${baseReceipt}-${item.idx + 1}/${monthCount}`, SCHEMA_LIMITS.RECEIPT_NO_MAX)
            : baseReceipt;

        const contribPayload: Contribution = {
          contributionId: item.contributionId,
          monthKey: item.mk,
          houseId: request.houseId,
          houseNumber: request.houseNumber,
          residentName: house.residentName,
          memberUid: house.memberUid || request.requesterUid,
          expectedAmount: expectedAmt,
          paidAmount: perMonthPaid,
          status,
          paymentMode: request.paymentMode,
          receiptNo,
          note: noteText,
          paidDate,
          recordedBy: adminUid,
        };

        if (item.contribExists) {
          batch.update(contribRef, {
            residentName: contribPayload.residentName,
            memberUid: contribPayload.memberUid,
            expectedAmount: contribPayload.expectedAmount,
            paidAmount: contribPayload.paidAmount,
            status: contribPayload.status,
            paymentMode: contribPayload.paymentMode,
            receiptNo: contribPayload.receiptNo,
            note: contribPayload.note,
            paidDate: contribPayload.paidDate,
            recordedBy: adminUid,
            updatedAt: serverTimestamp(),
          });
        } else {
          batch.set(contribRef, {
            ...contribPayload,
            updatedAt: serverTimestamp(),
          });
        }

        const nextContribs = { ...item.contribsForMonth, [request.houseId]: contribPayload };
        const ledgerRef = doc(db, 'monthlyLedgers', item.mk);
        const ledgerPayload = buildMonthlyLedgerPayload(item.mk, allHouses, nextContribs, adminUid);
        if (item.ledgerExists) {
          batch.update(ledgerRef, {
            totalExpected: ledgerPayload.totalExpected,
            totalCollected: ledgerPayload.totalCollected,
            paidCount: ledgerPayload.paidCount,
            pendingCount: ledgerPayload.pendingCount,
            housesStatus: ledgerPayload.housesStatus,
            updatedBy: adminUid,
            updatedAt: serverTimestamp(),
          });
        } else {
          batch.set(ledgerRef, ledgerPayload);
        }
      }
    }

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function addExpense(params: {
  adminUid: string;
  monthKey: string;
  title: string;
  category: ExpenseCategory;
  amount: number;
  expenseDate: string;
  note: string;
}): Promise<void> {
  const expenseId = `exp_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `expenses/${expenseId}`;
  try {
    await setDoc(doc(db, 'expenses', expenseId), {
      expenseId,
      monthKey: params.monthKey,
      title: clampStr(params.title, SCHEMA_LIMITS.EXPENSE_TITLE_MAX),
      category: params.category,
      amount: Math.max(1, Math.min(SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX, Math.round(params.amount))),
      expenseDate: clampStr(params.expenseDate || getTodayIsoDate(), 20),
      note: clampStr(params.note, SCHEMA_LIMITS.NOTE_MAX),
      visibility: 'society',
      createdBy: params.adminUid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.CREATE, path);
  }
}

export async function deleteExpense(expenseId: string): Promise<void> {
  const path = `expenses/${expenseId}`;
  try {
    await deleteDoc(doc(db, 'expenses', expenseId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function updateUserLinkedHouse(
  uid: string,
  displayName: string,
  linkedHouseNumber: number
): Promise<void> {
  const path = `users/${uid}`;
  try {
    await updateDoc(doc(db, 'users', uid), {
      displayName: clampStr(displayName, SCHEMA_LIMITS.DISPLAY_NAME_MAX) || 'સભ્ય',
      linkedHouseNumber: Math.max(0, Math.min(30, Math.floor(linkedHouseNumber))),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function toggleAdminRole(
  adminUid: string,
  targetUid: string,
  label: string,
  makeAdmin: boolean
): Promise<void> {
  const path = `admins/${targetUid}`;
  try {
    const ref = doc(db, 'admins', targetUid);
    if (makeAdmin) {
      await setDoc(ref, {
        uid: targetUid,
        label: clampStr(label, SCHEMA_LIMITS.DISPLAY_NAME_MAX) || 'Co-Admin',
        grantedBy: adminUid,
        grantedAt: serverTimestamp(),
      });
    } else {
      await deleteDoc(ref);
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function fetchHouseContactsForAdmin(): Promise<Record<string, HouseContact>> {
  const path = 'houseContacts';
  try {
    const snap = await getDocs(collection(db, 'houseContacts'));
    const map: Record<string, HouseContact> = {};
    snap.forEach((d) => {
      map[d.id] = d.data() as HouseContact;
    });
    return map;
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, path);
  }
}

export async function updateHousePhoneQuick(
  houseId: string,
  phone: string,
  existingNotes = ''
): Promise<void> {
  const path = `houseContacts/${houseId}`;
  try {
    const ref = doc(db, 'houseContacts', houseId);
    const snap = await getDoc(ref);
    const safePhone = clampStr(phone, SCHEMA_LIMITS.PHONE_MAX);
    if (snap.exists()) {
      await updateDoc(ref, {
        phone: safePhone,
        notes: (snap.data() as HouseContact).notes || clampStr(existingNotes, SCHEMA_LIMITS.NOTE_MAX),
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(ref, {
        houseId,
        phone: safePhone,
        notes: clampStr(existingNotes, SCHEMA_LIMITS.NOTE_MAX),
        updatedAt: serverTimestamp(),
      });
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function fetchAnnualDataForExport(
  year: number,
  isAdminUser: boolean
): Promise<{
  ledgersByMonth: Record<string, MonthlyLedger>;
  contributionsByMonthAndHouse: Record<string, Record<string, Contribution>>;
}> {
  const startMonth = `${year}-01`;
  const endMonth = `${year}-12`;

  try {
    const ledgerPromises = Array.from({ length: 12 }, (_, idx) => {
      const mk = `${year}-${String(idx + 1).padStart(2, '0')}`;
      return getDoc(doc(db, 'monthlyLedgers', mk)).then((s) => ({ mk, s }));
    });
    const ledgerResults = await Promise.all(ledgerPromises);
    const ledgersByMonth: Record<string, MonthlyLedger> = {};
    for (const { mk, s } of ledgerResults) {
      if (s.exists()) {
        ledgersByMonth[mk] = s.data() as MonthlyLedger;
      }
    }

    const contributionsByMonthAndHouse: Record<string, Record<string, Contribution>> = {};
    if (isAdminUser) {
      const snap = await getDocs(
        query(
          collection(db, 'contributions'),
          where('monthKey', '>=', startMonth),
          where('monthKey', '<=', endMonth)
        )
      );
      snap.forEach((d) => {
        const c = d.data() as Contribution;
        if (!contributionsByMonthAndHouse[c.monthKey]) {
          contributionsByMonthAndHouse[c.monthKey] = {};
        }
        contributionsByMonthAndHouse[c.monthKey][c.houseId] = c;
      });
    }

    return { ledgersByMonth, contributionsByMonthAndHouse };
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, `annual-export-${year}`);
  }
}

export async function fetchLedgersForMonths(
  monthKeys: string[]
): Promise<Record<string, MonthlyLedger>> {
  const uniqueKeys = Array.from(new Set(monthKeys)).filter(Boolean);
  if (uniqueKeys.length === 0) return {};
  try {
    const results = await Promise.all(
      uniqueKeys.map((mk) => getDoc(doc(db, 'monthlyLedgers', mk)).then((s) => ({ mk, s })))
    );
    const map: Record<string, MonthlyLedger> = {};
    for (const { mk, s } of results) {
      if (s.exists()) {
        map[mk] = s.data() as MonthlyLedger;
      }
    }
    return map;
  } catch (error) {
    handleFirestoreError(error, OperationType.GET, `monthlyLedgers (${uniqueKeys.join(',')})`);
  }
}

export async function addExtraContribution(params: {
  adminUid: string;
  monthKey: string;
  houseNumber: number;
  contributorName: string;
  entryType: ExtraEntryType;
  title: string;
  amount: number;
  paymentMode: 'cash' | 'upi' | 'bank';
  receiptNo: string;
  entryDate: string;
  note: string;
}): Promise<void> {
  const entryId = `ext_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `extraContributions/${entryId}`;
  try {
    const safeReceipt = clampStr(
      params.receiptNo || `EX-${params.monthKey.replace('-', '')}-${String(params.houseNumber).padStart(2, '0')}`,
      SCHEMA_LIMITS.RECEIPT_NO_MAX
    );
    await setDoc(doc(db, 'extraContributions', entryId), {
      entryId,
      monthKey: params.monthKey,
      houseNumber: Math.max(0, Math.min(30, Math.floor(params.houseNumber))),
      contributorName: clampStr(params.contributorName, SCHEMA_LIMITS.RESIDENT_NAME_MAX) || 'સોસાયટી સભ્ય',
      entryType: params.entryType,
      title: clampStr(params.title, SCHEMA_LIMITS.EXPENSE_TITLE_MAX) || 'વધારાનો ફાળો',
      amount: Math.max(1, Math.min(SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX, Math.round(params.amount))),
      paymentMode: params.paymentMode,
      receiptNo: safeReceipt,
      entryDate: clampStr(params.entryDate || getTodayIsoDate(), 20),
      note: clampStr(params.note, SCHEMA_LIMITS.NOTE_MAX),
      visibility: 'society',
      createdBy: params.adminUid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.CREATE, path);
  }
}

export async function deleteExtraContribution(entryId: string): Promise<void> {
  const path = `extraContributions/${entryId}`;
  try {
    await deleteDoc(doc(db, 'extraContributions', entryId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}


