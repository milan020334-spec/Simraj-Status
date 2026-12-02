import React, { useMemo, useState } from 'react';
import { Download, FileSpreadsheet, Plus, Trash2, X } from 'lucide-react';
import {
  Contribution,
  EXPENSE_CATEGORY_LABELS,
  Expense,
  ExpenseCategory,
  EXTRA_ENTRY_TYPE_LABELS,
  ExtraContribution,
  formatHouseCode,
  formatHouseId,
  formatINR,
  formatMonthLabel,
  getTodayIsoDate,
  House,
  MonthlyLedger,
  PAYMENT_MODE_LABELS,
  Society,
  STATUS_LABELS,
} from '../types';
import { addExpense, deleteExpense, fetchAnnualDataForExport } from '../services/firestoreService';
import { exportAnnualExcel, exportMonthlyExcel } from '../utils/excelExport';

interface Props {
  isAdminView: boolean;
  isRealAdmin: boolean;
  userUid: string;
  society: Society;
  monthKey: string;
  houses: House[];
  contributionsByHouseId: Record<string, Contribution>;
  monthlyLedger: MonthlyLedger | null;
  expenses: Expense[];
  extraContributions: ExtraContribution[];
  onNotify: (msg: string) => void;
}

export const ExpensesView: React.FC<Props> = ({
  isAdminView,
  isRealAdmin,
  userUid,
  society,
  monthKey,
  houses,
  contributionsByHouseId,
  monthlyLedger,
  expenses,
  extraContributions,
  onNotify,
}) => {
  const [showAdd, setShowAdd] = useState(false);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState<ExpenseCategory>('safai');
  const [amount, setAmount] = useState('');
  const [expenseDate, setExpenseDate] = useState(getTodayIsoDate());
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  const initialYear = Number(monthKey.split('-')[0]) || new Date().getFullYear();
  const [selectedYear, setSelectedYear] = useState<number>(initialYear);
  const [exportingAnnual, setExportingAnnual] = useState(false);

  const yearOptions = useMemo(() => {
    const cur = new Date().getFullYear();
    return Array.from(new Set([cur - 1, cur, cur + 1, initialYear])).sort((a, b) => a - b);
  }, [initialYear]);

  const monthExpenses = useMemo(
    () => expenses.filter((e) => e.monthKey === monthKey),
    [expenses, monthKey]
  );

  const monthExtras = useMemo(
    () => extraContributions.filter((x) => x.monthKey === monthKey),
    [extraContributions, monthKey]
  );

  const totalCollected = useMemo(() => {
    if (Object.keys(contributionsByHouseId).length > 0) {
      return Object.values(contributionsByHouseId).reduce((acc, c) => acc + c.paidAmount, 0);
    }
    return monthlyLedger?.totalCollected ?? 0;
  }, [contributionsByHouseId, monthlyLedger]);

  const monthExtraTotal = useMemo(
    () => monthExtras.reduce((acc, x) => acc + x.amount, 0),
    [monthExtras]
  );

  const totalIncome = totalCollected + monthExtraTotal;

  const totalExpenses = useMemo(
    () => monthExpenses.reduce((acc, e) => acc + e.amount, 0),
    [monthExpenses]
  );

  const netBalance = totalIncome - totalExpenses;

  const handleAddExpense = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !amount) return;
    setSaving(true);
    try {
      await addExpense({
        adminUid: userUid,
        monthKey,
        title,
        category,
        amount: Number(amount) || 0,
        expenseDate,
        note,
      });
      setTitle('');
      setAmount('');
      setNote('');
      setShowAdd(false);
      onNotify('ખર્ચની એન્ટ્રી ઉમેરાઈ ગઈ.');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (expenseId: string) => {
    await deleteExpense(expenseId);
    onNotify('ખર્ચની એન્ટ્રી દૂર થઈ.');
  };

  const handleMonthlyExcel = () => {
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

  const handleAnnualExcel = async () => {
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

  const handleDownloadCsv = () => {
    if (!isAdminView) return;
    const lines = ['મકાન નં.,રહેવાસી,નક્કી ફાળો,ભરેલ રકમ,સ્થિતિ,માધ્યમ,તારીખ,રસીદ નં.'];
    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const ledgerEntry = monthlyLedger?.housesStatus?.[houseId];
      const h = houses.find((x) => x.houseId === houseId);
      const c = contributionsByHouseId[houseId];

      const code = h?.houseCode ?? ledgerEntry?.houseCode ?? formatHouseCode(i);
      const name = (h?.residentName ?? ledgerEntry?.residentName ?? code).replace(/,/g, ' ');
      const expected = c?.expectedAmount ?? h?.monthlyAmount ?? ledgerEntry?.expectedAmount ?? society.defaultMonthlyAmount;
      const paid = c?.paidAmount ?? ledgerEntry?.paidAmount ?? 0;
      const status = STATUS_LABELS[c?.status ?? ledgerEntry?.status ?? 'pending'];
      const mode = PAYMENT_MODE_LABELS[c?.paymentMode ?? ledgerEntry?.paymentMode ?? 'none'];
      const date = c?.paidDate ?? ledgerEntry?.paidDate ?? '';
      const receipt = c?.receiptNo ?? ledgerEntry?.receiptNo ?? '';

      lines.push(`${code},${name},${expected},${paid},${status},${mode},${date},${receipt}`);
    }

    if (monthExtras.length > 0) {
      lines.push('');
      lines.push('પ્રકાર,મકાન/સ્ત્રોત,નામ,વિગત,રકમ,માધ્યમ,તારીખ,રસીદ નં.,નોંધ');
      for (const ex of monthExtras) {
        const src = ex.houseNumber > 0 ? formatHouseCode(ex.houseNumber) : 'અન્ય';
        lines.push(
          `${EXTRA_ENTRY_TYPE_LABELS[ex.entryType]},${src},${ex.contributorName.replace(/,/g, ' ')},${ex.title.replace(/,/g, ' ')},${ex.amount},${PAYMENT_MODE_LABELS[ex.paymentMode]},${ex.entryDate},${ex.receiptNo},${ex.note.replace(/,/g, ' ')}`
        );
      }
    }

    lines.push('');
    lines.push('ખર્ચની વિગત,કેટેગરી,રકમ,તારીખ,નોંધ');
    for (const exp of monthExpenses) {
      lines.push(
        `${exp.title.replace(/,/g, ' ')},${EXPENSE_CATEGORY_LABELS[exp.category]},${exp.amount},${exp.expenseDate},${exp.note.replace(/,/g, ' ')}`
      );
    }

    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `falo-report-${monthKey}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    onNotify('માસિક હિસાબની CSV ફાઇલ ડાઉનલોડ થઈ.');
  };

  return (
    <div className="space-y-6">
      {/* Balance Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 sm:gap-4">
        <div className="bg-white border border-slate-200 rounded-2xl p-5">
          <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)} · કુલ આવક (ફાળો)</p>
          <p className="text-2xl font-bold font-mono tabular-nums text-teal-700 mt-1">
            {formatINR(totalIncome)}
          </p>
          {monthExtraTotal > 0 && (
            <p className="text-xs text-slate-500 mt-1 font-mono tabular-nums">
              માસિક {formatINR(totalCollected)} + વધારાનો {formatINR(monthExtraTotal)}
            </p>
          )}
        </div>

        <div className="bg-white border border-slate-200 rounded-2xl p-5">
          <p className="text-xs text-slate-500">{formatMonthLabel(monthKey)} · કુલ ખર્ચ</p>
          <p className="text-2xl font-bold font-mono tabular-nums text-amber-700 mt-1">
            {formatINR(totalExpenses)}
          </p>
        </div>

        <div className="bg-white border border-slate-200 rounded-2xl p-5">
          <p className="text-xs text-slate-500">મહિનાની ચોખ્ખી બચત</p>
          <p
            className={`text-2xl font-bold font-mono tabular-nums mt-1 ${
              netBalance >= 0 ? 'text-slate-900' : 'text-red-700'
            }`}
          >
            {formatINR(netBalance)}
          </p>
        </div>
      </div>

      {/* Excel & CSV Export Bar (Admin Only) */}
      {isAdminView && (
        <div className="bg-white border border-slate-200 rounded-2xl p-4 sm:p-5 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div>
            <h3 className="text-sm font-bold text-slate-900">Excel અને CSV રિપોર્ટ ડાઉનલોડ</h3>
            <p className="text-xs text-slate-500 mt-0.5">
              મહિના મુજબ અને આખા વર્ષના ૩૦ મકાનો + ખર્ચની Excel ફાઇલ ડાઉનલોડ કરો.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={handleMonthlyExcel}
              className="min-h-[42px] px-3.5 py-2 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-2 cursor-pointer whitespace-nowrap"
            >
              <FileSpreadsheet className="w-4 h-4" />
              <span>મહિનાની Excel ({monthKey})</span>
            </button>

            <div className="inline-flex items-center gap-1.5">
              <select
                value={selectedYear}
                onChange={(e) => setSelectedYear(Number(e.target.value))}
                aria-label="વાર્ષિક Excel માટે વર્ષ"
                className="min-h-[42px] px-2.5 py-2 rounded-xl border border-slate-200 bg-white text-xs sm:text-sm font-mono text-slate-800"
              >
                {yearOptions.map((y) => (
                  <option key={y} value={y}>
                    {y}
                  </option>
                ))}
              </select>
              <button
                type="button"
                onClick={handleAnnualExcel}
                disabled={exportingAnnual}
                className="min-h-[42px] px-3.5 py-2 rounded-xl border border-teal-700 bg-teal-50 hover:bg-teal-100 disabled:opacity-60 text-teal-900 text-xs sm:text-sm font-semibold inline-flex items-center gap-2 cursor-pointer whitespace-nowrap"
              >
                <FileSpreadsheet className="w-4 h-4" />
                <span>{exportingAnnual ? 'તૈયાર થાય છે...' : 'વાર્ષિક Excel'}</span>
              </button>
            </div>

            <button
              type="button"
              onClick={handleDownloadCsv}
              className="min-h-[42px] px-3.5 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-xs sm:text-sm font-medium inline-flex items-center gap-2 cursor-pointer whitespace-nowrap"
            >
              <Download className="w-4 h-4" />
              <span>CSV</span>
            </button>
          </div>
        </div>
      )}

      {/* Expense Section Header */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h3 className="text-base font-bold text-slate-900">
          {formatMonthLabel(monthKey)} — સોસાયટી ખર્ચની યાદી
        </h3>
        {isAdminView && (
          <button
            type="button"
            onClick={() => setShowAdd(true)}
            className="min-h-[44px] px-4 py-2 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-sm font-semibold inline-flex items-center gap-2 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>ખર્ચ ઉમેરો</span>
          </button>
        )}
      </div>

      {/* Expense List */}
      <div className="bg-white border border-slate-200 rounded-2xl divide-y divide-slate-100">
        {monthExpenses.length === 0 ? (
          <div className="p-8 text-center text-sm text-slate-500">
            આ મહિનામાં હજુ સુધી કોઈ ખર્ચ નોંધાયો નથી.
          </div>
        ) : (
          monthExpenses.map((exp) => (
            <div key={exp.expenseId} className="p-4 sm:px-6 flex items-center justify-between gap-4">
              <div className="min-w-0">
                <p className="text-sm font-semibold text-slate-900 truncate">{exp.title}</p>
                <p className="text-xs text-slate-500 mt-0.5">
                  {EXPENSE_CATEGORY_LABELS[exp.category]} ·{' '}
                  <span className="font-mono tabular-nums">{exp.expenseDate}</span>
                  {exp.note ? ` · ${exp.note}` : ''}
                </p>
              </div>
              <div className="flex items-center gap-3 shrink-0">
                <span className="text-base font-bold font-mono tabular-nums text-slate-900">
                  {formatINR(exp.amount)}
                </span>
                {isAdminView && (
                  <button
                    type="button"
                    onClick={() => handleDelete(exp.expenseId)}
                    className="min-h-[44px] min-w-[44px] rounded-xl text-slate-400 hover:text-red-700 hover:bg-red-50 flex items-center justify-center transition-colors cursor-pointer"
                    aria-label="ખર્ચ કાઢી નાખો"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                )}
              </div>
            </div>
          ))
        )}
      </div>

      {/* Add Expense Modal */}
      {isAdminView && showAdd && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-md max-h-[90vh] overflow-y-auto shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100">
              <h3 className="text-base font-bold text-slate-900">નવો ખર્ચ ઉમેરો</h3>
              <button
                type="button"
                onClick={() => setShowAdd(false)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleAddExpense} className="p-6 space-y-4">
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">ખર્ચનું નામ</label>
                <input
                  type="text"
                  required
                  minLength={2}
                  maxLength={100}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="દા.ત. સ્ટ્રીટ લાઇટ બિલ / સફાઈ કામદાર"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">કેટેગરી</label>
                  <select
                    value={category}
                    onChange={(e) => setCategory(e.target.value as ExpenseCategory)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                  >
                    {Object.entries(EXPENSE_CATEGORY_LABELS).map(([k, lbl]) => (
                      <option key={k} value={k}>
                        {lbl}
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">રકમ (₹)</label>
                  <input
                    type="number"
                    required
                    min={1}
                    max={500000}
                    value={amount}
                    onChange={(e) => setAmount(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">તારીખ</label>
                <input
                  type="date"
                  value={expenseDate}
                  onChange={(e) => setExpenseDate(e.target.value)}
                  className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">નોંધ (વૈકલ્પિક)</label>
                <input
                  type="text"
                  maxLength={200}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <button
                type="submit"
                disabled={saving}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold transition-colors cursor-pointer"
              >
                {saving ? 'ઉમેરાઈ રહ્યું છે...' : 'ખર્ચ સેવ કરો'}
              </button>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
