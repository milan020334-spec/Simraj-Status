import * as XLSX from 'xlsx';
import {
  Contribution,
  EXPENSE_CATEGORY_LABELS,
  Expense,
  EXTRA_ENTRY_TYPE_LABELS,
  ExtraContribution,
  formatHouseCode,
  formatHouseId,
  formatMonthLabel,
  GUJARATI_MONTHS,
  House,
  MonthlyLedger,
  PAYMENT_MODE_LABELS,
  Society,
  STATUS_LABELS,
} from '../types';

export function exportMonthlyExcel(params: {
  society: Society;
  monthKey: string;
  houses: House[];
  contributionsByHouseId: Record<string, Contribution>;
  monthlyLedger: MonthlyLedger | null;
  expenses: Expense[];
  extraContributions?: ExtraContribution[];
}): void {
  const {
    society,
    monthKey,
    houses,
    contributionsByHouseId,
    monthlyLedger,
    expenses,
    extraContributions = [],
  } = params;

  const monthExtras = extraContributions.filter((x) => x.monthKey === monthKey);
  const extraByHouse: Record<number, number> = {};
  let sumExtras = 0;
  for (const ex of monthExtras) {
    sumExtras += ex.amount;
    if (ex.houseNumber >= 1 && ex.houseNumber <= 30) {
      extraByHouse[ex.houseNumber] = (extraByHouse[ex.houseNumber] || 0) + ex.amount;
    }
  }

  const rows: Record<string, string | number>[] = [];
  let sumExpected = 0;
  let sumPaid = 0;
  let sumPending = 0;

  for (let i = 1; i <= 30; i++) {
    const houseId = formatHouseId(i);
    const h = houses.find((x) => x.houseId === houseId);
    const c = contributionsByHouseId[houseId];
    const ledgerEntry = monthlyLedger?.housesStatus?.[houseId];

    const houseCode = h?.houseCode ?? ledgerEntry?.houseCode ?? formatHouseCode(i);
    const residentName = h?.residentName ?? ledgerEntry?.residentName ?? `${houseCode} પરિવાર`;
    const expected =
      c?.expectedAmount ?? h?.monthlyAmount ?? ledgerEntry?.expectedAmount ?? society.defaultMonthlyAmount;
    const paid = c?.paidAmount ?? ledgerEntry?.paidAmount ?? 0;
    const extraForHouse = extraByHouse[i] || 0;
    const pending = Math.max(0, expected - paid);
    const status = STATUS_LABELS[c?.status ?? ledgerEntry?.status ?? 'pending'];
    const receiptNo = c?.receiptNo ?? ledgerEntry?.receiptNo ?? '';
    const mode = PAYMENT_MODE_LABELS[c?.paymentMode ?? ledgerEntry?.paymentMode ?? 'none'];
    const paidDate = c?.paidDate ?? ledgerEntry?.paidDate ?? '';
    const note = c?.note ?? '';

    sumExpected += expected;
    sumPaid += paid;
    sumPending += pending;

    rows.push({
      'મકાન નં.': i,
      'મકાન કોડ': houseCode,
      'રહેવાસીનું નામ': residentName,
      'નક્કી ફાળો (₹)': expected,
      'ભરેલ માસિક ફાળો (₹)': paid,
      'વધારાનો ફાળો (₹)': extraForHouse,
      'બાકી રકમ (₹)': pending,
      'સ્થિતિ': status,
      'રસીદ નં.': receiptNo || '-',
      'માધ્યમ': mode,
      'તારીખ': paidDate || '-',
      'નોંધ': note,
    });
  }

  rows.push({
    'મકાન નં.': 'કુલ',
    'મકાન કોડ': '૩૦ મકાન',
    'રહેવાસીનું નામ': formatMonthLabel(monthKey),
    'નક્કી ફાળો (₹)': sumExpected,
    'ભરેલ માસિક ફાળો (₹)': sumPaid,
    'વધારાનો ફાળો (₹)': sumExtras,
    'બાકી રકમ (₹)': sumPending,
    'સ્થિતિ': '',
    'રસીદ નં.': '',
    'માધ્યમ': '',
    'તારીખ': '',
    'નોંધ': '',
  });

  const wsHouses = XLSX.utils.json_to_sheet(rows);
  wsHouses['!cols'] = [
    { wch: 10 },
    { wch: 12 },
    { wch: 24 },
    { wch: 15 },
    { wch: 18 },
    { wch: 16 },
    { wch: 14 },
    { wch: 12 },
    { wch: 20 },
    { wch: 10 },
    { wch: 13 },
    { wch: 24 },
  ];

  // Sheet 2: Expenses & Balance Summary
  const monthExpenses = expenses.filter((e) => e.monthKey === monthKey);
  const totalExpenses = monthExpenses.reduce((acc, e) => acc + e.amount, 0);
  const totalIncome = sumPaid + sumExtras;

  const expenseRows: Record<string, string | number>[] = monthExpenses.map((e, idx) => ({
    'ક્રમ': idx + 1,
    'ખર્ચની વિગત': e.title,
    'કેટેગરી': EXPENSE_CATEGORY_LABELS[e.category],
    'રકમ (₹)': e.amount,
    'તારીખ': e.expenseDate || '-',
    'નોંધ': e.note || '',
  }));

  expenseRows.push({ 'ક્રમ': '', 'ખર્ચની વિગત': '', 'કેટેગરી': '', 'રકમ (₹)': '', 'તારીખ': '', 'નોંધ': '' });
  expenseRows.push({
    'ક્રમ': '',
    'ખર્ચની વિગત': 'માસિક નિયમિત ફાળો',
    'કેટેગરી': formatMonthLabel(monthKey),
    'રકમ (₹)': sumPaid,
    'તારીખ': '',
    'નોંધ': '',
  });
  expenseRows.push({
    'ક્રમ': '',
    'ખર્ચની વિગત': 'વધારાનો ફાળો અને અન્ય રકમ',
    'કેટેગરી': formatMonthLabel(monthKey),
    'રકમ (₹)': sumExtras,
    'તારીખ': '',
    'નોંધ': '',
  });
  expenseRows.push({
    'ક્રમ': '',
    'ખર્ચની વિગત': 'કુલ માસિક આવક',
    'કેટેગરી': formatMonthLabel(monthKey),
    'રકમ (₹)': totalIncome,
    'તારીખ': '',
    'નોંધ': '',
  });
  expenseRows.push({
    'ક્રમ': '',
    'ખર્ચની વિગત': 'કુલ માસિક ખર્ચ',
    'કેટેગરી': formatMonthLabel(monthKey),
    'રકમ (₹)': totalExpenses,
    'તારીખ': '',
    'નોંધ': '',
  });
  expenseRows.push({
    'ક્રમ': '',
    'ખર્ચની વિગત': 'ચોખ્ખી બચત',
    'કેટેગરી': formatMonthLabel(monthKey),
    'રકમ (₹)': totalIncome - totalExpenses,
    'તારીખ': '',
    'નોંધ': '',
  });

  const wsExpenses = XLSX.utils.json_to_sheet(expenseRows);
  wsExpenses['!cols'] = [
    { wch: 8 },
    { wch: 28 },
    { wch: 18 },
    { wch: 14 },
    { wch: 14 },
    { wch: 26 },
  ];

  // Sheet 3: Extra Contributions & Other Receipts
  const extraRows: Record<string, string | number>[] = monthExtras.map((ex, idx) => ({
    'ક્રમ': idx + 1,
    'પ્રકાર': EXTRA_ENTRY_TYPE_LABELS[ex.entryType],
    'મકાન': ex.houseNumber > 0 ? formatHouseCode(ex.houseNumber) : 'અન્ય',
    'નામ': ex.contributorName,
    'વિગત': ex.title,
    'રકમ (₹)': ex.amount,
    'રસીદ નં.': ex.receiptNo || '-',
    'માધ્યમ': PAYMENT_MODE_LABELS[ex.paymentMode],
    'તારીખ': ex.entryDate || '-',
    'નોંધ': ex.note || '',
  }));
  if (extraRows.length === 0) {
    extraRows.push({
      'ક્રમ': '-',
      'પ્રકાર': 'કોઈ એન્ટ્રી નથી',
      'મકાન': '-',
      'નામ': '-',
      'વિગત': '-',
      'રકમ (₹)': 0,
      'રસીદ નં.': '-',
      'માધ્યમ': '-',
      'તારીખ': '-',
      'નોંધ': '',
    });
  }

  const wsExtra = XLSX.utils.json_to_sheet(extraRows);
  wsExtra['!cols'] = [
    { wch: 8 },
    { wch: 18 },
    { wch: 12 },
    { wch: 22 },
    { wch: 24 },
    { wch: 12 },
    { wch: 18 },
    { wch: 10 },
    { wch: 13 },
    { wch: 22 },
  ];

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, wsHouses, 'મહિનાનો ફાળો');
  XLSX.utils.book_append_sheet(wb, wsExpenses, 'ખર્ચ અને હિસાબ');
  XLSX.utils.book_append_sheet(wb, wsExtra, 'વધારાનો ફાળો');
  XLSX.writeFile(wb, `Falo_${monthKey}.xlsx`);
}

export function exportAnnualExcel(params: {
  society: Society;
  year: number;
  houses: House[];
  ledgersByMonth: Record<string, MonthlyLedger>;
  contributionsByMonthAndHouse: Record<string, Record<string, Contribution>>;
  expenses: Expense[];
  extraContributions?: ExtraContribution[];
}): void {
  const {
    society,
    year,
    houses,
    ledgersByMonth,
    contributionsByMonthAndHouse,
    expenses,
    extraContributions = [],
  } = params;

  const yearExtras = extraContributions.filter((x) => x.monthKey.startsWith(`${year}-`));
  const shortMonths = ['જાન્યુ', 'ફેબ્રુ', 'માર્ચ', 'એપ્રિલ', 'મે', 'જૂન', 'જુલાઈ', 'ઓગસ્ટ', 'સપ્ટે', 'ઓક્ટો', 'નવે', 'ડિસે'];
  const matrixRows: Record<string, string | number>[] = [];

  const monthTotals: number[] = Array(12).fill(0);
  let grandTotalPaid = 0;
  let grandTotalExpected = 0;
  let grandTotalHouseExtras = 0;

  for (let i = 1; i <= 30; i++) {
    const houseId = formatHouseId(i);
    const h = houses.find((x) => x.houseId === houseId);
    const houseCode = h?.houseCode ?? formatHouseCode(i);
    let residentName = h?.residentName ?? `${houseCode} પરિવાર`;

    if (!h) {
      for (let m = 1; m <= 12; m++) {
        const mk = `${year}-${String(m).padStart(2, '0')}`;
        const entry = ledgersByMonth[mk]?.housesStatus?.[houseId];
        if (entry?.residentName) {
          residentName = entry.residentName;
          break;
        }
      }
    }

    const row: Record<string, string | number> = {
      'મકાન નં.': i,
      'રહેવાસીનું નામ': residentName,
    };

    let housePaidSum = 0;
    let houseExpectedSum = 0;

    for (let m = 1; m <= 12; m++) {
      const mk = `${year}-${String(m).padStart(2, '0')}`;
      const contrib = contributionsByMonthAndHouse[mk]?.[houseId];
      const ledgerEntry = ledgersByMonth[mk]?.housesStatus?.[houseId];

      const paid = contrib?.paidAmount ?? ledgerEntry?.paidAmount ?? 0;
      const expected =
        contrib?.expectedAmount ?? ledgerEntry?.expectedAmount ?? h?.monthlyAmount ?? society.defaultMonthlyAmount;

      row[shortMonths[m - 1]] = paid;
      housePaidSum += paid;
      houseExpectedSum += expected;
      monthTotals[m - 1] += paid;
    }

    const houseExtraSum = yearExtras
      .filter((x) => x.houseNumber === i)
      .reduce((acc, x) => acc + x.amount, 0);

    row['કુલ માસિક જમા (₹)'] = housePaidSum;
    row['વધારાનો ફાળો (₹)'] = houseExtraSum;
    row['વાર્ષિક અપેક્ષિત (₹)'] = houseExpectedSum;
    row['કુલ બાકી (₹)'] = Math.max(0, houseExpectedSum - housePaidSum);

    grandTotalPaid += housePaidSum;
    grandTotalExpected += houseExpectedSum;
    grandTotalHouseExtras += houseExtraSum;
    matrixRows.push(row);
  }

  const totalRow: Record<string, string | number> = {
    'મકાન નં.': 'કુલ',
    'રહેવાસીનું નામ': `વાર્ષિક સરવાળો (${year})`,
  };
  for (let m = 0; m < 12; m++) {
    totalRow[shortMonths[m]] = monthTotals[m];
  }
  totalRow['કુલ માસિક જમા (₹)'] = grandTotalPaid;
  totalRow['વધારાનો ફાળો (₹)'] = grandTotalHouseExtras;
  totalRow['વાર્ષિક અપેક્ષિત (₹)'] = grandTotalExpected;
  totalRow['કુલ બાકી (₹)'] = Math.max(0, grandTotalExpected - grandTotalPaid);
  matrixRows.push(totalRow);

  const wsMatrix = XLSX.utils.json_to_sheet(matrixRows);
  wsMatrix['!cols'] = [
    { wch: 10 },
    { wch: 24 },
    ...Array(12).fill({ wch: 9 }),
    { wch: 16 },
    { wch: 16 },
    { wch: 16 },
    { wch: 14 },
  ];

  // Sheet 2: Month-by-Month Annual Summary (Regular + Extra + Expenses)
  const summaryRows: Record<string, string | number>[] = [];
  let yearlyRegular = 0;
  let yearlyExtra = 0;
  let yearlyExpense = 0;

  for (let m = 1; m <= 12; m++) {
    const mk = `${year}-${String(m).padStart(2, '0')}`;
    const ledger = ledgersByMonth[mk];
    const contribs = contributionsByMonthAndHouse[mk];

    let paidCount = 0;
    let monthRegular = 0;
    if (contribs && Object.keys(contribs).length > 0) {
      for (const c of Object.values(contribs)) {
        monthRegular += c.paidAmount;
        if (c.status === 'paid') paidCount += 1;
      }
    } else if (ledger) {
      monthRegular = ledger.totalCollected;
      paidCount = ledger.paidCount;
    }

    const monthExtra = yearExtras
      .filter((x) => x.monthKey === mk)
      .reduce((acc, x) => acc + x.amount, 0);

    const monthExp = expenses
      .filter((e) => e.monthKey === mk)
      .reduce((acc, e) => acc + e.amount, 0);

    yearlyRegular += monthRegular;
    yearlyExtra += monthExtra;
    yearlyExpense += monthExp;

    summaryRows.push({
      'મહિનો': `${GUJARATI_MONTHS[m - 1]} ${year}`,
      'ભરાયેલા મકાન': paidCount,
      'બાકી મકાન': 30 - paidCount,
      'માસિક ફાળો (₹)': monthRegular,
      'વધારાનો / અન્ય ફાળો (₹)': monthExtra,
      'કુલ આવક (₹)': monthRegular + monthExtra,
      'કુલ ખર્ચ (₹)': monthExp,
      'ચોખ્ખી બચત (₹)': monthRegular + monthExtra - monthExp,
    });
  }

  summaryRows.push({
    'મહિનો': `કુલ વાર્ષિક (${year})`,
    'ભરાયેલા મકાન': '',
    'બાકી મકાન': '',
    'માસિક ફાળો (₹)': yearlyRegular,
    'વધારાનો / અન્ય ફાળો (₹)': yearlyExtra,
    'કુલ આવક (₹)': yearlyRegular + yearlyExtra,
    'કુલ ખર્ચ (₹)': yearlyExpense,
    'ચોખ્ખી બચત (₹)': yearlyRegular + yearlyExtra - yearlyExpense,
  });

  const wsSummary = XLSX.utils.json_to_sheet(summaryRows);
  wsSummary['!cols'] = [
    { wch: 20 },
    { wch: 15 },
    { wch: 13 },
    { wch: 15 },
    { wch: 22 },
    { wch: 14 },
    { wch: 14 },
    { wch: 16 },
  ];

  // Sheet 3: Yearly Extra & Other Amounts Detail
  const yearExtraRows: Record<string, string | number>[] = yearExtras.map((ex, idx) => ({
    'ક્રમ': idx + 1,
    'મહિનો': formatMonthLabel(ex.monthKey),
    'પ્રકાર': EXTRA_ENTRY_TYPE_LABELS[ex.entryType],
    'મકાન': ex.houseNumber > 0 ? formatHouseCode(ex.houseNumber) : 'અન્ય',
    'નામ': ex.contributorName,
    'વિગત': ex.title,
    'રકમ (₹)': ex.amount,
    'રસીદ નં.': ex.receiptNo || '-',
    'માધ્યમ': PAYMENT_MODE_LABELS[ex.paymentMode],
    'તારીખ': ex.entryDate || '-',
    'નોંધ': ex.note || '',
  }));

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, wsMatrix, 'વાર્ષિક ૩૦ મકાન');
  XLSX.utils.book_append_sheet(wb, wsSummary, 'વાર્ષિક સારાંશ');
  if (yearExtraRows.length > 0) {
    const wsYearExtra = XLSX.utils.json_to_sheet(yearExtraRows);
    XLSX.utils.book_append_sheet(wb, wsYearExtra, 'વધારાનો અને અન્ય ફાળો');
  }
  XLSX.writeFile(wb, `Varshik_Falo_${year}.xlsx`);
}
