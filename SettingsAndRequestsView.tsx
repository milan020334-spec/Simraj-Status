import React, { useEffect, useState } from 'react';
import {
  Check,
  CheckCircle2,
  Clock,
  Copy,
  Send,
  Settings,
  Shield,
  ShieldOff,
  Trash2,
  XCircle,
} from 'lucide-react';
import {
  AdminRole,
  Contribution,
  formatHouseCode,
  formatINR,
  formatMonthLabel,
  formatMultiMonthNoteTag,
  House,
  parseMultiMonthNoteTag,
  PAYMENT_MODE_LABELS,
  PaymentRequest,
  shiftMonthKey,
  Society,
  UserProfile,
} from '../types';
import {
  cancelPaymentRequest,
  reviewPaymentRequest,
  submitPaymentRequest,
  toggleAdminRole,
  updateSocietySettings,
} from '../services/firestoreService';

interface Props {
  isAdminView: boolean;
  userUid: string;
  userName: string;
  linkedHouseNumber: number;
  society: Society;
  monthKey: string;
  houses: House[];
  contributionsByHouseId: Record<string, Contribution>;
  paymentRequests: PaymentRequest[];
  allUsers: UserProfile[];
  adminRoles: Record<string, AdminRole>;
  onNotify: (msg: string) => void;
}

export const SettingsAndRequestsView: React.FC<Props> = ({
  isAdminView,
  userUid,
  userName,
  linkedHouseNumber,
  society,
  monthKey,
  houses,
  contributionsByHouseId,
  paymentRequests,
  allUsers,
  adminRoles,
  onNotify,
}) => {
  // Admin Society Settings form
  const [socName, setSocName] = useState(society.name);
  const [socAmount, setSocAmount] = useState(String(society.defaultMonthlyAmount));
  const [socUpi, setSocUpi] = useState(society.upiId);
  const [socNotice, setSocNotice] = useState(society.adminNotice);
  const [savingSoc, setSavingSoc] = useState(false);

  // Normal User Payment Request form
  const [reqHouseNum, setReqHouseNum] = useState(linkedHouseNumber > 0 ? linkedHouseNumber : 1);
  const [reqMonthCount, setReqMonthCount] = useState<number>(1);
  const [reqAmount, setReqAmount] = useState(String(society.defaultMonthlyAmount));
  const [reqMode, setReqMode] = useState<'upi' | 'cash' | 'bank'>('upi');
  const [reqRefNo, setReqRefNo] = useState('');
  const [reqNote, setReqNote] = useState('');
  const [submittingReq, setSubmittingReq] = useState(false);

  const [reviewingId, setReviewingId] = useState<string | null>(null);

  useEffect(() => {
    setSocName(society.name);
    setSocAmount(String(society.defaultMonthlyAmount));
    setSocUpi(society.upiId);
    setSocNotice(society.adminNotice);
  }, [society]);

  useEffect(() => {
    if (linkedHouseNumber > 0) setReqHouseNum(linkedHouseNumber);
  }, [linkedHouseNumber]);

  const handleSaveSociety = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSoc(true);
    try {
      await updateSocietySettings(userUid, {
        name: socName,
        defaultMonthlyAmount: Number(socAmount) || 500,
        upiId: socUpi,
        adminNotice: socNotice,
      });
      onNotify('સોસાયટી સેટિંગ્સ અપડેટ થઈ ગયા.');
    } finally {
      setSavingSoc(false);
    }
  };

  const handleReview = async (req: PaymentRequest, decision: 'approved' | 'rejected') => {
    setReviewingId(req.requestId);
    const { monthCount } = parseMultiMonthNoteTag(req.note);
    try {
      await reviewPaymentRequest({
        adminUid: userUid,
        request: req,
        decision,
        reviewNote:
          decision === 'approved' ? 'એડમિન દ્વારા મંજૂર' : 'વિગત મેળ ખાતી ન હોવાથી નામંજૂર',
        allHouses: houses,
        monthContribs: contributionsByHouseId,
      });
      onNotify(
        decision === 'approved'
          ? `${formatHouseCode(req.houseNumber)} નો ${monthCount > 1 ? `${monthCount} મહિનાનો ` : ''}ફાળો મંજૂર કરી જમા નોંધાયો.`
          : 'વિનંતી નામંજૂર કરવામાં આવી.'
      );
    } finally {
      setReviewingId(null);
    }
  };

  const handleSubmitRequest = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmittingReq(true);
    try {
      await submitPaymentRequest({
        requesterUid: userUid,
        requesterName: userName,
        houseNumber: reqHouseNum,
        monthKey,
        amount: Number(reqAmount) || society.defaultMonthlyAmount,
        paymentMode: reqMode,
        referenceNo: reqRefNo,
        note: formatMultiMonthNoteTag(reqMonthCount, reqNote),
      });
      setReqRefNo('');
      setReqNote('');
      setReqMonthCount(1);
      setReqAmount(String(society.defaultMonthlyAmount));
      onNotify(
        reqMonthCount > 1
          ? `${reqMonthCount} મહિનાના ફાળાની વિનંતી એડમિનને મોકલાઈ ગઈ છે.`
          : 'તમારી ફાળાની વિનંતી એડમિનને મોકલાઈ ગઈ છે.'
      );
    } finally {
      setSubmittingReq(false);
    }
  };

  const handleToggleCoAdmin = async (target: UserProfile, makeAdmin: boolean) => {
    await toggleAdminRole(userUid, target.uid, target.displayName, makeAdmin);
    onNotify(
      makeAdmin
        ? `${target.displayName} ને સહ-એડમિન બનાવાયા.`
        : `${target.displayName} નો સહ-એડમિન અધિકાર દૂર કરાયો.`
    );
  };

  if (!isAdminView) {
    return (
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Left: Submit Payment Confirmation */}
        <div className="lg:col-span-6 space-y-5">
          {society.upiId && (
            <div className="bg-white border border-slate-200 rounded-2xl p-5 flex items-center justify-between gap-4">
              <div className="min-w-0">
                <p className="text-xs text-slate-500">સોસાયટી ઓનલાઇન ફાળો (UPI ID)</p>
                <p className="text-base font-mono font-semibold text-slate-900 truncate mt-0.5">
                  {society.upiId}
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  navigator.clipboard.writeText(society.upiId);
                  onNotify('UPI ID કોપી થઈ ગયો.');
                }}
                className="min-h-[44px] px-4 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-xs font-semibold text-slate-800 inline-flex items-center gap-1.5 shrink-0 cursor-pointer"
              >
                <Copy className="w-4 h-4" />
                કોપી કરો
              </button>
            </div>
          )}

          <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">ફાળો ભર્યાની જાણ કરો</h3>
              <p className="text-xs text-slate-500 mt-0.5">
                {formatMonthLabel(monthKey)} માટે UPI કે રોકડ આપ્યા પછી અહીં વિગત મોકલો.
              </p>
            </div>

            <form onSubmit={handleSubmitRequest} className="space-y-4">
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
                        setReqAmount(String(society.defaultMonthlyAmount * val));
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
                        setReqAmount(String(society.defaultMonthlyAmount * cnt));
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
                  <label className="block text-xs font-medium text-slate-600 mb-1">મકાન નંબર</label>
                  <select
                    value={reqHouseNum}
                    onChange={(e) => setReqHouseNum(Number(e.target.value))}
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm bg-white"
                  >
                    {Array.from({ length: 30 }, (_, i) => i + 1).map((n) => (
                      <option key={n} value={n}>
                        {formatHouseCode(n)}
                      </option>
                    ))}
                  </select>
                </div>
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
              </div>

              <div className="grid grid-cols-2 gap-3">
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
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1">UTR / રેફરન્સ નં.</label>
                  <input
                    type="text"
                    maxLength={60}
                    value={reqRefNo}
                    onChange={(e) => setReqRefNo(e.target.value)}
                    placeholder="વૈકલ્પિક"
                    className="w-full min-h-[44px] px-3 py-2 rounded-xl border border-slate-300 text-sm font-mono"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">નોંધ</label>
                <input
                  type="text"
                  maxLength={200}
                  value={reqNote}
                  onChange={(e) => setReqNote(e.target.value)}
                  placeholder="વધારાની વિગત"
                  className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
                />
              </div>

              <button
                type="submit"
                disabled={submittingReq}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
              >
                <Send className="w-4 h-4" />
                <span>{submittingReq ? 'મોકલાઈ રહ્યું છે...' : 'વિનંતી મોકલો'}</span>
              </button>
            </form>
          </div>
        </div>

        {/* Right: My Payment Requests */}
        <div className="lg:col-span-6 bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
          <h3 className="text-base font-bold text-slate-900">મારી મોકલેલી વિનંતીઓ</h3>
          {paymentRequests.length === 0 ? (
            <p className="text-sm text-slate-500 py-6 text-center">
              તમે હજુ સુધી કોઈ ચુકવણીની જાણ મોકલી નથી.
            </p>
          ) : (
            <div className="divide-y divide-slate-100">
              {paymentRequests.map((req) => {
                const { monthCount, cleanNote } = parseMultiMonthNoteTag(req.note);
                return (
                <div key={req.requestId} className="py-3.5 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-900">
                      {formatHouseCode(req.houseNumber)} ·{' '}
                      {monthCount > 1
                        ? `${formatMonthLabel(req.monthKey)} થી ${formatMonthLabel(shiftMonthKey(req.monthKey, monthCount - 1))} (${monthCount} મહિના)`
                        : formatMonthLabel(req.monthKey)}
                    </p>
                    <p className="text-xs text-slate-500 mt-0.5">
                      <span className="font-mono tabular-nums">{formatINR(req.amount)}</span> ·{' '}
                      {PAYMENT_MODE_LABELS[req.paymentMode]}
                      {req.referenceNo ? ` · ${req.referenceNo}` : ''}
                      {cleanNote ? ` · ${cleanNote}` : ''}
                    </p>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    {req.status === 'pending' && (
                      <>
                        <span className="inline-flex items-center gap-1 text-xs font-semibold text-amber-700">
                          <Clock className="w-4 h-4" />
                          મંજૂરી બાકી
                        </span>
                        <button
                          type="button"
                          onClick={() => cancelPaymentRequest(req.requestId)}
                          className="min-h-[40px] min-w-[40px] rounded-xl text-slate-400 hover:text-red-700 hover:bg-red-50 flex items-center justify-center cursor-pointer"
                          aria-label="રદ કરો"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </>
                    )}
                    {req.status === 'approved' && (
                      <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700">
                        <CheckCircle2 className="w-4 h-4" />
                        મંજૂર
                      </span>
                    )}
                    {req.status === 'rejected' && (
                      <span className="inline-flex items-center gap-1 text-xs font-semibold text-red-700">
                        <XCircle className="w-4 h-4" />
                        નામંજૂર
                      </span>
                    )}
                  </div>
                </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    );
  }

  // Admin View
  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
      {/* Left: Payment Requests Queue & Co-Admins */}
      <div className="lg:col-span-7 space-y-6">
        <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
          <h3 className="text-base font-bold text-slate-900">રહેવાસીઓની ફાળાની વિનંતીઓ</h3>
          {paymentRequests.length === 0 ? (
            <p className="text-sm text-slate-500 py-4">કોઈ નવી વિનંતી પેન્ડિંગ નથી.</p>
          ) : (
            <div className="divide-y divide-slate-100">
              {paymentRequests.map((req) => {
                const { monthCount, cleanNote } = parseMultiMonthNoteTag(req.note);
                return (
                <div key={req.requestId} className="py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-900">
                      {formatHouseCode(req.houseNumber)} · {req.requesterName}
                    </p>
                    <p className="text-xs text-slate-500 mt-0.5">
                      {monthCount > 1
                        ? `${formatMonthLabel(req.monthKey)} થી ${formatMonthLabel(shiftMonthKey(req.monthKey, monthCount - 1))} (${monthCount} મહિના)`
                        : formatMonthLabel(req.monthKey)}{' '}
                      ·{' '}
                      <span className="font-mono tabular-nums font-semibold text-slate-700">
                        {formatINR(req.amount)}
                      </span>{' '}
                      · {PAYMENT_MODE_LABELS[req.paymentMode]}
                      {req.referenceNo ? ` · Ref: ${req.referenceNo}` : ''}
                    </p>
                    {cleanNote && <p className="text-xs text-slate-600 mt-1">{cleanNote}</p>}
                  </div>

                  {req.status === 'pending' ? (
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        disabled={reviewingId === req.requestId}
                        onClick={() => handleReview(req, 'approved')}
                        className="min-h-[40px] px-3.5 py-1.5 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
                      >
                        <Check className="w-3.5 h-3.5" />
                        મંજૂર કરો
                      </button>
                      <button
                        type="button"
                        disabled={reviewingId === req.requestId}
                        onClick={() => handleReview(req, 'rejected')}
                        className="min-h-[40px] px-3.5 py-1.5 rounded-xl border border-slate-200 hover:bg-red-50 hover:text-red-700 text-slate-700 text-xs font-medium cursor-pointer"
                      >
                        નામંજૂર
                      </button>
                    </div>
                  ) : (
                    <span
                      className={`text-xs font-semibold shrink-0 ${
                        req.status === 'approved' ? 'text-emerald-700' : 'text-red-700'
                      }`}
                    >
                      {req.status === 'approved' ? 'મંજૂર થયેલ' : 'નામંજૂર'}
                    </span>
                  )}
                </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Registered Users & Co-Admin Management */}
        <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
          <div>
            <h3 className="text-base font-bold text-slate-900">રજિસ્ટર્ડ યુઝર્સ અને સહ-એડમિન</h3>
            <p className="text-xs text-slate-500 mt-0.5">
              અન્ય વિશ્વસનીય સભ્યને એડમિન અધિકાર આપી અથવા દૂર કરી શકો છો.
            </p>
          </div>
          {allUsers.length === 0 ? (
            <p className="text-sm text-slate-500">હજુ કોઈ અન્ય સભ્ય લૉગિન થયા નથી.</p>
          ) : (
            <div className="divide-y divide-slate-100">
              {allUsers.map((u) => {
                const isCoAdmin = Boolean(adminRoles[u.uid]);
                const isSelf = u.uid === userUid;
                return (
                  <div key={u.uid} className="py-3 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-slate-900 truncate">
                        {u.displayName} {isSelf ? '(તમે)' : ''}
                      </p>
                      <p className="text-xs text-slate-500">
                        {u.linkedHouseNumber > 0 ? formatHouseCode(u.linkedHouseNumber) : 'મકાન લિંક નથી'} ·{' '}
                        {isCoAdmin ? 'સહ-એડમિન' : 'સામાન્ય યુઝર'}
                      </p>
                    </div>

                    {!isSelf && (
                      <button
                        type="button"
                        onClick={() => handleToggleCoAdmin(u, !isCoAdmin)}
                        className={`min-h-[40px] px-3 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 border shrink-0 cursor-pointer ${
                          isCoAdmin
                            ? 'border-red-200 text-red-700 hover:bg-red-50'
                            : 'border-slate-200 text-slate-700 hover:bg-slate-50'
                        }`}
                      >
                        {isCoAdmin ? (
                          <>
                            <ShieldOff className="w-3.5 h-3.5" />
                            એડમિન હટાવો
                          </>
                        ) : (
                          <>
                            <Shield className="w-3.5 h-3.5" />
                            એડમિન બનાવો
                          </>
                        )}
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Right: Society Settings */}
      <div className="lg:col-span-5">
        <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
          <div className="flex items-center gap-2.5">
            <Settings className="w-5 h-5 text-teal-700" />
            <h3 className="text-base font-bold text-slate-900">સોસાયટી સેટિંગ્સ</h3>
          </div>

          <form onSubmit={handleSaveSociety} className="space-y-4">
            <div>
              <label className="block text-xs font-medium text-slate-600 mb-1">સોસાયટીનું નામ</label>
              <input
                type="text"
                required
                maxLength={80}
                value={socName}
                onChange={(e) => setSocName(e.target.value)}
                className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600 mb-1">સામાન્ય માસિક ફાળો (₹)</label>
              <input
                type="number"
                required
                min={0}
                max={100000}
                value={socAmount}
                onChange={(e) => setSocAmount(e.target.value)}
                className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono tabular-nums"
              />
              <div className="flex flex-wrap gap-1.5 mt-2">
                {['500', '1000', '1500', '2000'].map((amt) => (
                  <button
                    key={amt}
                    type="button"
                    onClick={() => setSocAmount(amt)}
                    className={`px-2.5 py-1 rounded-lg text-xs font-mono border cursor-pointer ${
                      socAmount === amt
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
              <label className="block text-xs font-medium text-slate-600 mb-1">સોસાયટી UPI ID</label>
              <input
                type="text"
                maxLength={80}
                value={socUpi}
                onChange={(e) => setSocUpi(e.target.value)}
                placeholder="society@okaxis"
                className="w-full min-h-[44px] px-3.5 py-2 rounded-xl border border-slate-300 text-sm font-mono"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600 mb-1">સૂચના બોર્ડ (બધા સભ્યોને દેખાશે)</label>
              <textarea
                rows={3}
                maxLength={300}
                value={socNotice}
                onChange={(e) => setSocNotice(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm"
              />
            </div>

            <button
              type="submit"
              disabled={savingSoc}
              className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold cursor-pointer"
            >
              {savingSoc ? 'સેવ થઈ રહ્યું છે...' : 'સેટિંગ્સ સેવ કરો'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
};
