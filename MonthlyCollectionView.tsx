import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Clock,
  Copy,
  FileSpreadsheet,
  FileText,
  History,
  Megaphone,
  MessageCircle,
  Plus,
  RotateCcw,
  Search,
  Send,
  Trash2,
  X,
} from 'lucide-react';
import {
  Contribution,
  Expense,
  EXTRA_ENTRY_TYPE_LABELS,
  ExtraContribution,
  ExtraEntryType,
  formatHouseCode,
  formatHouseId,
  formatINR,
  formatMonthLabel,
  formatMultiMonthNoteTag,
  getTodayIsoDate,
  House,
  HouseContact,
  HouseLedgerSummary,
  MonthlyLedger,
  PAYMENT_MODE_LABELS,
  PaymentMode,
  PaymentStatus,
  SCHEMA_LIMITS,
  shiftMonthKey,
  Society,
  STATUS_LABELS,
} from '../types';
import {
  addExtraContribution,
  deleteExtraContribution,
  fetchAnnualDataForExport,
  fetchLedgersForMonths,
  recordContributionAndSyncLedger,
  recordMultiMonthContributionsAndSyncLedgers,
  submitPaymentRequest,
  updateHousePhoneQuick,
  updateSocietySettings,
} from '../services/firestoreService';
import { ReceiptData, ReceiptModal } from './ReceiptModal';
import {
  buildMonthEndAnnouncementMessage,
  buildPendingReminderMessage,
  buildWhatsAppUrl,
  DEFAULT_MONTH_END_NOTICE,
  isMonthEndPeriod,
} from '../utils/whatsapp';
import { exportAnnualExcel, exportMonthlyExcel } from '../utils/excelExport';
import { SixMonthTrendChart } from './SixMonthTrendChart';

const PRESET_EXTRA_TITLES = [
  'વધારાનો ફાળો',
  'નવરાત્રી ઉત્સવ',
  'ગણેશ ઉત્સવ',
  'ઉત્સવ ફાળો',
  'ખાસ ફંડ',
  'સમારકામ ફાળો',
  'દાન / ભેટ',
];
const CUSTOM_EXTRA_TITLES_KEY = 'simraj_custom_extra_titles_v1';

interface Props {
  isAdminView: boolean;
  isRealAdmin: boolean;
  userUid: string;
  userName: string;
  linkedHouseNumber: number;
  society: Society;
  monthKey: string;
  onChangeMonth: (mk: string) => void;
  houses: House[];
  houseContacts: Record<string, HouseContact>;
  contributionsByHouseId: Record<string, Contribution>;
  monthlyLedger: MonthlyLedger | null;
  expenses: Expense[];
  extraContributions: ExtraContribution[];
  onNotify: (msg: string) => void;
}

type FilterMode = 'all' | 'paid' | 'pending';

export const MonthlyCollectionView: React.FC<Props> = ({
  isAdminView,
  isRealAdmin,
  userUid,
  userName,
  linkedHouseNumber,
  society,
  monthKey,
  onChangeMonth,
  houses,
  houseContacts,
  contributionsByHouseId,
  monthlyLedger,
  expenses,
  extraContributions,
  onNotify,
}) => {
  const [filter, setFilter] = useState<FilterMode>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [exportingAnnual, setExportingAnnual] = useState(false);

  // Admin payment + receipt edit sheet state
  const [editingHouseNum, setEditingHouseNum] = useState<number | null>(null);
  const [formStatus, setFormStatus] = useState<PaymentStatus>('paid');
  const [formPaidAmount, setFormPaidAmount] = useState('2000');
  const [formExpectedAmount, setFormExpectedAmount] = useState('2000');
  const [formMode, setFormMode] = useState<PaymentMode>('cash');
  const [formDate, setFormDate] = useState(getTodayIsoDate());
  const [formReceiptNo, setFormReceiptNo] = useState('');
  const [formNote, setFormNote] = useState('');
  const [formAddExtra, setFormAddExtra] = useState(false);
  const [formExtraType, setFormExtraType] = useState<ExtraEntryType>('extra_falo');
  const [formExtraTitle, setFormExtraTitle] = useState('વધારાનો ફાળો');
  const [formExtraAmount, setFormExtraAmount] = useState('');
  const [formMonthCount, setFormMonthCount] = useState<number>(1);
  const [formStartMonthKey, setFormStartMonthKey] = useState<string>(monthKey);
  const [saving, setSaving] = useState(false);

  // Standalone Extra / Other Custom Amount Modal
  const [showExtraModal, setShowExtraModal] = useState(false);
  const [exType, setExType] = useState<ExtraEntryType>('extra_falo');
  const [exHouseNum, setExHouseNum] = useState<number>(0);
  const [exName, setExName] = useState('');
  const [exTitle, setExTitle] = useState('');
  const [exAmount, setExAmount] = useState('');
  const [exMode, setExMode] = useState<'cash' | 'upi' | 'bank'>('cash');
  const [exDate, setExDate] = useState(getTodayIsoDate());
  const [exReceiptNo, setExReceiptNo] = useState('');
  const [exNote, setExNote] = useState('');
  const [exSaving, setExSaving] = useState(false);

  // Dynamic Extra Contribution categories (saved locally + learned from Firestore history)
  const [customExtraTitles, setCustomExtraTitles] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem(CUSTOM_EXTRA_TITLES_KEY);
      if (!raw) return [];
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed)
        ? parsed.filter((x): x is string => typeof x === 'string' && x.trim().length >= 2)
        : [];
    } catch {
      return [];
    }
  });
  const [newDynamicTitleInput, setNewDynamicTitleInput] = useState('');
  const [inlineNewDynamicTitle, setInlineNewDynamicTitle] = useState('');
  const [extraTitleFilter, setExtraTitleFilter] = useState<string>('all');
  const [priorLedgersMap, setPriorLedgersMap] = useState<Record<string, MonthlyLedger>>({});
  const [showPriorPendingPanel, setShowPriorPendingPanel] = useState(false);

  useEffect(() => {
    setExtraTitleFilter('all');
  }, [monthKey]);

  useEffect(() => {
    let active = true;
    const prevKeys = Array.from({ length: 12 }, (_, idx) => shiftMonthKey(monthKey, -(idx + 1)));
    fetchLedgersForMonths(prevKeys).then((res) => {
      if (active) {
        setPriorLedgersMap(res);
      }
    });
    return () => {
      active = false;
    };
  }, [monthKey, monthlyLedger]);

  // WhatsApp Bulk/Pending Reminder Modal
  const [showWaModal, setShowWaModal] = useState(false);
  const [inlinePhones, setInlinePhones] = useState<Record<string, string>>({});
  const [savingPhoneId, setSavingPhoneId] = useState<string | null>(null);

  // Month-End Announcement / Member Notice Modal
  const [showMonthEndModal, setShowMonthEndModal] = useState(false);
  const [monthEndText, setMonthEndText] = useState(DEFAULT_MONTH_END_NOTICE);
  const [monthEndIncludeHeader, setMonthEndIncludeHeader] = useState(true);
  const [monthEndSearch, setMonthEndSearch] = useState('');
  const [savingMonthEndNotice, setSavingMonthEndNotice] = useState(false);

  // Normal user request sheet state
  const [requestHouseNum, setRequestHouseNum] = useState<number | null>(null);
  const [reqMonthCount, setReqMonthCount] = useState<number>(1);
  const [reqUnitAmount, setReqUnitAmount] = useState<number>(500);
  const [reqAmount, setReqAmount] = useState('500');
  const [reqMode, setReqMode] = useState<'upi' | 'cash' | 'bank'>('upi');
  const [reqRefNo, setReqRefNo] = useState('');
  const [reqNote, setReqNote] = useState('');
  const [reqSubmitting, setReqSubmitting] = useState(false);

  // Receipt modal state
  const [receiptView, setReceiptView] = useState<ReceiptData | null>(null);

  const selectedYear = Number(monthKey.split('-')[0]) || new Date().getFullYear();

  const monthExtras = useMemo(
    () => extraContributions.filter((x) => x.monthKey === monthKey),
    [extraContributions, monthKey]
  );

  const monthExtraTotal = useMemo(
    () => monthExtras.reduce((acc, x) => acc + x.amount, 0),
    [monthExtras]
  );

  const availableExtraTitles = useMemo(() => {
    const seen = new Set<string>();
    const list: string[] = [];
    const pushUnique = (raw: string) => {
      const clean = (raw || '').trim();
      if (clean.length < 2 || seen.has(clean)) return;
      seen.add(clean);
      list.push(clean);
    };
    PRESET_EXTRA_TITLES.forEach(pushUnique);
    customExtraTitles.forEach(pushUnique);
    extraContributions.forEach((ex) => pushUnique(ex.title));
    return list;
  }, [customExtraTitles, extraContributions]);

  const monthExtraBreakdown = useMemo(() => {
    const map: Record<string, { title: string; count: number; total: number }> = {};
    for (const ex of monthExtras) {
      const key = (ex.title || 'વધારાનો ફાળો').trim();
      if (!map[key]) {
        map[key] = { title: key, count: 0, total: 0 };
      }
      map[key].count += 1;
      map[key].total += ex.amount;
    }
    return Object.values(map).sort((a, b) => b.total - a.total);
  }, [monthExtras]);

  const filteredMonthExtras = useMemo(() => {
    if (extraTitleFilter === 'all') return monthExtras;
    return monthExtras.filter((ex) => (ex.title || '').trim() === extraTitleFilter);
  }, [monthExtras, extraTitleFilter]);

  const handleAddDynamicExtraTitle = (rawTitle: string, target: 'standalone' | 'inline') => {
    const clean = rawTitle.trim().slice(0, SCHEMA_LIMITS.EXPENSE_TITLE_MAX);
    if (clean.length < 2) {
      onNotify('કૃપા કરીને ઓછામાં ઓછા ૨ અક્ષરનું નામ લખો (દા.ત. નવરાત્રી ઉત્સવ).');
      return;
    }
    if (!availableExtraTitles.includes(clean)) {
      const next = [...customExtraTitles, clean];
      setCustomExtraTitles(next);
      try {
        localStorage.setItem(CUSTOM_EXTRA_TITLES_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage quota errors
      }
    }
    if (target === 'standalone') {
      setExTitle(clean);
      setNewDynamicTitleInput('');
    } else {
      setFormExtraTitle(clean);
      setInlineNewDynamicTitle('');
    }
    onNotify(`"${clean}" વિગત ઉમેરાઈ ગઈ.`);
  };

  const extraByHouseNum = useMemo(() => {
    const map: Record<number, number> = {};
    for (const ex of monthExtras) {
      if (ex.houseNumber >= 1 && ex.houseNumber <= 30) {
        map[ex.houseNumber] = (map[ex.houseNumber] || 0) + ex.amount;
      }
    }
    return map;
  }, [monthExtras]);

  const houseRows: HouseLedgerSummary[] = useMemo(() => {
    const rows: HouseLedgerSummary[] = [];
    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const ledgerEntry = monthlyLedger?.housesStatus?.[houseId];
      const house = houses.find((h) => h.houseId === houseId);
      const contrib = contributionsByHouseId[houseId];

      if (isAdminView || houses.length > 0) {
        const expected = contrib?.expectedAmount ?? house?.monthlyAmount ?? society.defaultMonthlyAmount;
        const paid = contrib?.paidAmount ?? 0;
        const status: PaymentStatus = contrib?.status ?? 'pending';
        rows.push({
          houseNumber: i,
          houseCode: house?.houseCode ?? formatHouseCode(i),
          residentName: house?.residentName ?? ledgerEntry?.residentName ?? `${formatHouseCode(i)} પરિવાર`,
          status,
          expectedAmount: expected,
          paidAmount: paid,
          paymentMode: contrib?.paymentMode ?? 'none',
          paidDate: contrib?.paidDate ?? '',
          receiptNo: contrib?.receiptNo ?? '',
        });
      } else if (ledgerEntry) {
        rows.push(ledgerEntry);
      } else {
        rows.push({
          houseNumber: i,
          houseCode: formatHouseCode(i),
          residentName: `${formatHouseCode(i)} પરિવાર`,
          status: 'pending',
          expectedAmount: society.defaultMonthlyAmount,
          paidAmount: 0,
          paymentMode: 'none',
          paidDate: '',
          receiptNo: '',
        });
      }
    }
    return rows;
  }, [isAdminView, houses, contributionsByHouseId, monthlyLedger, society.defaultMonthlyAmount]);

  const stats = useMemo(() => {
    let totalExpected = 0;
    let totalCollected = 0;
    let paidCount = 0;
    let pendingCount = 0;
    for (const r of houseRows) {
      totalExpected += r.expectedAmount;
      totalCollected += r.paidAmount;
      if (r.status === 'paid') paidCount += 1;
      else pendingCount += 1;
    }
    const pct = totalExpected > 0 ? Math.min(100, Math.round((totalCollected / totalExpected) * 100)) : 0;
    return { totalExpected, totalCollected, paidCount, pendingCount, pct };
  }, [houseRows]);

  const pendingRows = useMemo(
    () => houseRows.filter((r) => r.status !== 'paid'),
    [houseRows]
  );

  const priorPendingByHouseId = useMemo(() => {
    const map: Record<
      string,
      { totalPending: number; months: { monthKey: string; pendingAmount: number }[] }
    > = {};
    const orderedPrevKeys = Array.from({ length: 12 }, (_, idx) =>
      shiftMonthKey(monthKey, -(12 - idx))
    );

    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const house = houses.find((h) => h.houseId === houseId);
      if (house?.isActive === false) continue;

      const dues: { monthKey: string; pendingAmount: number }[] = [];
      let totalPending = 0;

      for (const prevMk of orderedPrevKeys) {
        const ledger = priorLedgersMap[prevMk];
        if (!ledger) continue;
        const entry = ledger.housesStatus?.[houseId];
        if (!entry || entry.status === 'paid') continue;
        const amt = Math.max(0, entry.expectedAmount - entry.paidAmount);
        if (amt > 0) {
          dues.push({ monthKey: prevMk, pendingAmount: amt });
          totalPending += amt;
        }
      }

      if (totalPending > 0) {
        map[houseId] = { totalPending, months: dues };
      }
    }
    return map;
  }, [monthKey, houses, priorLedgersMap]);

  const housesWithPriorPending = useMemo(() => {
    return houseRows
      .map((row) => {
        const houseId = formatHouseId(row.houseNumber);
        const prior = priorPendingByHouseId[houseId];
        if (!prior) return null;
        return {
          row,
          totalPending: prior.totalPending,
          months: prior.months,
        };
      })
      .filter(
        (
          item
        ): item is {
          row: HouseLedgerSummary;
          totalPending: number;
          months: { monthKey: string; pendingAmount: number }[];
        } => item !== null
      );
  }, [houseRows, priorPendingByHouseId]);

  const totalPriorPendingAmount = useMemo(
    () => housesWithPriorPending.reduce((sum, item) => sum + item.totalPending, 0),
    [housesWithPriorPending]
  );

  const myPriorPending =
    !isAdminView && linkedHouseNumber > 0
      ? priorPendingByHouseId[formatHouseId(linkedHouseNumber)] || null
      : null;

  const filteredRows = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return houseRows.filter((row) => {
      if (filter === 'paid' && row.status !== 'paid') return false;
      if (filter === 'pending' && row.status === 'paid') return false;
      if (!q) return true;
      return (
        String(row.houseNumber).includes(q) ||
        row.houseCode.toLowerCase().includes(q) ||
        row.residentName.toLowerCase().includes(q) ||
        row.receiptNo.toLowerCase().includes(q)
      );
    });
  }, [houseRows, filter, searchQuery]);

  const suggestReceiptNo = (houseNum: number) =>
    `RCP-${monthKey.replace('-', '')}-${String(houseNum).padStart(2, '0')}`;

  const suggestExtraReceiptNo = (houseNum: number) =>
    `EX-${monthKey.replace('-', '')}-${houseNum > 0 ? String(houseNum).padStart(2, '0') : String(monthExtras.length + 1).padStart(2, '0')}`;

  const openAdminEdit = (row: HouseLedgerSummary) => {
    const houseId = formatHouseId(row.houseNumber);
    const contrib = contributionsByHouseId[houseId];
    setEditingHouseNum(row.houseNumber);
    setFormExpectedAmount(String(row.expectedAmount));
    setFormPaidAmount(String(row.status === 'pending' ? row.expectedAmount : row.paidAmount));
    setFormStatus(row.status === 'pending' ? 'paid' : row.status);
    setFormMode(row.paymentMode === 'none' ? 'cash' : row.paymentMode);
    setFormDate(row.paidDate || getTodayIsoDate());
    setFormReceiptNo(contrib?.receiptNo || row.receiptNo || suggestReceiptNo(row.houseNumber));
    setFormNote(contrib?.note || '');
    setFormAddExtra(false);
    setFormExtraType('extra_falo');
    setFormExtraTitle('વધારાનો ફાળો');
    setFormExtraAmount('');
    setFormMonthCount(1);
    setFormStartMonthKey(monthKey);
  };

  const handleAdminSavePayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (editingHouseNum === null) return;
    const houseId = formatHouseId(editingHouseNum);
    const house = houses.find((h) => h.houseId === houseId);
    if (!house) return;

    setSaving(true);
    try {
      const exp = Number(formExpectedAmount) || house.monthlyAmount;
      const paid = formStatus === 'pending' ? 0 : Number(formPaidAmount) || 0;
      const finalStatus: PaymentStatus =
        formStatus === 'pending' || paid <= 0
          ? 'pending'
          : paid < exp
          ? 'partial'
          : 'paid';

      const finalReceipt =
        finalStatus === 'pending'
          ? ''
          : formReceiptNo.trim() || suggestReceiptNo(house.houseNumber);

      const extraAmtNum = Number(formExtraAmount) || 0;
      const hasExtra = finalStatus !== 'pending' && formAddExtra && extraAmtNum > 0;
      const safeCount =
        finalStatus === 'pending' ? 1 : Math.max(1, Math.min(12, Math.floor(formMonthCount || 1)));

      if (safeCount > 1) {
        await recordMultiMonthContributionsAndSyncLedgers({
          adminUid: userUid,
          startMonthKey: formStartMonthKey,
          monthCount: safeCount,
          house,
          perMonthPaidAmount: paid,
          perMonthExpectedAmount: exp,
          paymentMode: formMode,
          paidDate: formDate,
          note: formNote,
          receiptNo: finalReceipt,
          allHouses: houses,
          currentMonthKey: monthKey,
          currentMonthContribs: contributionsByHouseId,
          extraContribution: hasExtra
            ? {
                amount: extraAmtNum,
                entryType: formExtraType,
                title: formExtraTitle.trim() || EXTRA_ENTRY_TYPE_LABELS[formExtraType],
              }
            : undefined,
        });
        const endMk = shiftMonthKey(formStartMonthKey, safeCount - 1);
        const totalMultiPaid = paid * safeCount;
        setEditingHouseNum(null);
        onNotify(
          `${house.houseCode} નો ${safeCount} મહિનાનો ફાળો (${formatINR(totalMultiPaid)}) સેવ થયો.`
        );
        setReceiptView({
          societyName: society.name,
          houseNumber: house.houseNumber,
          houseCode: house.houseCode,
          residentName: house.residentName,
          monthKey: formStartMonthKey,
          paidAmount: totalMultiPaid,
          paymentMode: formMode === 'none' ? 'cash' : formMode,
          paidDate: formDate || getTodayIsoDate(),
          receiptNo: finalReceipt,
          note: formNote,
          subtitle: `${safeCount} મહિનાનો ફાળો (${formatMonthLabel(formStartMonthKey)} થી ${formatMonthLabel(endMk)})`,
          phone: houseContacts[houseId]?.phone || '',
        });
      } else {
        await recordContributionAndSyncLedger({
          adminUid: userUid,
          monthKey,
          house,
          paidAmount: paid,
          expectedAmount: exp,
          status: finalStatus,
          paymentMode: finalStatus === 'pending' ? 'none' : formMode,
          paidDate: finalStatus === 'pending' ? '' : formDate,
          note: formNote,
          receiptNo: finalReceipt,
          allHouses: houses,
          currentMonthContribs: contributionsByHouseId,
          extraContribution: hasExtra
            ? {
                amount: extraAmtNum,
                entryType: formExtraType,
                title: formExtraTitle.trim() || EXTRA_ENTRY_TYPE_LABELS[formExtraType],
              }
            : undefined,
        });
        setEditingHouseNum(null);
        onNotify(
          finalStatus === 'pending'
            ? `${house.houseCode} બાકી તરીકે સેવ થયું.`
            : hasExtra
            ? `${house.houseCode} નો ફાળો અને વધારાની રકમ (${formatINR(extraAmtNum)}) સેવ થઈ.`
            : `${house.houseCode} નો ફાળો અને રસીદ (${finalReceipt}) સેવ થઈ.`
        );
      }
    } finally {
      setSaving(false);
    }
  };

  const openStandaloneExtraModal = (initialType: ExtraEntryType = 'extra_falo') => {
    setExType(initialType);
    setExHouseNum(0);
    setExName('');
    setExTitle(initialType === 'extra_falo' ? 'વધારાનો ફાળો' : 'અન્ય રકમ');
    setExAmount('');
    setExMode('cash');
    setExDate(getTodayIsoDate());
    setExReceiptNo(suggestExtraReceiptNo(0));
    setExNote('');
    setShowExtraModal(true);
  };

  const handleSelectExtraHouse = (houseNum: number) => {
    setExHouseNum(houseNum);
    if (houseNum > 0) {
      const hId = formatHouseId(houseNum);
      const h = houses.find((x) => x.houseId === hId);
      const ledgerName = monthlyLedger?.housesStatus?.[hId]?.residentName;
      setExName(h?.residentName || ledgerName || `${formatHouseCode(houseNum)} પરિવાર`);
    } else {
      setExName('');
    }
    setExReceiptNo(suggestExtraReceiptNo(houseNum));
  };

  const handleSaveStandaloneExtra = async (e: React.FormEvent) => {
    e.preventDefault();
    const amt = Number(exAmount) || 0;
    if (amt <= 0 || !exName.trim() || !exTitle.trim()) return;
    setExSaving(true);
    try {
      await addExtraContribution({
        adminUid: userUid,
        monthKey,
        houseNumber: exHouseNum,
        contributorName: exName.trim(),
        entryType: exType,
        title: exTitle.trim(),
        amount: amt,
        paymentMode: exMode,
        receiptNo: exReceiptNo.trim() || suggestExtraReceiptNo(exHouseNum),
        entryDate: exDate || getTodayIsoDate(),
        note: exNote,
      });
      setShowExtraModal(false);
      onNotify(`${EXTRA_ENTRY_TYPE_LABELS[exType]} (${formatINR(amt)}) ઉમેરાઈ ગયો.`);
    } finally {
      setExSaving(false);
    }
  };

  const handleDeleteExtra = async (entryId: string) => {
    await deleteExtraContribution(entryId);
    onNotify('વધારાની રકમની એન્ટ્રી દૂર થઈ.');
  };

  const openReceiptForExtra = (ex: ExtraContribution) => {
    const hId = ex.houseNumber > 0 ? formatHouseId(ex.houseNumber) : '';
    setReceiptView({
      societyName: society.name,
      houseNumber: ex.houseNumber,
      houseCode: ex.houseNumber > 0 ? formatHouseCode(ex.houseNumber) : 'અન્ય / સામાન્ય',
      residentName: ex.contributorName,
      monthKey: ex.monthKey,
      paidAmount: ex.amount,
      paymentMode: ex.paymentMode,
      paidDate: ex.entryDate,
      receiptNo: ex.receiptNo,
      note: ex.note,
      subtitle: `${EXTRA_ENTRY_TYPE_LABELS[ex.entryType]} · ${ex.title}`,
      phone: isAdminView && hId ? houseContacts[hId]?.phone || '' : '',
    });
  };

  const openReceiptForRow = (row: HouseLedgerSummary) => {
    const houseId = formatHouseId(row.houseNumber);
    const contrib = contributionsByHouseId[houseId];
    setReceiptView({
      societyName: society.name,
      houseNumber: row.houseNumber,
      houseCode: row.houseCode,
      residentName: row.residentName,
      monthKey,
      paidAmount: row.paidAmount,
      paymentMode: row.paymentMode,
      paidDate: row.paidDate,
      receiptNo: row.receiptNo || contrib?.receiptNo || '',
      note: contrib?.note || '',
      phone: isAdminView ? houseContacts[houseId]?.phone || '' : '',
    });
  };

  const openUserRowAction = (row: HouseLedgerSummary) => {
    if (row.status === 'paid' || row.status === 'partial') {
      openReceiptForRow(row);
    } else {
      const baseAmt = row.expectedAmount || society.defaultMonthlyAmount;
      setRequestHouseNum(row.houseNumber);
      setReqMonthCount(1);
      setReqUnitAmount(baseAmt);
      setReqAmount(String(baseAmt));
      setReqMode('upi');
      setReqRefNo('');
      setReqNote('');
    }
  };

  const handleSubmitUserRequest = async (e: React.FormEvent) => {
    e.preventDefault();
    if (requestHouseNum === null) return;
    setReqSubmitting(true);
    try {
      await submitPaymentRequest({
        requesterUid: userUid,
        requesterName: userName,
        houseNumber: requestHouseNum,
        monthKey,
        amount: Number(reqAmount) || society.defaultMonthlyAmount,
        paymentMode: reqMode,
        referenceNo: reqRefNo,
        note: formatMultiMonthNoteTag(reqMonthCount, reqNote),
      });
      setRequestHouseNum(null);
      onNotify(
        reqMonthCount > 1
          ? `${reqMonthCount} મહિનાના ફાળાની જાણ એડમિનને મોકલાઈ ગઈ છે. મંજૂરી પછી બધા મહિના અપડેટ થશે.`
          : 'ફાળાની જાણ એડમિનને મોકલાઈ ગઈ છે. મંજૂરી પછી સ્ટેટસ અપડેટ થશે.'
      );
    } finally {
      setReqSubmitting(false);
    }
  };

  const handleMonthlyExcelDownload = () => {
    if (!isAdminView) return;
    exportMonthlyExcel({
      society,
      monthKey,
      houses,
      contributionsByHouseId,
      monthlyLedger,
      expenses,
      extraContributions,
    });
    onNotify(`${formatMonthLabel(monthKey)} ની Excel ફાઇલ ડાઉનલોડ થઈ.`);
  };

  const handleAnnualExcelDownload = async () => {
    if (!isAdminView) return;
    setExportingAnnual(true);
    try {
      const { ledgersByMonth, contributionsByMonthAndHouse } = await fetchAnnualDataForExport(
        selectedYear,
        isRealAdmin
      );
      exportAnnualExcel({
        society,
        year: selectedYear,
        houses,
        ledgersByMonth,
        contributionsByMonthAndHouse,
        expenses,
        extraContributions,
      });
      onNotify(`વર્ષ ${selectedYear} ની વાર્ષિક Excel ફાઇલ ડાઉનલોડ થઈ.`);
    } finally {
      setExportingAnnual(false);
    }
  };

  const handleSaveInlinePhone = async (houseNum: number) => {
    const houseId = formatHouseId(houseNum);
    const phone = inlinePhones[houseId] ?? houseContacts[houseId]?.phone ?? '';
    setSavingPhoneId(houseId);
    try {
      await updateHousePhoneQuick(houseId, phone, houseContacts[houseId]?.notes || '');
      onNotify(`${formatHouseCode(houseNum)} નો મોબાઇલ નંબર સેવ થયો.`);
    } finally {
      setSavingPhoneId(null);
    }
  };

  const buildGroupBroadcastText = () => {
    const lines = pendingRows.map((r) => {
      const amt = Math.max(0, r.expectedAmount - r.paidAmount);
      const prior = priorPendingByHouseId[formatHouseId(r.houseNumber)];
      const priorTag = prior ? ` (+ આગળના બાકી ${formatINR(prior.totalPending)})` : '';
      return `• ${r.houseCode} (${r.residentName}) — ${formatINR(amt)}${priorTag}`;
    });
    const priorOnlyLines = housesWithPriorPending
      .filter((item) => item.row.status === 'paid')
      .map(
        (item) =>
          `• ${item.row.houseCode} (${item.row.residentName}) — આગળના બાકી ${formatINR(item.totalPending)}`
      );
    const header = `*${society.name}*\n*${formatMonthLabel(monthKey)}* નો બાકી ફાળો:\n\n`;
    const body = lines.length > 0 ? lines.join('\n') : 'આ મહિનાનો બધો ફાળો જમા થઈ ગયો છે!';
    const priorSection =
      priorOnlyLines.length > 0
        ? `\n\n*આગળના મહિનાનો બાકી ફાળો:*\n${priorOnlyLines.join('\n')}`
        : '';
    const upi = society.upiId ? `\n\nUPI ID: ${society.upiId}` : '';
    return `${header}${body}${priorSection}${upi}`;
  };

  const isMonthEndNow = isMonthEndPeriod();
  const upcomingMonthKey = shiftMonthKey(monthKey, 1);

  const openMonthEndNoticeModal = () => {
    setMonthEndText(society.adminNotice?.trim() || DEFAULT_MONTH_END_NOTICE);
    setMonthEndSearch('');
    setShowMonthEndModal(true);
  };

  const monthEndFinalMessage = useMemo(
    () =>
      buildMonthEndAnnouncementMessage({
        societyName: society.name,
        upcomingMonthKey,
        messageText: monthEndText,
        upiId: society.upiId,
        includeHeaderAndUpi: monthEndIncludeHeader,
      }),
    [society.name, society.upiId, upcomingMonthKey, monthEndText, monthEndIncludeHeader]
  );

  const monthEndFilteredHouses = useMemo(() => {
    const q = monthEndSearch.trim().toLowerCase();
    return houseRows.filter((row) => {
      const h = houses.find((x) => x.houseNumber === row.houseNumber);
      if (h?.isActive === false) return false;
      if (!q) return true;
      return (
        row.houseCode.toLowerCase().includes(q) ||
        row.residentName.toLowerCase().includes(q) ||
        String(row.houseNumber).includes(q)
      );
    });
  }, [houseRows, houses, monthEndSearch]);

  const handleSaveMonthEndNoticeToApp = async () => {
    const clean = monthEndText.trim() || DEFAULT_MONTH_END_NOTICE;
    setSavingMonthEndNotice(true);
    try {
      await updateSocietySettings(userUid, {
        name: society.name,
        defaultMonthlyAmount: society.defaultMonthlyAmount,
        upiId: society.upiId,
        adminNotice: clean,
      });
      onNotify('આ સૂચના એપના મુખ્ય બોર્ડ પર પણ સેવ થઈ ગઈ.');
    } finally {
      setSavingMonthEndNotice(false);
    }
  };

  // Ring math
  const radius = 22;
  const circumference = 2 * Math.PI * radius;
  const strokeDashoffset = circumference - (stats.pct / 100) * circumference;

  return (
    <div className="space-y-6">
      {/* Month Selector & Notice */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 bg-white border border-slate-200 rounded-2xl p-4 sm:p-5">
        <div className="flex items-center justify-between sm:justify-start gap-3">
          <button
            type="button"
            onClick={() => onChangeMonth(shiftMonthKey(monthKey, -1))}
            className="min-h-[44px] min-w-[44px] rounded-xl border border-slate-200 hover:bg-slate-50 flex items-center justify-center text-slate-700 transition-colors cursor-pointer"
            aria-label="પાછલો મહિનો"
          >
            <ChevronLeft className="w-5 h-5" />
          </button>
          <div className="text-center sm:text-left min-w-[140px]">
            <p className="text-xs text-slate-500">પસંદ કરેલ મહિનો</p>
            <h2 className="text-lg font-bold text-slate-900">{formatMonthLabel(monthKey)}</h2>
          </div>
          <button
            type="button"
            onClick={() => onChangeMonth(shiftMonthKey(monthKey, 1))}
            className="min-h-[44px] min-w-[44px] rounded-xl border border-slate-200 hover:bg-slate-50 flex items-center justify-center text-slate-700 transition-colors cursor-pointer"
            aria-label="આગળનો મહિનો"
          >
            <ChevronRight className="w-5 h-5" />
          </button>
        </div>

        {(society.adminNotice || isMonthEndNow) && (
          <div
            className={`text-xs sm:text-sm rounded-xl px-4 py-2.5 max-w-2xl border flex flex-col sm:flex-row sm:items-center justify-between gap-2.5 ${
              isMonthEndNow
                ? 'bg-amber-50/90 border-amber-200 text-amber-950'
                : 'bg-slate-50 border-slate-200 text-slate-700'
            }`}
          >
            <div>
              {isMonthEndNow && (
                <span className="inline-block text-[11px] font-semibold text-amber-800 bg-amber-100 px-2 py-0.5 rounded-md mr-2 mb-1 sm:mb-0">
                  મહિનાના અંતની સૂચના
                </span>
              )}
              <span className="font-semibold text-teal-800">સૂચના: </span>
              <span>{society.adminNotice || DEFAULT_MONTH_END_NOTICE}</span>
            </div>
            {isAdminView && (
              <button
                type="button"
                onClick={openMonthEndNoticeModal}
                className="min-h-[36px] px-3 py-1.5 rounded-lg bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 self-start sm:self-auto cursor-pointer transition-colors"
              >
                <Megaphone className="w-3.5 h-3.5" />
                <span>સભ્યોને મોકલો</span>
              </button>
            )}
          </div>
        )}
      </div>

      {/* 4-Card KPI Strip */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="bg-white border border-slate-200 rounded-2xl p-4 flex items-center justify-between gap-3">
          <div>
            <p className="text-xs text-slate-500">જમા ફાળો (કુલ આવક)</p>
            <p className="text-xl sm:text-2xl font-bold font-mono tabular-nums text-teal-700 mt-1">
              {formatINR(stats.totalCollected + monthExtraTotal)}
            </p>
            <p className="text-xs text-slate-500 mt-0.5 font-mono tabular-nums">
              લક્ષ્યાંક {formatINR(stats.totalExpected)}
              {monthExtraTotal > 0 ? ` · + વધારાનો ${formatINR(monthExtraTotal)}` : ''}
            </p>
          </div>
          <svg className="w-14 h-14 -rotate-90 shrink-0" viewBox="0 0 56 56" aria-hidden="true">
            <circle cx="28" cy="28" r={radius} stroke="#E2E8F0" strokeWidth="5" fill="none" />
            <circle
              cx="28"
              cy="28"
              r={radius}
              stroke="#0F766E"
              strokeWidth="5"
              fill="none"
              strokeLinecap="round"
              strokeDasharray={circumference}
              strokeDashoffset={strokeDashoffset}
            />
          </svg>
        </div>

        <div className="bg-white border border-slate-200 rounded-2xl p-4">
          <p className="text-xs text-slate-500">કુલ ટકાવારી</p>
          <p className="text-xl sm:text-2xl font-bold font-mono tabular-nums text-slate-900 mt-1">
            {stats.pct}%
          </p>
          <p className="text-xs text-slate-500 mt-0.5">૩૦ મકાનમાંથી વસૂલાત</p>
        </div>

        <div className="bg-white border border-slate-200 rounded-2xl p-4">
          <p className="text-xs text-slate-500">ભરાયેલા મકાન</p>
          <p className="text-xl sm:text-2xl font-bold font-mono tabular-nums text-emerald-700 mt-1">
            {stats.paidCount} <span className="text-sm font-normal text-slate-400">/ 30</span>
          </p>
          <p className="text-xs text-emerald-700 mt-0.5">પૂર્ણ ભરાયેલ</p>
        </div>

        <div className="bg-white border border-slate-200 rounded-2xl p-4">
          <p className="text-xs text-slate-500">બાકી મકાન</p>
          <p className="text-xl sm:text-2xl font-bold font-mono tabular-nums text-amber-700 mt-1">
            {stats.pendingCount} <span className="text-sm font-normal text-slate-400">/ 30</span>
          </p>
          <p className="text-xs text-amber-700 mt-0.5">ફાળો લેવાનો બાકી</p>
        </div>
      </div>

      {/* Admin 6-Month Collection Trend Chart (Recharts) */}
      {isAdminView && (
        <SixMonthTrendChart
          monthKey={monthKey}
          currentMonthRegularCollected={stats.totalCollected}
          currentMonthPaidCount={stats.paidCount}
          extraContributions={extraContributions}
        />
      )}

      {/* Filter, Search & Quick Action Toolbar */}
      <div className="space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-xl self-start">
            <button
              type="button"
              onClick={() => setFilter('all')}
              className={`min-h-[40px] px-3.5 py-1.5 rounded-lg text-xs sm:text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                filter === 'all' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              બધા (30)
            </button>
            <button
              type="button"
              onClick={() => setFilter('paid')}
              className={`min-h-[40px] px-3.5 py-1.5 rounded-lg text-xs sm:text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                filter === 'paid' ? 'bg-white text-teal-800 shadow-sm' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              ભરાયેલ ({stats.paidCount})
            </button>
            <button
              type="button"
              onClick={() => setFilter('pending')}
              className={`min-h-[40px] px-3.5 py-1.5 rounded-lg text-xs sm:text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                filter === 'pending' ? 'bg-white text-amber-800 shadow-sm' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              બાકી ({stats.pendingCount})
            </button>
          </div>

          <div className="relative w-full sm:w-72">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="મકાન નંબર, નામ કે રસીદ શોધો..."
              className="w-full min-h-[44px] pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-xl text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-teal-700"
            />
          </div>
        </div>

        {/* Admin-Only Action Strip (Extra Contribution, WhatsApp, Monthly & Annual Excel) */}
        {isAdminView && (
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => openStandaloneExtraModal('extra_falo')}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-1.5 whitespace-nowrap transition-colors cursor-pointer"
            >
              <Plus className="w-4 h-4" />
              <span>વધારાનો ફાળો / બીજી રકમ</span>
            </button>

            <button
              type="button"
              onClick={() => setShowWaModal(true)}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-2 whitespace-nowrap transition-colors cursor-pointer"
            >
              <MessageCircle className="w-4 h-4" />
              <span>બાકીને WhatsApp ({stats.pendingCount})</span>
            </button>

            <button
              type="button"
              onClick={openMonthEndNoticeModal}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-amber-600 hover:bg-amber-700 text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-2 whitespace-nowrap transition-colors cursor-pointer"
            >
              <Megaphone className="w-4 h-4" />
              <span>મહિનાના અંતની માહિતી</span>
            </button>

            <button
              type="button"
              onClick={handleMonthlyExcelDownload}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-white border border-slate-200 hover:bg-slate-50 text-slate-800 text-xs sm:text-sm font-medium inline-flex items-center gap-2 whitespace-nowrap transition-colors cursor-pointer"
            >
              <FileSpreadsheet className="w-4 h-4 text-teal-700" />
              <span>મહિનાની Excel</span>
            </button>

            <button
              type="button"
              onClick={handleAnnualExcelDownload}
              disabled={exportingAnnual}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-white border border-slate-200 hover:bg-slate-50 disabled:opacity-60 text-slate-800 text-xs sm:text-sm font-medium inline-flex items-center gap-2 whitespace-nowrap transition-colors cursor-pointer"
            >
              <FileSpreadsheet className="w-4 h-4 text-teal-700" />
              <span>{exportingAnnual ? 'તૈયાર થાય છે...' : `વાર્ષિક Excel (${selectedYear})`}</span>
            </button>
          </div>
        )}
      </div>

      {/* Personal Prior Pending Dues Alert for Linked Normal User */}
      {!isAdminView && myPriorPending && (
        <div className="bg-rose-50 border border-rose-200 rounded-2xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-start gap-2.5">
            <History className="w-5 h-5 text-rose-700 shrink-0 mt-0.5" />
            <div>
              <p className="text-sm font-bold text-rose-900">
                તમારા {formatHouseCode(linkedHouseNumber)} નો આગળના મહિનાનો ફાળો બાકી છે:{' '}
                <span className="font-mono tabular-nums">{formatINR(myPriorPending.totalPending)}</span>
              </p>
              <p className="text-xs text-rose-800 mt-0.5">
                બાકી મહિના:{' '}
                {myPriorPending.months
                  .map((m) => `${formatMonthLabel(m.monthKey)} (${formatINR(m.pendingAmount)})`)
                  .join(', ')}
              </p>
            </div>
          </div>
          <div className="flex flex-wrap gap-1.5 shrink-0">
            {myPriorPending.months.map((m) => (
              <button
                key={m.monthKey}
                type="button"
                onClick={() => onChangeMonth(m.monthKey)}
                className="min-h-[36px] px-3 py-1.5 rounded-xl bg-rose-700 hover:bg-rose-800 text-white text-xs font-semibold cursor-pointer"
              >
                {formatMonthLabel(m.monthKey)} ભરો
              </button>
            ))}
          </div>
        </div>
      )}

      {/* Society-Wide Previous Months Pending Summary Banner */}
      {housesWithPriorPending.length > 0 && (
        <section className="bg-amber-50/70 border border-amber-200 rounded-2xl overflow-hidden">
          <button
            type="button"
            onClick={() => setShowPriorPendingPanel((prev) => !prev)}
            className="w-full px-4 sm:px-5 py-3.5 flex items-center justify-between gap-3 text-left hover:bg-amber-50 transition-colors cursor-pointer"
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-amber-100 text-amber-800 flex items-center justify-center shrink-0">
                <History className="w-4 h-4" />
              </div>
              <div className="min-w-0">
                <p className="text-xs sm:text-sm font-bold text-amber-950 truncate">
                  આગળના મહિનાનો બાકી ફાળો · {housesWithPriorPending.length} મકાન ·{' '}
                  <span className="font-mono tabular-nums">{formatINR(totalPriorPendingAmount)}</span>
                </p>
                <p className="text-[11px] sm:text-xs text-amber-800 truncate">
                  પાછલા મહિનાઓનો બાકી હિસાબ જોવા અથવા સીધો તે મહિનામાં જવા અહીં ક્લિક કરો
                </p>
              </div>
            </div>
            <span className="inline-flex items-center gap-1 text-xs font-semibold text-amber-900 shrink-0 bg-white/80 border border-amber-200 px-2.5 py-1.5 rounded-xl">
              <span>{showPriorPendingPanel ? 'છુપાવો' : 'વિગત જુઓ'}</span>
              {showPriorPendingPanel ? (
                <ChevronUp className="w-4 h-4" />
              ) : (
                <ChevronDown className="w-4 h-4" />
              )}
            </span>
          </button>

          {showPriorPendingPanel && (
            <div className="border-t border-amber-200 bg-white divide-y divide-slate-100 max-h-80 overflow-y-auto">
              {housesWithPriorPending.map(({ row, totalPending, months }) => {
                const hId = formatHouseId(row.houseNumber);
                const savedPhone = isAdminView ? houseContacts[hId]?.phone || '' : '';
                const curPending = Math.max(0, row.expectedAmount - row.paidAmount);
                const waPriorUrl = buildWhatsAppUrl(
                  savedPhone,
                  buildPendingReminderMessage({
                    societyName: society.name,
                    houseNumber: row.houseNumber,
                    residentName: row.residentName,
                    monthKey,
                    pendingAmount: curPending,
                    upiId: society.upiId,
                    priorDues: months,
                  })
                );

                return (
                  <div
                    key={hId}
                    className="px-4 sm:px-5 py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5"
                  >
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-slate-900">
                        {row.houseCode} · {row.residentName}
                        <span className="ml-2 text-xs font-mono font-bold text-rose-700 tabular-nums">
                          આગળના બાકી: {formatINR(totalPending)}
                        </span>
                      </p>
                      <div className="flex flex-wrap gap-1.5 mt-1.5">
                        {months.map((m) => (
                          <button
                            key={m.monthKey}
                            type="button"
                            onClick={() => onChangeMonth(m.monthKey)}
                            className="px-2.5 py-1 rounded-lg bg-amber-50 hover:bg-amber-100 border border-amber-200 text-[11px] font-medium text-amber-900 cursor-pointer"
                            title={`${formatMonthLabel(m.monthKey)} ખોલો`}
                          >
                            {formatMonthLabel(m.monthKey)}: {formatINR(m.pendingAmount)} →
                          </button>
                        ))}
                      </div>
                    </div>

                    {isAdminView && (
                      <a
                        href={waPriorUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="min-h-[36px] px-3 py-1.5 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 self-start sm:self-center"
                      >
                        <MessageCircle className="w-3.5 h-3.5" />
                        <span>WhatsApp</span>
                      </a>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </section>
      )}

      {/* 30 Houses Interactive Grid / List */}
      {filteredRows.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-2xl p-8 text-center text-sm text-slate-500">
          શોધ મુજબ કોઈ મકાન મળ્યું નથી.
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
          {filteredRows.map((row) => {
            const isMine = !isAdminView && linkedHouseNumber === row.houseNumber;
            const isPaid = row.status === 'paid';
            const isPartial = row.status === 'partial';
            const houseId = formatHouseId(row.houseNumber);
            const savedPhone = isAdminView ? houseContacts[houseId]?.phone || '' : '';
            const pendingAmt = Math.max(0, row.expectedAmount - row.paidAmount);
            const priorDue = priorPendingByHouseId[houseId];
            const waUrl = buildWhatsAppUrl(
              savedPhone,
              buildPendingReminderMessage({
                societyName: society.name,
                houseNumber: row.houseNumber,
                residentName: row.residentName,
                monthKey,
                pendingAmount: pendingAmt,
                upiId: society.upiId,
                priorDues: priorDue?.months,
              })
            );

            return (
              <div
                key={row.houseNumber}
                className={`w-full bg-white border rounded-2xl p-3.5 min-h-[76px] flex items-center justify-between gap-2 transition-colors ${
                  isMine
                    ? 'border-teal-600 ring-1 ring-teal-600/20'
                    : priorDue
                    ? 'border-amber-300/80 hover:border-amber-400'
                    : 'border-slate-200 hover:border-slate-300'
                }`}
              >
                <button
                  type="button"
                  onClick={() => (isAdminView ? openAdminEdit(row) : openUserRowAction(row))}
                  className="flex-1 min-w-0 text-left flex items-center gap-3 cursor-pointer py-0.5"
                >
                  <div
                    className={`w-11 h-11 rounded-xl font-mono font-semibold text-sm flex items-center justify-center shrink-0 ${
                      isPaid
                        ? 'bg-emerald-50 text-emerald-800'
                        : isPartial
                        ? 'bg-sky-50 text-sky-800'
                        : 'bg-amber-50 text-amber-800'
                    }`}
                  >
                    {String(row.houseNumber).padStart(2, '0')}
                  </div>
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-900 truncate">
                      {row.residentName}
                      {isMine && <span className="text-teal-700 font-medium"> · તમારું મકાન</span>}
                    </p>
                    <div className="flex items-center gap-1.5 text-xs text-slate-500 mt-0.5 truncate">
                      <span>{row.houseCode}</span>
                      <span aria-hidden="true">·</span>
                      <span className="font-mono tabular-nums font-medium text-slate-700">
                        {isPaid || isPartial ? formatINR(row.paidAmount) : formatINR(row.expectedAmount)}
                      </span>
                      {row.paymentMode !== 'none' && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span>{PAYMENT_MODE_LABELS[row.paymentMode]}</span>
                        </>
                      )}
                      {row.receiptNo && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono text-teal-800 truncate">{row.receiptNo}</span>
                        </>
                      )}
                      {(extraByHouseNum[row.houseNumber] || 0) > 0 && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono text-teal-700 font-medium shrink-0">
                            +{formatINR(extraByHouseNum[row.houseNumber])} વધારાનો
                          </span>
                        </>
                      )}
                    </div>
                    {priorDue && (
                      <p className="text-[11px] font-semibold text-rose-700 mt-1 truncate font-mono tabular-nums">
                        આગળના બાકી: {formatINR(priorDue.totalPending)} (
                        {priorDue.months.length === 1
                          ? formatMonthLabel(priorDue.months[0].monthKey)
                          : `${priorDue.months.length} માસ`}
                        )
                      </p>
                    )}
                  </div>
                </button>

                <div className="shrink-0 flex items-center gap-1.5">
                  {isPaid ? (
                    <>
                      <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700">
                        <CheckCircle2 className="w-4 h-4" />
                        <span className="hidden sm:inline">{STATUS_LABELS.paid}</span>
                      </span>
                      {isAdminView && priorDue && (
                        <a
                          href={waUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="min-h-[40px] min-w-[40px] rounded-xl bg-amber-50 hover:bg-amber-100 text-amber-800 flex items-center justify-center transition-colors"
                          title="આગળના બાકી માટે WhatsApp મોકલો"
                          aria-label={`${row.houseCode} ને આગળના બાકી માટે WhatsApp મોકલો`}
                        >
                          <MessageCircle className="w-4 h-4" />
                        </a>
                      )}
                      <button
                        type="button"
                        onClick={() => openReceiptForRow(row)}
                        className="min-h-[40px] min-w-[40px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 flex items-center justify-center cursor-pointer"
                        title="રસીદ જુઓ"
                        aria-label="રસીદ જુઓ"
                      >
                        <FileText className="w-4 h-4" />
                      </button>
                    </>
                  ) : (
                    <>
                      <span
                        className={`inline-flex items-center gap-1 text-xs font-semibold ${
                          isPartial ? 'text-sky-700' : 'text-amber-700'
                        }`}
                      >
                        {isPartial ? <Clock className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
                        <span className="hidden sm:inline">
                          {isPartial ? STATUS_LABELS.partial : STATUS_LABELS.pending}
                        </span>
                      </span>
                      {isAdminView && (
                        <a
                          href={waUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="min-h-[40px] min-w-[40px] rounded-xl bg-emerald-50 hover:bg-emerald-100 text-emerald-700 flex items-center justify-center transition-colors"
                          title="WhatsApp રિમાઇન્ડર મોકલો"
                          aria-label={`${row.houseCode} ને WhatsApp રિમાઇન્ડર મોકલો`}
                        >
                          <MessageCircle className="w-4 h-4" />
                        </a>
                      )}
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Extra Falo & Other Custom Amounts Section */}
      {(monthExtras.length > 0 || isAdminView) && (
        <section className="bg-white border border-slate-200 rounded-2xl overflow-hidden">
          <div className="px-4 sm:px-6 py-4 border-b border-slate-100 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h3 className="text-sm sm:text-base font-bold text-slate-900">
                વધારાનો ફાળો અને અન્ય રકમ ({monthExtras.length})
              </h3>
              <p className="text-xs text-slate-500 mt-0.5 font-mono tabular-nums">
                {formatMonthLabel(monthKey)} નો કુલ વધારાનો / અન્ય જમા: {formatINR(monthExtraTotal)}
              </p>
            </div>
            {isAdminView && (
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => openStandaloneExtraModal('extra_falo')}
                  className="min-h-[40px] px-3 py-1.5 rounded-xl border border-teal-700 text-teal-800 hover:bg-teal-50 text-xs font-semibold inline-flex items-center gap-1 cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>વધારાનો ફાળો</span>
                </button>
                <button
                  type="button"
                  onClick={() => openStandaloneExtraModal('other_amount')}
                  className="min-h-[40px] px-3 py-1.5 rounded-xl border border-slate-200 text-slate-700 hover:bg-slate-50 text-xs font-semibold inline-flex items-center gap-1 cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>બીજી રકમ</span>
                </button>
              </div>
            )}
          </div>

          {monthExtras.length === 0 ? (
            <div className="p-6 text-center text-xs sm:text-sm text-slate-500">
              આ મહિનામાં કોઈ વધારાનો ફાળો કે અન્ય રકમ નોંધાયેલ નથી.
            </div>
          ) : (
            <>
              {monthExtraBreakdown.length > 0 && (
                <div className="px-4 sm:px-6 py-3 bg-slate-50/70 border-b border-slate-100 flex flex-wrap items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setExtraTitleFilter('all')}
                    className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                      extraTitleFilter === 'all'
                        ? 'bg-teal-700 text-white border-teal-700'
                        : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                    }`}
                  >
                    બધા ({monthExtras.length}) · {formatINR(monthExtraTotal)}
                  </button>
                  {monthExtraBreakdown.map((grp) => (
                    <button
                      key={grp.title}
                      type="button"
                      onClick={() =>
                        setExtraTitleFilter((prev) => (prev === grp.title ? 'all' : grp.title))
                      }
                      className={`px-3 py-1.5 rounded-xl text-xs font-medium border transition-colors cursor-pointer ${
                        extraTitleFilter === grp.title
                          ? 'bg-amber-600 text-white border-amber-600'
                          : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                      }`}
                    >
                      {grp.title} ({grp.count}) · {formatINR(grp.total)}
                    </button>
                  ))}
                </div>
              )}
              <div className="divide-y divide-slate-100">
                {filteredMonthExtras.map((ex) => (
                <div
                  key={ex.entryId}
                  className="px-4 sm:px-6 py-3.5 flex items-center justify-between gap-3"
                >
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-900 truncate">
                      {ex.title} · {ex.contributorName}
                    </p>
                    <p className="text-xs text-slate-500 mt-0.5 truncate">
                      <span>{EXTRA_ENTRY_TYPE_LABELS[ex.entryType]}</span>
                      <span aria-hidden="true"> · </span>
                      <span>{ex.houseNumber > 0 ? formatHouseCode(ex.houseNumber) : 'અન્ય / સામાન્ય'}</span>
                      <span aria-hidden="true"> · </span>
                      <span>{PAYMENT_MODE_LABELS[ex.paymentMode]}</span>
                      {ex.receiptNo && (
                        <>
                          <span aria-hidden="true"> · </span>
                          <span className="font-mono text-teal-800">{ex.receiptNo}</span>
                        </>
                      )}
                      {ex.entryDate && (
                        <>
                          <span aria-hidden="true"> · </span>
                          <span className="font-mono tabular-nums">{ex.entryDate}</span>
                        </>
                      )}
                    </p>
                  </div>

                  <div className="shrink-0 flex items-center gap-2">
                    <span className="text-sm sm:text-base font-bold font-mono tabular-nums text-teal-700">
                      {formatINR(ex.amount)}
                    </span>
                    <button
                      type="button"
                      onClick={() => openReceiptForExtra(ex)}
                      className="min-h-[40px] min-w-[40px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 flex items-center justify-center cursor-pointer"
                      title="રસીદ જુઓ"
                      aria-label="વધારાની રસીદ જુઓ"
                    >
                      <FileText className="w-4 h-4" />
                    </button>
                    {isAdminView && (
                      <button
                        type="button"
                        onClick={() => handleDeleteExtra(ex.entryId)}
                        className="min-h-[40px] min-w-[40px] rounded-xl text-slate-400 hover:text-red-700 hover:bg-red-50 flex items-center justify-center transition-colors cursor-pointer"
                        title="એન્ટ્રી કાઢી નાખો"
                        aria-label="એન્ટ્રી કાઢી નાખો"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                </div>
              ))}
              </div>
            </>
          )}
        </section>
      )}

      {/* Admin Payment & Receipt Entry Bottom Sheet / Modal */}
      {isAdminView && editingHouseNum !== null && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-md max-h-[92vh] overflow-y-auto shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100">
              <div>
                <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)}</p>
                <h3 className="text-base font-bold text-slate-900">
                  {formatHouseCode(editingHouseNum)} — ફાળો અને રસીદ નોંધો
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setEditingHouseNum(null)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
                aria-label="બંધ કરો"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleAdminSavePayment} className="p-6 space-y-4">
              {priorPendingByHouseId[formatHouseId(editingHouseNum)] && (
                <div className="bg-rose-50 border border-rose-200 rounded-2xl p-3.5 space-y-2">
                  <p className="text-xs font-bold text-rose-900">
                    આ મકાનનો આગળના મહિનાનો ફાળો બાકી છે:{' '}
                    <span className="font-mono tabular-nums">
                      {formatINR(priorPendingByHouseId[formatHouseId(editingHouseNum)].totalPending)}
                    </span>
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {priorPendingByHouseId[formatHouseId(editingHouseNum)].months.map((due) => (
                      <button
                        key={due.monthKey}
                        type="button"
                        onClick={() => {
                          setEditingHouseNum(null);
                          onChangeMonth(due.monthKey);
                        }}
                        className="px-2.5 py-1 rounded-lg bg-white hover:bg-rose-100 border border-rose-200 text-[11px] font-semibold text-rose-800 cursor-pointer"
                      >
                        {formatMonthLabel(due.monthKey)} ({formatINR(due.pendingAmount)}) ખોલો →
                      </button>
                    ))}
                  </div>
                </div>
              )}

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">સ્થિતિ પસંદ કરો</label>
                <div className="grid grid-cols-3 gap-2">
                  {(['paid', 'partial', 'pending'] as PaymentStatus[]).map((st) => (
                    <button
                      key={st}
                      type="button"
                      onClick={() => {
                        setFormStatus(st);
                        if (st === 'paid') {
                          setFormPaidAmount(formExpectedAmount);
                          if (!formReceiptNo && editingHouseNum) {
                            setFormReceiptNo(suggestReceiptNo(editingHouseNum));
                          }
                        }
                        if (st === 'pending') setFormPaidAmount('0');
                      }}
                      className={`min-h-[44px] rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                        formStatus === st
                          ? 'bg-teal-700 text-white border-teal-700'
                          : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-50'
                      }`}
                    >
                      {STATUS_LABELS[st]}
                    </button>
                  ))}
                </div>
              </div>

              {/* Multi-Month Advance Payment Selector */}
              {formStatus !== 'pending' && (
                <div className="bg-slate-50 border border-slate-200 rounded-2xl p-3.5 space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <label className="text-xs font-semibold text-slate-800">
                      કેટલા મહિનાનો ફાળો?
                    </label>
                    <div className="flex items-center gap-1.5">
                      <input
                        type="number"
                        min={1}
                        max={12}
                        value={formMonthCount}
                        onChange={(e) => {
                          const val = Math.max(1, Math.min(12, Number(e.target.value) || 1));
                          setFormMonthCount(val);
                        }}
                        aria-label="મહિનાની સંખ્યા"
                        className="w-14 min-h-[34px] px-2 py-1 rounded-lg border border-slate-300 bg-white text-xs font-mono text-center"
                      />
                      <span className="text-xs text-slate-600">મહિના</span>
                    </div>
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {[1, 2, 3, 6, 12].map((cnt) => (
                      <button
                        key={cnt}
                        type="button"
                        onClick={() => setFormMonthCount(cnt)}
                        className={`px-2.5 py-1.5 rounded-lg text-xs font-medium border cursor-pointer ${
                          formMonthCount === cnt
                            ? 'bg-teal-700 text-white border-teal-700'
                            : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                        }`}
                      >
                        {cnt} મહિના
                      </button>
                    ))}
                  </div>
                  {formMonthCount > 1 && (
                    <div className="pt-1 border-t border-slate-200 flex flex-wrap items-center justify-between gap-2 text-xs">
                      <span className="text-slate-600">
                        {formatMonthLabel(formStartMonthKey)} થી{' '}
                        {formatMonthLabel(shiftMonthKey(formStartMonthKey, formMonthCount - 1))}
                      </span>
                      <span className="font-mono tabular-nums font-bold text-teal-800">
                        કુલ: {formatINR((Number(formPaidAmount) || 0) * formMonthCount)}
                      </span>
                    </div>
                  )}
                </div>
              )}

              {/* Quick Amount Presets */}
              {formStatus !== 'pending' && (
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    ઝડપી રકમ પસંદગી {formMonthCount > 1 ? '(પ્રતિ મહિનો)' : ''}
                  </label>
                  <div className="flex flex-wrap gap-1.5">
                    {Array.from(
                      new Set([formExpectedAmount, '500', '1000', '1500', '2000'])
                    )
                      .filter((v) => Number(v) > 0)
                      .map((amt) => (
                        <button
                          key={amt}
                          type="button"
                          onClick={() => {
                            setFormPaidAmount(amt);
                            setFormExpectedAmount((prev) => (Number(amt) > Number(prev) ? amt : prev));
                            if (!formReceiptNo && editingHouseNum) {
                              setFormReceiptNo(suggestReceiptNo(editingHouseNum));
                            }
                          }}
                          className={`px-3 py-1.5 rounded-lg text-xs font-mono font-medium border cursor-pointer ${
                            formPaidAmount === amt
                              ? 'bg-teal-700 text-white border-teal-700'
                              : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                          }`}
                        >
                          ₹{amt}
                        </button>
                      ))}
                  </div>
                </div>
              )}

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">
                    {formMonthCount > 1 ? 'મહિના દીઠ નક્કી (₹)' : 'નક્કી ફાળો (₹)'}
                  </label>
                  <input
                    type="number"
                    min={0}
                    max={100000}
                    required
                    value={formExpectedAmount}
                    onChange={(e) => setFormExpectedAmount(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">
                    {formMonthCount > 1 ? 'મહિના દીઠ ભરેલ (₹)' : 'ભરેલ રકમ (₹)'}
                  </label>
                  <input
                    type="number"
                    min={0}
                    max={100000}
                    required
                    disabled={formStatus === 'pending'}
                    value={formPaidAmount}
                    onChange={(e) => setFormPaidAmount(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums disabled:bg-slate-100"
                  />
                </div>
              </div>

              {formStatus !== 'pending' && (
                <>
                  <div>
                    <div className="flex items-center justify-between mb-1">
                      <label className="block text-xs font-medium text-slate-600">
                        રસીદ નંબર (Receipt No.)
                      </label>
                      <button
                        type="button"
                        onClick={() => editingHouseNum && setFormReceiptNo(suggestReceiptNo(editingHouseNum))}
                        className="text-[11px] font-medium text-teal-700 hover:underline cursor-pointer"
                      >
                        ઓટો નંબર ભરો
                      </button>
                    </div>
                    <input
                      type="text"
                      maxLength={SCHEMA_LIMITS.RECEIPT_NO_MAX}
                      value={formReceiptNo}
                      onChange={(e) => setFormReceiptNo(e.target.value)}
                      placeholder="દા.ત. 101 અથવા RCP-202611-01"
                      className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label className="block text-xs font-medium text-slate-600 mb-1">માધ્યમ</label>
                      <select
                        value={formMode}
                        onChange={(e) => setFormMode(e.target.value as PaymentMode)}
                        className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                      >
                        <option value="cash">રોકડ (Cash)</option>
                        <option value="upi">UPI / GPay</option>
                        <option value="bank">બેંક ટ્રાન્સફર</option>
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-600 mb-1">તારીખ</label>
                      <input
                        type="date"
                        value={formDate}
                        onChange={(e) => setFormDate(e.target.value)}
                        className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                      />
                    </div>
                  </div>
                </>
              )}

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  રસીદ / ચુકવણી નોંધ (UTR / બુક પેજ નં.)
                </label>
                <input
                  type="text"
                  maxLength={200}
                  value={formNote}
                  onChange={(e) => setFormNote(e.target.value)}
                  placeholder="દા.ત. GPay Ref #1234 અથવા બુક નં. 5"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              {formStatus !== 'pending' && (
                <div className="border border-slate-200 rounded-2xl p-3.5 bg-slate-50/70 space-y-3">
                  <label className="flex items-center justify-between gap-3 cursor-pointer">
                    <span className="text-xs font-semibold text-slate-800">
                      આ સાથે વધારાનો ફાળો / બીજી રકમ પણ ઉમેરવી છે?
                    </span>
                    <input
                      type="checkbox"
                      checked={formAddExtra}
                      onChange={(e) => setFormAddExtra(e.target.checked)}
                      className="w-4 h-4 accent-teal-700"
                    />
                  </label>

                  {formAddExtra && (
                    <div className="space-y-3 pt-1">
                      <div className="grid grid-cols-2 gap-2">
                        {(['extra_falo', 'other_amount'] as ExtraEntryType[]).map((et) => (
                          <button
                            key={et}
                            type="button"
                            onClick={() => {
                              setFormExtraType(et);
                              setFormExtraTitle(
                                et === 'extra_falo' ? 'વધારાનો ફાળો' : 'બીજી / અન્ય રકમ'
                              );
                            }}
                            className={`min-h-[38px] px-2.5 py-1.5 rounded-xl text-xs font-semibold border cursor-pointer ${
                              formExtraType === et
                                ? 'bg-teal-700 text-white border-teal-700'
                                : 'bg-white text-slate-700 border-slate-200'
                            }`}
                          >
                            {EXTRA_ENTRY_TYPE_LABELS[et]}
                          </button>
                        ))}
                      </div>
                      <div className="grid grid-cols-2 gap-2.5">
                        <div>
                          <label className="block text-[11px] font-medium text-slate-600 mb-1">
                            વિગત / નામ
                          </label>
                          <input
                            type="text"
                            maxLength={SCHEMA_LIMITS.EXPENSE_TITLE_MAX}
                            value={formExtraTitle}
                            onChange={(e) => setFormExtraTitle(e.target.value)}
                            placeholder="દા.ત. નવરાત્રી ઉત્સવ"
                            className="w-full min-h-[40px] px-3 py-1.5 rounded-xl border border-slate-300 text-xs bg-white"
                          />
                        </div>
                        <div>
                          <label className="block text-[11px] font-medium text-slate-600 mb-1">
                            વધારાની રકમ (₹)
                          </label>
                          <input
                            type="number"
                            min={1}
                            max={SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX}
                            value={formExtraAmount}
                            onChange={(e) => setFormExtraAmount(e.target.value)}
                            placeholder="દા.ત. 500"
                            className="w-full min-h-[40px] px-3 py-1.5 rounded-xl border border-slate-300 text-xs font-mono tabular-nums bg-white"
                          />
                        </div>
                      </div>
                      <div className="space-y-2">
                        <div className="flex flex-wrap gap-1.5">
                          {availableExtraTitles.map((chip) => (
                            <button
                              key={chip}
                              type="button"
                              onClick={() => setFormExtraTitle(chip)}
                              className={`px-2 py-1 rounded-lg text-[11px] font-medium border cursor-pointer ${
                                formExtraTitle === chip
                                  ? 'bg-teal-700 text-white border-teal-700'
                                  : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                              }`}
                            >
                              {chip}
                            </button>
                          ))}
                        </div>
                        <div className="flex items-center gap-1.5">
                          <input
                            type="text"
                            maxLength={SCHEMA_LIMITS.EXPENSE_TITLE_MAX}
                            value={inlineNewDynamicTitle}
                            onChange={(e) => setInlineNewDynamicTitle(e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter') {
                                e.preventDefault();
                                handleAddDynamicExtraTitle(inlineNewDynamicTitle, 'inline');
                              }
                            }}
                            placeholder="+ નવો પ્રકાર ઉમેરો (દા.ત. નવરાત્રી ઉત્સવ)"
                            className="flex-1 min-h-[36px] px-2.5 py-1 rounded-lg border border-slate-300 bg-white text-[11px]"
                          />
                          <button
                            type="button"
                            onClick={() => handleAddDynamicExtraTitle(inlineNewDynamicTitle, 'inline')}
                            className="min-h-[36px] px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-[11px] font-semibold shrink-0 cursor-pointer"
                          >
                            ઉમેરો
                          </button>
                        </div>
                      </div>
                      <div className="flex flex-wrap gap-1.5">
                        {['500', '1000', '2000', '5000'].map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => setFormExtraAmount(preset)}
                            className={`px-2.5 py-1 rounded-lg text-[11px] font-mono border cursor-pointer ${
                              formExtraAmount === preset
                                ? 'bg-teal-700 text-white border-teal-700'
                                : 'bg-white text-slate-700 border-slate-200'
                            }`}
                          >
                            +₹{preset}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              )}

              <div className="flex items-center gap-2.5 pt-2">
                <button
                  type="submit"
                  disabled={saving}
                  className="flex-1 min-h-[48px] px-4 py-2.5 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 transition-colors cursor-pointer"
                >
                  <Check className="w-4 h-4" />
                  <span>
                    {saving
                      ? 'સેવ થઈ રહ્યું છે...'
                      : formStatus !== 'pending' && formMonthCount > 1
                      ? `${formMonthCount} મહિના (${formatINR((Number(formPaidAmount) || 0) * formMonthCount)}) સેવ કરો`
                      : 'સેવ અને રસીદ અપડેટ કરો'}
                  </span>
                </button>
                {contributionsByHouseId[formatHouseId(editingHouseNum)] &&
                  contributionsByHouseId[formatHouseId(editingHouseNum)].status !== 'pending' && (
                    <button
                      type="button"
                      onClick={() => {
                        const c = contributionsByHouseId[formatHouseId(editingHouseNum)];
                        const hId = formatHouseId(editingHouseNum);
                        setEditingHouseNum(null);
                        setReceiptView({
                          societyName: society.name,
                          houseNumber: c.houseNumber,
                          houseCode: formatHouseCode(c.houseNumber),
                          residentName: c.residentName,
                          monthKey: c.monthKey,
                          paidAmount: c.paidAmount,
                          paymentMode: c.paymentMode,
                          paidDate: c.paidDate,
                          receiptNo: c.receiptNo,
                          note: c.note,
                          phone: houseContacts[hId]?.phone || '',
                        });
                      }}
                      className="min-h-[48px] px-4 py-2.5 rounded-xl border border-slate-200 text-slate-700 hover:bg-slate-50 text-sm font-medium inline-flex items-center gap-1.5 cursor-pointer"
                    >
                      <FileText className="w-4 h-4" />
                      રસીદ
                    </button>
                  )}
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Admin WhatsApp Pending Reminders Modal */}
      {isAdminView && showWaModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100 shrink-0">
              <div>
                <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)}</p>
                <h3 className="text-base font-bold text-slate-900">
                  બાકી મકાનોને WhatsApp રિમાઇન્ડર ({pendingRows.length})
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setShowWaModal(false)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
                aria-label="બંધ કરો"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-4 sm:p-6 overflow-y-auto space-y-4">
              {/* Group broadcast bar */}
              <div className="bg-slate-50 border border-slate-200 rounded-2xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <p className="text-sm font-semibold text-slate-900">સોસાયટી WhatsApp ગ્રુપ માટે યાદી</p>
                  <p className="text-xs text-slate-500 mt-0.5">
                    તમામ બાકી મકાનોની એકસાથે યાદી કોપી કરો અથવા ગ્રુપમાં શેર કરો.
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard.writeText(buildGroupBroadcastText());
                      onNotify('બાકી મકાનોની યાદી કોપી થઈ ગઈ.');
                    }}
                    className="min-h-[40px] px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-100 text-xs font-semibold text-slate-700 inline-flex items-center gap-1.5 cursor-pointer"
                  >
                    <Copy className="w-3.5 h-3.5" />
                    કોપી કરો
                  </button>
                  <a
                    href={buildWhatsAppUrl('', buildGroupBroadcastText())}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="min-h-[40px] px-3.5 py-2 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5"
                  >
                    <MessageCircle className="w-3.5 h-3.5" />
                    ગ્રુપમાં મોકલો
                  </a>
                </div>
              </div>

              {pendingRows.length === 0 ? (
                <div className="py-8 text-center text-sm text-emerald-700 font-medium">
                  આ મહિનામાં બધા ૩૦ મકાનોનો ફાળો જમા થઈ ગયો છે!
                </div>
              ) : (
                <div className="divide-y divide-slate-100 border border-slate-200 rounded-2xl">
                  {pendingRows.map((row) => {
                    const houseId = formatHouseId(row.houseNumber);
                    const savedPhone = houseContacts[houseId]?.phone || '';
                    const draftPhone = inlinePhones[houseId] ?? savedPhone;
                    const pendingAmt = Math.max(0, row.expectedAmount - row.paidAmount);
                    const priorDue = priorPendingByHouseId[houseId];
                    const msg = buildPendingReminderMessage({
                      societyName: society.name,
                      houseNumber: row.houseNumber,
                      residentName: row.residentName,
                      monthKey,
                      pendingAmount: pendingAmt,
                      upiId: society.upiId,
                      priorDues: priorDue?.months,
                    });
                    const waUrl = buildWhatsAppUrl(draftPhone, msg);

                    return (
                      <div
                        key={houseId}
                        className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                      >
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-slate-900">
                            {row.houseCode} · {row.residentName}
                          </p>
                          <p className="text-xs text-amber-700 font-mono tabular-nums mt-0.5">
                            બાકી રકમ: {formatINR(pendingAmt)}
                          </p>
                          {priorDue && (
                            <p className="text-[11px] text-rose-700 font-mono tabular-nums mt-0.5">
                              + આગળના બાકી: {formatINR(priorDue.totalPending)} (
                              {priorDue.months.map((m) => formatMonthLabel(m.monthKey)).join(', ')})
                            </p>
                          )}
                        </div>

                        <div className="flex flex-wrap items-center gap-2">
                          <div className="flex items-center gap-1.5">
                            <input
                              type="tel"
                              maxLength={20}
                              value={draftPhone}
                              onChange={(e) =>
                                setInlinePhones((prev) => ({ ...prev, [houseId]: e.target.value }))
                              }
                              placeholder="મોબાઇલ નં."
                              className="w-32 min-h-[40px] px-2.5 py-1.5 rounded-xl border border-slate-300 text-xs font-mono"
                            />
                            {draftPhone !== savedPhone && (
                              <button
                                type="button"
                                disabled={savingPhoneId === houseId}
                                onClick={() => handleSaveInlinePhone(row.houseNumber)}
                                className="min-h-[40px] px-2.5 py-1.5 rounded-xl bg-slate-900 text-white text-xs font-medium cursor-pointer"
                              >
                                {savingPhoneId === houseId ? '...' : 'સેવ'}
                              </button>
                            )}
                          </div>

                          <a
                            href={waUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="min-h-[40px] px-3.5 py-2 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 shrink-0"
                          >
                            <MessageCircle className="w-3.5 h-3.5" />
                            <span>WhatsApp</span>
                          </a>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {housesWithPriorPending.some((item) => item.row.status === 'paid') && (
                <div className="space-y-2 pt-2">
                  <h4 className="text-xs font-bold text-rose-800">
                    આ મહિનો ભરેલ પરંતુ આગળના મહિનાનો ફાળો બાકી હોય તેવા મકાનો
                  </h4>
                  <div className="divide-y divide-slate-100 border border-rose-200 rounded-2xl bg-rose-50/30">
                    {housesWithPriorPending
                      .filter((item) => item.row.status === 'paid')
                      .map(({ row, totalPending, months }) => {
                        const houseId = formatHouseId(row.houseNumber);
                        const savedPhone = houseContacts[houseId]?.phone || '';
                        const draftPhone = inlinePhones[houseId] ?? savedPhone;
                        const msg = buildPendingReminderMessage({
                          societyName: society.name,
                          houseNumber: row.houseNumber,
                          residentName: row.residentName,
                          monthKey,
                          pendingAmount: 0,
                          upiId: society.upiId,
                          priorDues: months,
                        });
                        const waUrl = buildWhatsAppUrl(draftPhone, msg);

                        return (
                          <div
                            key={houseId}
                            className="p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5"
                          >
                            <div className="min-w-0">
                              <p className="text-sm font-semibold text-slate-900">
                                {row.houseCode} · {row.residentName}
                              </p>
                              <p className="text-xs text-rose-700 font-mono tabular-nums mt-0.5">
                                આગળના બાકી: {formatINR(totalPending)} (
                                {months.map((m) => formatMonthLabel(m.monthKey)).join(', ')})
                              </p>
                            </div>
                            <a
                              href={waUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="min-h-[38px] px-3.5 py-1.5 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 self-start sm:self-center"
                            >
                              <MessageCircle className="w-3.5 h-3.5" />
                              <span>WhatsApp</span>
                            </a>
                          </div>
                        );
                      })}
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Normal User Payment Request Modal */}
      {!isAdminView && requestHouseNum !== null && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-md max-h-[90vh] overflow-y-auto shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100">
              <div>
                <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)}</p>
                <h3 className="text-base font-bold text-slate-900">
                  {formatHouseCode(requestHouseNum)} — ફાળો ભર્યાની જાણ કરો
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setRequestHouseNum(null)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
                aria-label="બંધ કરો"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSubmitUserRequest} className="p-6 space-y-4">
              {society.upiId && (
                <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-xs text-slate-500">સોસાયટી UPI ID</p>
                    <p className="text-sm font-mono font-semibold text-slate-900 truncate">{society.upiId}</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard.writeText(society.upiId);
                      onNotify('UPI ID કોપી થઈ ગયો.');
                    }}
                    className="min-h-[40px] px-3 py-1.5 rounded-lg bg-white border border-slate-200 text-xs font-medium text-slate-700 hover:bg-slate-100 shrink-0 cursor-pointer"
                  >
                    કોપી કરો
                  </button>
                </div>
              )}

              <div className="bg-slate-50 border border-slate-200 rounded-2xl p-3.5 space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <label className="text-xs font-semibold text-slate-800">
                    કેટલા મહિનાનો ફાળો આપવો છે?
                  </label>
                  <div className="flex items-center gap-1.5">
                    <input
                      type="number"
                      min={1}
                      max={12}
                      value={reqMonthCount}
                      onChange={(e) => {
                        const val = Math.max(1, Math.min(12, Number(e.target.value) || 1));
                        setReqMonthCount(val);
                        setReqAmount(String(reqUnitAmount * val));
                      }}
                      aria-label="મહિનાની સંખ્યા"
                      className="w-14 min-h-[34px] px-2 py-1 rounded-lg border border-slate-300 bg-white text-xs font-mono text-center"
                    />
                    <span className="text-xs text-slate-600">મહિના</span>
                  </div>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {[1, 2, 3, 6, 12].map((cnt) => (
                    <button
                      key={cnt}
                      type="button"
                      onClick={() => {
                        setReqMonthCount(cnt);
                        setReqAmount(String(reqUnitAmount * cnt));
                      }}
                      className={`px-2.5 py-1.5 rounded-lg text-xs font-medium border cursor-pointer ${
                        reqMonthCount === cnt
                          ? 'bg-teal-700 text-white border-teal-700'
                          : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-100'
                      }`}
                    >
                      {cnt} મહિના
                    </button>
                  ))}
                </div>
                {reqMonthCount > 1 && (
                  <p className="text-xs text-teal-800 font-medium pt-1 border-t border-slate-200">
                    {formatMonthLabel(monthKey)} થી{' '}
                    {formatMonthLabel(shiftMonthKey(monthKey, reqMonthCount - 1))} ({reqMonthCount} મહિના)
                  </p>
                )}
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">
                    {reqMonthCount > 1 ? `કુલ રકમ (${reqMonthCount} મહિના) ₹` : 'રકમ (₹)'}
                  </label>
                  <input
                    type="number"
                    required
                    min={1}
                    max={100000}
                    value={reqAmount}
                    onChange={(e) => setReqAmount(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">માધ્યમ</label>
                  <select
                    value={reqMode}
                    onChange={(e) => setReqMode(e.target.value as 'upi' | 'cash' | 'bank')}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                  >
                    <option value="upi">UPI / GPay</option>
                    <option value="cash">રોકડ (Cash)</option>
                    <option value="bank">બેંક</option>
                  </select>
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  ટ્રાન્ઝેક્શન / UTR નંબર (જો હોય તો)
                </label>
                <input
                  type="text"
                  maxLength={60}
                  value={reqRefNo}
                  onChange={(e) => setReqRefNo(e.target.value)}
                  placeholder="દા.ત. 432198765432"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">નોંધ</label>
                <input
                  type="text"
                  maxLength={200}
                  value={reqNote}
                  onChange={(e) => setReqNote(e.target.value)}
                  placeholder="કોને રોકડ આપી અથવા અન્ય વિગત"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <button
                type="submit"
                disabled={reqSubmitting}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 transition-colors cursor-pointer"
              >
                <Send className="w-4 h-4" />
                <span>{reqSubmitting ? 'મોકલાઈ રહ્યું છે...' : 'એડમિનને જાણ મોકલો'}</span>
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Admin Standalone Extra Falo / Other Custom Amount Modal */}
      {isAdminView && showExtraModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-md max-h-[92vh] overflow-y-auto shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100">
              <div>
                <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)}</p>
                <h3 className="text-base font-bold text-slate-900">
                  વધારાનો ફાળો / બીજી રકમ ઉમેરો
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setShowExtraModal(false)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
                aria-label="બંધ કરો"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSaveStandaloneExtra} className="p-6 space-y-4">
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">રકમનો પ્રકાર</label>
                <div className="grid grid-cols-2 gap-2">
                  {(['extra_falo', 'other_amount'] as ExtraEntryType[]).map((t) => (
                    <button
                      key={t}
                      type="button"
                      onClick={() => {
                        setExType(t);
                        setExTitle(t === 'extra_falo' ? 'વધારાનો ફાળો' : 'અન્ય રકમ');
                      }}
                      className={`min-h-[44px] rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                        exType === t
                          ? 'bg-teal-700 text-white border-teal-700'
                          : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-50'
                      }`}
                    >
                      {EXTRA_ENTRY_TYPE_LABELS[t]}
                    </button>
                  ))}
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  મકાન પસંદ કરો (અથવા અન્ય વ્યક્તિ)
                </label>
                <select
                  value={exHouseNum}
                  onChange={(e) => handleSelectExtraHouse(Number(e.target.value))}
                  className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                >
                  <option value={0}>અન્ય / બહારની વ્યક્તિ કે સામાન્ય ફંડ</option>
                  {houseRows.map((hr) => (
                    <option key={hr.houseNumber} value={hr.houseNumber}>
                      {hr.houseCode} — {hr.residentName}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  આપનારનું નામ / દાતા
                </label>
                <input
                  type="text"
                  required
                  maxLength={SCHEMA_LIMITS.RESIDENT_NAME_MAX}
                  value={exName}
                  onChange={(e) => setExName(e.target.value)}
                  placeholder="દા.ત. મહેશભાઈ પટેલ"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  વિગત / શેની રકમ છે? (ડાયનેમિક પ્રકાર પસંદ કરો અથવા નવું ઉમેરો)
                </label>
                <input
                  type="text"
                  required
                  maxLength={SCHEMA_LIMITS.EXPENSE_TITLE_MAX}
                  value={exTitle}
                  onChange={(e) => setExTitle(e.target.value)}
                  placeholder="દા.ત. નવરાત્રી ઉત્સવ / ખાસ ફંડ / રિપેરિંગ"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm mb-2"
                />
                <div className="flex flex-wrap gap-1.5 mb-2.5">
                  {availableExtraTitles.map((chip) => (
                    <button
                      key={chip}
                      type="button"
                      onClick={() => setExTitle(chip)}
                      className={`px-2.5 py-1 rounded-lg text-[11px] font-medium border cursor-pointer ${
                        exTitle === chip
                          ? 'bg-teal-700 text-white border-teal-700'
                          : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                      }`}
                    >
                      {chip}
                    </button>
                  ))}
                </div>
                <div className="flex items-center gap-2 bg-slate-50 border border-slate-200 rounded-xl p-2">
                  <input
                    type="text"
                    maxLength={SCHEMA_LIMITS.EXPENSE_TITLE_MAX}
                    value={newDynamicTitleInput}
                    onChange={(e) => setNewDynamicTitleInput(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        handleAddDynamicExtraTitle(newDynamicTitleInput, 'standalone');
                      }
                    }}
                    placeholder="નવી વિગત ઉમેરો (દા.ત. નવરાત્રી ઉત્સવ)"
                    className="flex-1 min-h-[36px] px-2.5 py-1 rounded-lg border border-slate-300 bg-white text-xs"
                  />
                  <button
                    type="button"
                    onClick={() => handleAddDynamicExtraTitle(newDynamicTitleInput, 'standalone')}
                    className="min-h-[36px] px-3 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold inline-flex items-center gap-1 shrink-0 cursor-pointer"
                  >
                    <Plus className="w-3.5 h-3.5" />
                    <span>ઉમેરો</span>
                  </button>
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">રકમ (₹)</label>
                <input
                  type="number"
                  required
                  min={1}
                  max={SCHEMA_LIMITS.EXPENSE_AMOUNT_MAX}
                  value={exAmount}
                  onChange={(e) => setExAmount(e.target.value)}
                  placeholder="દા.ત. 1000"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums mb-2"
                />
                <div className="flex flex-wrap gap-1.5">
                  {['500', '1000', '2000', '5000'].map((amt) => (
                    <button
                      key={amt}
                      type="button"
                      onClick={() => setExAmount(amt)}
                      className={`px-3 py-1 rounded-lg text-xs font-mono border cursor-pointer ${
                        exAmount === amt
                          ? 'bg-teal-700 text-white border-teal-700'
                          : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                      }`}
                    >
                      ₹{amt}
                    </button>
                  ))}
                </div>
              </div>

              <div>
                <div className="flex items-center justify-between mb-1">
                  <label className="block text-xs font-medium text-slate-600">રસીદ નંબર</label>
                  <button
                    type="button"
                    onClick={() => setExReceiptNo(suggestExtraReceiptNo(exHouseNum))}
                    className="text-[11px] font-medium text-teal-700 hover:underline cursor-pointer"
                  >
                    ઓટો નંબર ભરો
                  </button>
                </div>
                <input
                  type="text"
                  maxLength={SCHEMA_LIMITS.RECEIPT_NO_MAX}
                  value={exReceiptNo}
                  onChange={(e) => setExReceiptNo(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">માધ્યમ</label>
                  <select
                    value={exMode}
                    onChange={(e) => setExMode(e.target.value as 'cash' | 'upi' | 'bank')}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                  >
                    <option value="cash">રોકડ (Cash)</option>
                    <option value="upi">UPI / GPay</option>
                    <option value="bank">બેંક</option>
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">તારીખ</label>
                  <input
                    type="date"
                    value={exDate}
                    onChange={(e) => setExDate(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">નોંધ (વૈકલ્પિક)</label>
                <input
                  type="text"
                  maxLength={SCHEMA_LIMITS.NOTE_MAX}
                  value={exNote}
                  onChange={(e) => setExNote(e.target.value)}
                  placeholder="વધારાની માહિતી અથવા UTR નં."
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <button
                type="submit"
                disabled={exSaving}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 transition-colors cursor-pointer"
              >
                <Check className="w-4 h-4" />
                <span>{exSaving ? 'સેવ થઈ રહ્યું છે...' : 'રકમ અને રસીદ સેવ કરો'}</span>
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Admin Month-End Member Notice / Announcement Modal */}
      {isAdminView && showMonthEndModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-2xl max-h-[92vh] flex flex-col shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden shrink-0" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100 shrink-0">
              <div>
                <p className="text-xs text-amber-700 font-semibold">
                  મહિનાના અંતની સૂચના · {formatMonthLabel(upcomingMonthKey)} માટે
                </p>
                <h3 className="text-base font-bold text-slate-900">
                  દરેક સભ્યને માસિક ફાળાની વિનંતી મોકલો
                </h3>
              </div>
              <button
                type="button"
                onClick={() => setShowMonthEndModal(false)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
                aria-label="બંધ કરો"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-4 sm:p-6 overflow-y-auto space-y-5">
              {/* Editable Notice Message */}
              <div className="space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <label className="text-xs font-semibold text-slate-700">
                    સૂચનાનો સંદેશ (જરૂર મુજબ સુધારી શકો છો)
                  </label>
                  <button
                    type="button"
                    onClick={() => setMonthEndText(DEFAULT_MONTH_END_NOTICE)}
                    className="text-xs font-medium text-teal-700 hover:underline inline-flex items-center gap-1 cursor-pointer"
                  >
                    <RotateCcw className="w-3 h-3" />
                    <span>મૂળ વાક્ય મૂકો</span>
                  </button>
                </div>
                <textarea
                  rows={2}
                  maxLength={SCHEMA_LIMITS.NOTICE_MAX}
                  value={monthEndText}
                  onChange={(e) => setMonthEndText(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-700"
                />

                <label className="flex items-center gap-2.5 text-xs text-slate-700 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={monthEndIncludeHeader}
                    onChange={(e) => setMonthEndIncludeHeader(e.target.checked)}
                    className="w-4 h-4 rounded accent-teal-700"
                  />
                  <span>
                    સોસાયટીનું નામ, {formatMonthLabel(upcomingMonthKey)} અને UPI ID સાથે મોકલો
                  </span>
                </label>
              </div>

              {/* Message Preview & Primary Actions */}
              <div className="bg-slate-50 border border-slate-200 rounded-2xl p-4 space-y-3">
                <p className="text-[11px] font-semibold text-slate-500">WhatsApp માં જતો મેસેજ:</p>
                <pre className="text-xs sm:text-sm text-slate-800 whitespace-pre-wrap font-sans leading-relaxed bg-white border border-slate-200 rounded-xl p-3">
                  {monthEndFinalMessage}
                </pre>
                <div className="flex flex-wrap items-center gap-2">
                  <a
                    href={buildWhatsAppUrl('', monthEndFinalMessage)}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="min-h-[42px] px-4 py-2 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-1.5"
                  >
                    <MessageCircle className="w-4 h-4" />
                    <span>WhatsApp ગ્રુપમાં મોકલો</span>
                  </a>
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard.writeText(monthEndFinalMessage);
                      onNotify('માસિક સૂચનાનો મેસેજ કોપી થઈ ગયો.');
                    }}
                    className="min-h-[42px] px-3.5 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-100 text-xs sm:text-sm font-semibold text-slate-800 inline-flex items-center gap-1.5 cursor-pointer"
                  >
                    <Copy className="w-4 h-4" />
                    <span>કોપી કરો</span>
                  </button>
                  <button
                    type="button"
                    onClick={handleSaveMonthEndNoticeToApp}
                    disabled={savingMonthEndNotice}
                    className="min-h-[42px] px-3.5 py-2 rounded-xl border border-teal-200 bg-teal-50 hover:bg-teal-100 text-xs sm:text-sm font-semibold text-teal-800 inline-flex items-center gap-1.5 cursor-pointer"
                  >
                    <Check className="w-4 h-4" />
                    <span>{savingMonthEndNotice ? 'સેવ થાય છે...' : 'એપ સૂચનામાં સેવ કરો'}</span>
                  </button>
                </div>
              </div>

              {/* Send individually to all 30 houses */}
              <div className="space-y-3">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <h4 className="text-sm font-bold text-slate-900">
                    દરેક મકાનને અલગથી WhatsApp મોકલો ({monthEndFilteredHouses.length})
                  </h4>
                  <div className="relative w-full sm:w-56">
                    <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                    <input
                      type="text"
                      value={monthEndSearch}
                      onChange={(e) => setMonthEndSearch(e.target.value)}
                      placeholder="મકાન કે નામ શોધો..."
                      className="w-full min-h-[38px] pl-8 pr-3 py-1.5 rounded-xl border border-slate-200 text-xs"
                    />
                  </div>
                </div>

                <div className="divide-y divide-slate-100 border border-slate-200 rounded-2xl max-h-64 overflow-y-auto">
                  {monthEndFilteredHouses.map((row) => {
                    const houseId = formatHouseId(row.houseNumber);
                    const savedPhone = houseContacts[houseId]?.phone || '';
                    const draftPhone = inlinePhones[houseId] ?? savedPhone;
                    const waUrl = buildWhatsAppUrl(draftPhone, monthEndFinalMessage);

                    return (
                      <div
                        key={houseId}
                        className="p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5"
                      >
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-slate-900 truncate">
                            {row.houseCode} · {row.residentName}
                          </p>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <input
                            type="tel"
                            maxLength={20}
                            value={draftPhone}
                            onChange={(e) =>
                              setInlinePhones((prev) => ({ ...prev, [houseId]: e.target.value }))
                            }
                            placeholder="મોબાઇલ નં."
                            className="w-32 min-h-[38px] px-2.5 py-1 rounded-xl border border-slate-300 text-xs font-mono"
                          />
                          {draftPhone !== savedPhone && (
                            <button
                              type="button"
                              disabled={savingPhoneId === houseId}
                              onClick={() => handleSaveInlinePhone(row.houseNumber)}
                              className="min-h-[38px] px-2.5 py-1 rounded-xl bg-slate-900 text-white text-xs font-medium cursor-pointer"
                            >
                              {savingPhoneId === houseId ? '...' : 'સેવ'}
                            </button>
                          )}
                          <a
                            href={waUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="min-h-[38px] px-3 py-1.5 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center gap-1.5"
                          >
                            <MessageCircle className="w-3.5 h-3.5" />
                            <span>મોકલો</span>
                          </a>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      <ReceiptModal receipt={receiptView} onClose={() => setReceiptView(null)} />
    </div>
  );
};
