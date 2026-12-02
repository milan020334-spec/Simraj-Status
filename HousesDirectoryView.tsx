import React, { useEffect, useMemo, useState } from 'react';
import { Copy, Edit3, FileText, Home, Phone, Search, X } from 'lucide-react';
import {
  Contribution,
  formatHouseCode,
  formatHouseId,
  formatINR,
  formatMonthLabel,
  House,
  HouseContact,
  MonthlyLedger,
  PAYMENT_MODE_LABELS,
  PaymentMode,
  Society,
  STATUS_LABELS,
  UserProfile,
} from '../types';
import { saveHouseAndContact, updateUserLinkedHouse } from '../services/firestoreService';
import { ReceiptModal } from './ReceiptModal';

interface Props {
  isAdminView: boolean;
  userUid: string;
  userProfile: UserProfile | null;
  society: Society;
  monthKey: string;
  houses: House[];
  houseContacts: Record<string, HouseContact>;
  contributionsByHouseId: Record<string, Contribution>;
  monthlyLedger: MonthlyLedger | null;
  allUsers: UserProfile[];
  myContributions: Contribution[];
  onNotify: (msg: string) => void;
}

export const HousesDirectoryView: React.FC<Props> = ({
  isAdminView,
  userUid,
  userProfile,
  society,
  monthKey,
  houses,
  houseContacts,
  contributionsByHouseId,
  monthlyLedger,
  allUsers,
  myContributions,
  onNotify,
}) => {
  const [search, setSearch] = useState('');
  const [editingHouse, setEditingHouse] = useState<House | null>(null);
  const [editResidentName, setEditResidentName] = useState('');
  const [editMonthlyAmount, setEditMonthlyAmount] = useState('500');
  const [editMemberUid, setEditMemberUid] = useState('');
  const [editIsActive, setEditIsActive] = useState(true);
  const [editPhone, setEditPhone] = useState('');
  const [editNotes, setEditNotes] = useState('');
  const [saving, setSaving] = useState(false);

  const [selectedMyHouse, setSelectedMyHouse] = useState<number>(userProfile?.linkedHouseNumber || 0);
  const [savingMyHouse, setSavingMyHouse] = useState(false);

  useEffect(() => {
    if (userProfile) {
      setSelectedMyHouse(userProfile.linkedHouseNumber || 0);
    }
  }, [userProfile]);

  const [receiptView, setReceiptView] = useState<{
    societyName: string;
    houseNumber: number;
    houseCode: string;
    residentName: string;
    monthKey: string;
    paidAmount: number;
    paymentMode: PaymentMode;
    paidDate: string;
    receiptNo: string;
    note?: string;
  } | null>(null);

  const directoryList = useMemo(() => {
    const items: {
      houseNumber: number;
      houseId: string;
      houseCode: string;
      residentName: string;
      monthlyAmount: number;
      isActive: boolean;
      memberUid: string;
      phone: string;
    }[] = [];

    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const h = houses.find((x) => x.houseId === houseId);
      const ledgerItem = monthlyLedger?.housesStatus?.[houseId];
      const contact = houseContacts[houseId];

      items.push({
        houseNumber: i,
        houseId,
        houseCode: h?.houseCode ?? ledgerItem?.houseCode ?? formatHouseCode(i),
        residentName: h?.residentName ?? ledgerItem?.residentName ?? `${formatHouseCode(i)} પરિવાર`,
        monthlyAmount: h?.monthlyAmount ?? ledgerItem?.expectedAmount ?? society.defaultMonthlyAmount,
        isActive: h?.isActive ?? true,
        memberUid: h?.memberUid ?? '',
        phone: isAdminView ? contact?.phone || '' : '',
      });
    }

    const q = search.trim().toLowerCase();
    if (!q) return items;
    return items.filter(
      (item) =>
        String(item.houseNumber).includes(q) ||
        item.houseCode.toLowerCase().includes(q) ||
        item.residentName.toLowerCase().includes(q)
    );
  }, [houses, monthlyLedger, houseContacts, isAdminView, society.defaultMonthlyAmount, search]);

  const openEditModal = (houseNum: number) => {
    const houseId = formatHouseId(houseNum);
    const h = houses.find((x) => x.houseId === houseId);
    if (!h) return;
    const c = houseContacts[houseId];
    setEditingHouse(h);
    setEditResidentName(h.residentName);
    setEditMonthlyAmount(String(h.monthlyAmount));
    setEditMemberUid(h.memberUid || '');
    setEditIsActive(h.isActive);
    setEditPhone(c?.phone || '');
    setEditNotes(c?.notes || '');
  };

  const handleSaveHouse = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingHouse) return;
    setSaving(true);
    try {
      await saveHouseAndContact(
        userUid,
        editingHouse,
        {
          residentName: editResidentName,
          monthlyAmount: Number(editMonthlyAmount) || society.defaultMonthlyAmount,
          memberUid: editMemberUid,
          isActive: editIsActive,
          phone: editPhone,
          notes: editNotes,
        },
        monthKey,
        houses,
        contributionsByHouseId
      );
      setEditingHouse(null);
      onNotify(`${editingHouse.houseCode} ની વિગતો અપડેટ થઈ ગઈ.`);
    } finally {
      setSaving(false);
    }
  };

  const copyPendingWhatsAppList = () => {
    const pendingLines: string[] = [];
    for (let i = 1; i <= 30; i++) {
      const houseId = formatHouseId(i);
      const h = houses.find((x) => x.houseId === houseId);
      const c = contributionsByHouseId[houseId];
      if (h?.isActive === false) continue;
      if (!c || c.status !== 'paid') {
        const amt = c ? c.expectedAmount - c.paidAmount : h?.monthlyAmount ?? society.defaultMonthlyAmount;
        pendingLines.push(`${i}. ${h?.residentName || formatHouseCode(i)} — ${formatINR(amt)}`);
      }
    }

    const header = `*${society.name}*\n${formatMonthLabel(monthKey)} નો બાકી ફાળો:\n\n`;
    const body = pendingLines.length > 0 ? pendingLines.join('\n') : 'આ મહિનાનો બધો ફાળો જમા થઈ ગયો છે!';
    const footer = society.upiId ? `\n\nUPI ID: ${society.upiId}` : '';
    navigator.clipboard.writeText(`${header}${body}${footer}`);
    onNotify('બાકી ફાળાની યાદી કોપી થઈ ગઈ. હવે WhatsApp માં પેસ્ટ કરી શકો છો.');
  };

  const handleSaveMyHouse = async () => {
    if (!userProfile) return;
    setSavingMyHouse(true);
    try {
      await updateUserLinkedHouse(userUid, userProfile.displayName, selectedMyHouse);
      onNotify(
        selectedMyHouse > 0
          ? `તમારી પ્રોફાઇલ સાથે ${formatHouseCode(selectedMyHouse)} પસંદ થયું.`
          : 'મકાન પસંદગી દૂર થઈ.'
      );
    } finally {
      setSavingMyHouse(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Normal User Linked House & Personal History */}
      {!isAdminView && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
          <div className="lg:col-span-5 bg-white border border-slate-200 rounded-2xl p-5 space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-teal-50 text-teal-700 flex items-center justify-center shrink-0">
                <Home className="w-5 h-5" />
              </div>
              <div>
                <h3 className="text-base font-bold text-slate-900">મારું મકાન</h3>
                <p className="text-xs text-slate-500">તમારો મકાન નંબર પસંદ કરો</p>
              </div>
            </div>

            <div className="flex items-center gap-2.5">
              <select
                value={selectedMyHouse}
                onChange={(e) => setSelectedMyHouse(Number(e.target.value))}
                className="flex-1 min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
              >
                <option value={0}>મકાન પસંદ કરો (1 થી 30)</option>
                {Array.from({ length: 30 }, (_, idx) => idx + 1).map((num) => (
                  <option key={num} value={num}>
                    {formatHouseCode(num)}
                  </option>
                ))}
              </select>
              <button
                type="button"
                onClick={handleSaveMyHouse}
                disabled={savingMyHouse}
                className="min-h-[44px] px-4 py-2 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-sm font-medium shrink-0 cursor-pointer"
              >
                {savingMyHouse ? '...' : 'સેવ કરો'}
              </button>
            </div>
            <p className="text-xs text-slate-500">
              સત્તાવાર રસીદ અને ઇતિહાસ જોવા માટે એડમિન દ્વારા તમારું Google એકાઉન્ટ તમારા મકાન સાથે લિંક થવું જરૂરી છે.
            </p>
          </div>

          <div className="lg:col-span-7 bg-white border border-slate-200 rounded-2xl p-5 space-y-4">
            <h3 className="text-base font-bold text-slate-900">મારા લિંક થયેલા મકાનની રસીદો</h3>
            {myContributions.length === 0 ? (
              <p className="text-sm text-slate-500 py-4">
                હજુ સુધી કોઈ લિંક થયેલ રસીદ ઉપલબ્ધ નથી. એડમિન તમારા એકાઉન્ટને મકાન સાથે લિંક કરશે એટલે અહીં બધી રસીદો દેખાશે.
              </p>
            ) : (
              <div className="divide-y divide-slate-100">
                {myContributions.map((c) => (
                  <div key={c.contributionId} className="py-3 flex items-center justify-between gap-3">
                    <div>
                      <p className="text-sm font-semibold text-slate-900">
                        {formatMonthLabel(c.monthKey)} · {formatHouseCode(c.houseNumber)}
                      </p>
                      <p className="text-xs text-slate-500 mt-0.5">
                        {STATUS_LABELS[c.status]} · {PAYMENT_MODE_LABELS[c.paymentMode]} ·{' '}
                        <span className="font-mono tabular-nums">{c.paidDate || '-'}</span>
                      </p>
                    </div>
                    <div className="flex items-center gap-3">
                      <span className="text-sm font-bold font-mono tabular-nums text-teal-700">
                        {formatINR(c.paidAmount)}
                      </span>
                      {c.status !== 'pending' && (
                        <button
                          type="button"
                          onClick={() =>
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
                            })
                          }
                          className="min-h-[40px] px-3 py-1.5 rounded-xl border border-slate-200 text-xs font-medium text-slate-700 hover:bg-slate-50 inline-flex items-center gap-1.5 cursor-pointer"
                        >
                          <FileText className="w-3.5 h-3.5" />
                          રસીદ
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Toolbar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="relative w-full sm:w-80">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="૩૦ મકાનમાંથી શોધો..."
            className="w-full min-h-[44px] pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-xl text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-700"
          />
        </div>

        {isAdminView && (
          <button
            type="button"
            onClick={copyPendingWhatsAppList}
            className="min-h-[44px] px-4 py-2 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-sm font-medium inline-flex items-center justify-center gap-2 transition-colors cursor-pointer whitespace-nowrap"
          >
            <Copy className="w-4 h-4" />
            <span>બાકી યાદી કોપી કરો (WhatsApp)</span>
          </button>
        )}
      </div>

      {/* 30 Houses Directory Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3">
        {directoryList.map((item) => (
          <div
            key={item.houseId}
            className="bg-white border border-slate-200 rounded-2xl p-4 flex items-center justify-between gap-3"
          >
            <div className="flex items-center gap-3.5 min-w-0">
              <div className="w-11 h-11 rounded-xl bg-slate-100 text-slate-800 font-mono font-semibold text-sm flex items-center justify-center shrink-0">
                {String(item.houseNumber).padStart(2, '0')}
              </div>
              <div className="min-w-0">
                <p className="text-sm font-semibold text-slate-900 truncate">{item.residentName}</p>
                <div className="flex items-center gap-1.5 text-xs text-slate-500 mt-0.5 truncate">
                  <span>{item.houseCode}</span>
                  <span aria-hidden="true">·</span>
                  <span className="font-mono tabular-nums">{formatINR(item.monthlyAmount)}/માસ</span>
                  {item.phone && (
                    <>
                      <span aria-hidden="true">·</span>
                      <span className="inline-flex items-center gap-1 font-mono">
                        <Phone className="w-3 h-3" />
                        {item.phone}
                      </span>
                    </>
                  )}
                </div>
              </div>
            </div>

            {isAdminView && (
              <button
                type="button"
                onClick={() => openEditModal(item.houseNumber)}
                className="min-h-[44px] min-w-[44px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 flex items-center justify-center shrink-0 cursor-pointer"
                aria-label={`${item.houseCode} એડિટ કરો`}
              >
                <Edit3 className="w-4 h-4" />
              </button>
            )}
          </div>
        ))}
      </div>

      {/* Admin Edit House Modal */}
      {isAdminView && editingHouse && (
        <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="bg-white border border-slate-200 rounded-t-3xl sm:rounded-3xl w-full max-w-md max-h-[90vh] overflow-y-auto shadow-xl">
            <div className="w-10 h-1.5 bg-slate-300 rounded-full mx-auto my-3 sm:hidden" />
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100">
              <h3 className="text-base font-bold text-slate-900">{editingHouse.houseCode} — વિગત સુધારો</h3>
              <button
                type="button"
                onClick={() => setEditingHouse(null)}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSaveHouse} className="p-6 space-y-4">
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">રહેવાસી / માલિકનું નામ</label>
                <input
                  type="text"
                  required
                  maxLength={80}
                  value={editResidentName}
                  onChange={(e) => setEditResidentName(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">માસિક ફાળો (₹)</label>
                  <input
                    type="number"
                    required
                    min={0}
                    max={100000}
                    value={editMonthlyAmount}
                    onChange={(e) => setEditMonthlyAmount(e.target.value)}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">મોબાઇલ નંબર (ખાનગી)</label>
                  <input
                    type="tel"
                    maxLength={20}
                    value={editPhone}
                    onChange={(e) => setEditPhone(e.target.value)}
                    placeholder="98XXXXXXXX"
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  રજિસ્ટર્ડ યુઝર લિંક કરો (રસીદ જોવા માટે)
                </label>
                <select
                  value={editMemberUid}
                  onChange={(e) => setEditMemberUid(e.target.value)}
                  className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                >
                  <option value="">કોઈ યુઝર લિંક નથી</option>
                  {allUsers.map((u) => (
                    <option key={u.uid} value={u.uid}>
                      {u.displayName} {u.linkedHouseNumber > 0 ? `(મકાન ${u.linkedHouseNumber})` : ''}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">ખાનગી નોંધ</label>
                <input
                  type="text"
                  maxLength={200}
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <label className="flex items-center gap-2.5 text-sm text-slate-700 cursor-pointer pt-1">
                <input
                  type="checkbox"
                  checked={editIsActive}
                  onChange={(e) => setEditIsActive(e.target.checked)}
                  className="w-4 h-4 accent-teal-700"
                />
                <span>મકાન સક્રિય છે (માસિક ફાળામાં ગણતરી કરો)</span>
              </label>

              <button
                type="submit"
                disabled={saving}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold transition-colors cursor-pointer"
              >
                {saving ? 'સેવ થઈ રહ્યું છે...' : 'વિગતો સેવ કરો'}
              </button>
            </form>
          </div>
        </div>
      )}

      <ReceiptModal receipt={receiptView} onClose={() => setReceiptView(null)} />
    </div>
  );
};
